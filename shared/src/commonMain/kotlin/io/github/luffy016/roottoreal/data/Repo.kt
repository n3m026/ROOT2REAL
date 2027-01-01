package io.github.luffy016.roottoreal.data

import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.hooks.Hooks
import io.github.luffy016.roottoreal.hooks.Rewards
import io.github.luffy016.roottoreal.hooks.afterActivity
import io.github.luffy016.roottoreal.hooks.chest
import io.github.luffy016.roottoreal.hooks.keepDay
import kotlinx.coroutines.flow.first

import io.github.luffy016.rtr.Answers
import io.github.luffy016.rtr.Differ
import io.github.luffy016.rtr.RoadmapDiff
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import io.github.luffy016.rtr.Attempt
import io.github.luffy016.rtr.CardState
import io.github.luffy016.rtr.DayResult
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.Evaluation
import io.github.luffy016.rtr.Grade
import io.github.luffy016.rtr.LoadResult
import io.github.luffy016.rtr.Mission
import io.github.luffy016.rtr.MissionItem
import io.github.luffy016.rtr.Plan
import io.github.luffy016.rtr.Progress
import io.github.luffy016.rtr.Question
import io.github.luffy016.rtr.Repeat
import io.github.luffy016.rtr.ReciteQueue
import io.github.luffy016.rtr.Response
import io.github.luffy016.rtr.RtrFile
import io.github.luffy016.rtr.RtrLoader
import io.github.luffy016.rtr.Schedule
import io.github.luffy016.rtr.Settings
import io.github.luffy016.rtr.SourceFile
import io.github.luffy016.rtr.SrScheduler
import io.github.luffy016.rtr.TaskState
import io.github.luffy016.rtr.Xp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.room.useWriterConnection
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.nowMs
import kotlinx.coroutines.IO
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import io.github.luffy016.rtr.daysBetween
import io.github.luffy016.rtr.minusDays
import io.github.luffy016.rtr.plusDays
import io.github.luffy016.rtr.today
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** A recall card: a question asked forwards, or backwards when [reverse]. */
data class Card(val key: String, val question: Question, val reverse: Boolean) {
    val prompt get() = if (reverse) question.reverse!!.prompt else question.prompt
}

/** Training modes: the daily review, the questions you miss most, or a 60-second speed round. */
enum class Drill { Daily, Weak, Speed }

/** Update preview: what changes, and which completed tasks changed meaning (COMPATIBILITY §6.3). */
data class UpdatePlan(val diff: RoadmapDiff, val changedCompleted: List<String>)

@Serializable data class VersionDump(val entity: RoadmapVersionEntity, val files: List<String>)

/** Progress archive (04-database §9), one JSON file while there are no attachments. */
@Serializable data class Archive(
    val format: String, val exportedAt: Long, val versions: List<VersionDump>, val enrollments: List<EnrollmentEntity>,
    val progress: List<TaskProgressEntity>, val events: List<TaskEventEntity>, val days: List<DayRecordEntity>,
    val attempts: List<AttemptEntity>, val overrides: List<OverrideEntity>, val xp: List<XpEntity>,
    val focus: List<FocusSessionEntity> = emptyList(), val blocks: List<BlockEventEntity> = emptyList(),
    val repeats: List<RepeatEntity> = emptyList(),
    val journal: List<JournalEntity> = emptyList(), val pauses: List<PauseEntity> = emptyList(),
    /** The admissions tracker (JSON), when there is one. Left out otherwise, so older app versions can still read the file. */
    val tracker: String? = null,
    /** Coins, freezes, cosmetics, kept days and the pledge (JSON); left out until there are any. */
    val hooks: String? = null,
)

/** The app's clock. Preview builds run it ahead (and pin it while seeding); real builds use the device time. */
object SimClock {
    @kotlin.concurrent.Volatile var pinned: Instant? = null
    fun now(): Instant = pinned ?: (Clock.System.now() + Env.platform.previewDays.days)
}

fun DayRecordEntity.record() = io.github.luffy016.rtr.DayRecord(LocalDate.parse(logicalDate), day, DayResult.valueOf(result), requiredDone, requiredTotal)

/**
 * Closed days as streak records, plus today once a quest is done today (the streak grows on the first tick) or the
 * day is kept by focus. Kept, frozen and forgiven days are applied (Hooks.mapped).
 */
fun Active.streakRecords(days: List<DayRecordEntity>, doneToday: Boolean): List<io.github.luffy016.rtr.DayRecord> {
    val h = Hooks.state.value
    val active = doneToday || today().toString() in h.kept
    return io.github.luffy016.rtr.Streaks.withToday(Hooks.mapped(days.map { it.record() }, h.kept, h.frozen, active), today(), active)
}

class Active(val enrollment: EnrollmentEntity, val roadmap: RtrFile, val schedule: Schedule, val plan: Plan) {
    val settings: Settings get() = roadmap.settings ?: Settings()
    val zone: TimeZone get() = TimeZone.of(enrollment.zoneId)
    fun today(now: Instant = SimClock.now()): LocalDate = Schedule.logicalDate(now, zone, plan.dayStartsAt)
}

class Repo(private val db: RtrDb) {
    private val dao = db.dao()
    private val fs = FileSystem.SYSTEM
    private fun dataPath(vararg parts: String): Path = parts.fold(Env.platform.dataDir.toPath()) { p, s -> p / s }
    private fun readDir(dir: String): List<Pair<String, String>> =
        fs.list(dir.toPath()).sortedBy { it.name }.map { it.name to fs.read(it) { readUtf8() } }
    private fun writeDir(dir: Path, texts: List<String>) {
        fs.createDirectories(dir)
        texts.forEachIndexed { i, t -> fs.write(dir / "$i.json") { writeUtf8(t) } }
    }
    private val cache = HashMap<Long, RtrFile>()

    suspend fun validate(files: List<SourceFile>): LoadResult = withContext(Dispatchers.Default) { RtrLoader.load(files) }

    /** Copies the source files into private storage and records the version (IMP-07/08). */
    suspend fun store(files: List<SourceFile>, r: RtrFile): Long = withContext(Dispatchers.IO) {
        val meta = r.roadmap!!
        val dir = dataPath("roadmaps", meta.id, "${meta.version}-${nowMs()}")
        try {
            writeDir(dir, files.map { it.text })
            dao.insertVersion(RoadmapVersionEntity(externalId = meta.id, version = meta.version, title = meta.title, dir = dir.toString(), importedAt = nowMs()))
        } catch (e: Exception) {
            fs.deleteRecursively(dir); throw e
        }
    }

    private suspend fun roadmap(versionId: Long): RtrFile = cache.getOrPut(versionId) {
        withContext(Dispatchers.IO) {
            val v = dao.version(versionId)!!
            val files = readDir(v.dir).map { (name, text) -> SourceFile(name, text) }
            (RtrLoader.load(files) as LoadResult.Ok).roadmap
        }
    }

    /** One active enrollment (ADR-0004): activating archives the previous one, keeping its history. */
    suspend fun activate(versionId: Long, startDate: LocalDate, joinDay: Int) {
        val r = roadmap(versionId)
        val dayStart = LocalTime.parse(r.settings?.profile?.dayStartsAt ?: "04:00")
        db.withTransaction {
            dao.archiveActive()
            dao.insertEnrollment(EnrollmentEntity(versionId = versionId, startDate = startDate.toString(), joinDay = joinDay,
                zoneId = TimeZone.currentSystemDefault().id, dayStartMin = dayStart.hour * 60 + dayStart.minute, status = "active",
                lastClosedDate = null, createdAt = nowMs()))
        }
    }

    fun activeFlow() = dao.activeFlow()

    suspend fun active(): Active? {
        val e = dao.active() ?: return null
        val r = roadmap(e.versionId)
        val repeats = dao.repeats(e.id).map { Repeat(LocalDate.parse(it.startDate), it.gateDay, it.length, it.attempt) }
        val pauses = dao.pauses(e.id).map { LocalDate.parse(it.startDate)..LocalDate.parse(it.endDate) }
        val plan = Plan(LocalDate.parse(e.startDate), e.joinDay, pauses = pauses, dayStartsAt = LocalTime(e.dayStartMin / 60, e.dayStartMin % 60), repeats = repeats)
        return Active(e, r, Schedule(r), plan)
    }

    private suspend fun progressMap(e: Long): Map<String, Progress> = dao.progress(e).associate {
        it.instanceKey to Progress(it.instanceKey, it.taskKey, it.originDay, LocalDate.parse(it.assignedDate), TaskState.valueOf(it.state), it.carryCount)
    }

    suspend fun checked(e: Long): Map<String, Set<String>> =
        dao.progress(e).associate { it.instanceKey to it.checked.split(',').filter(String::isNotEmpty).toSet() }

    /** Closes every unclosed logical date before today, one transaction each (RTR §16.5). */
    suspend fun catchUp(a0: Active) {
        var a = a0
        val today = a.today()
        var d = a.enrollment.lastClosedDate?.let { LocalDate.parse(it).plusDays(1) } ?: a.plan.startDate
        while (d < today) {
            val date = d
            val progress = progressMap(a.enrollment.id)
            val c = a.schedule.close(date, a.plan, progress)
            val now = nowMs()
            val recite = dao.attempts(a.enrollment.id).filter { it.logicalDate == date.toString() && it.scheduling }
            val score = Xp.dailyScore(c.record.requiredDone, c.record.requiredTotal, recite.count { it.correct }, recite.size,
                if (c.record.requiredTotal > 0) a.settings.quiz.dailyRecite.questionsPerDay else 0, 0, 0)
            db.withTransaction {
                dao.upsertProgress(c.updates.map { it.toEntity(a.enrollment.id, now, "") })
                dao.insertEvents(c.updates.map { TaskEventEntity(enrollmentId = a.enrollment.id, instanceKey = it.instanceKey, toState = it.state.name, cause = "closing", at = now, logicalDate = date.toString()) })
                dao.upsertDay(DayRecordEntity(a.enrollment.id, date.toString(), c.record.day, c.record.result.name, c.record.requiredDone, c.record.requiredTotal,
                    if (c.record.result in setOf(DayResult.PAUSED, DayResult.REST, DayResult.BEFORE_ENROLLMENT)) -1 else score))
                if (c.record.result == DayResult.COMPLETE)
                    dao.insertXp(XpEntity(enrollmentId = a.enrollment.id, sourceKey = "day:${a.enrollment.id}:$date", amount = a.settings.scoring.dayCompleteBonus.coerceIn(0, 200),
                        reason = "Day complete", reversesId = null, at = now, logicalDate = date.toString()))
                c.repeat?.let { dao.insertRepeat(RepeatEntity(a.enrollment.id, it.start.toString(), it.gateDay, it.length, it.attempt)) }
                dao.setLastClosed(a.enrollment.id, date.toString())
            }
            if (c.repeat != null) a = active()!! // later dates now fall on the retry
            d = d.plusDays(1)
        }
        if (Hooks.state.value.freezes > 0) {
            val records = dao.daysFlow(a.enrollment.id).first().map { it.record() }
            Hooks.update { Hooks.settle(records, today, a.settings.streak.freezes, it) }
        }
    }

    suspend fun mission(a: Active, date: LocalDate = a.today()): Mission = a.schedule.mission(date, a.plan, progressMap(a.enrollment.id))

    /** Any user state change, with its XP effect in the same transaction (03 §5.2). */
    suspend fun setState(a: Active, item: MissionItem, to: TaskState) {
        val e = a.enrollment.id
        val today = a.today()
        val now = nowMs()
        val checked = checked(e)[item.instanceKey].orEmpty().joinToString(",")
        val assigned = today // work counts on the date it is done
        var awarded = false
        db.withTransaction {
            dao.upsertProgress(listOf(TaskProgressEntity(e, item.instanceKey, Schedule.taskKeyOf(item.instanceKey), item.originDay, assigned.toString(), to.name, item.carryCount, checked, now)))
            dao.insertEvents(listOf(TaskEventEntity(enrollmentId = e, instanceKey = item.instanceKey, toState = to.name, cause = "user", at = now, logicalDate = today.toString())))
            val prefix = "task:$e:${item.instanceKey}:"
            val awards = dao.xpByPrefix(prefix)
            val reversed = dao.xpByPrefix("rev:").mapNotNull { it.reversesId }.toSet()
            val live = awards.filter { it.id !in reversed }
            if (to == TaskState.COMPLETED && live.isEmpty() && item.originDay >= a.plan.joinDay) {
                val double = if (now < Hooks.state.value.doubleUntil) 2 else 1 // a double-XP hour from a chest
                dao.insertXp(XpEntity(enrollmentId = e, sourceKey = prefix + (awards.size + 1), amount = Xp.forTask(item.task, a.settings.scoring) * double,
                    reason = item.task.title, reversesId = null, at = now, logicalDate = today.toString()))
                awarded = true
            }
            if (item.state == TaskState.COMPLETED && to != TaskState.COMPLETED)
                live.forEach { dao.insertXp(XpEntity(enrollmentId = e, sourceKey = "rev:${it.id}", amount = -it.amount, reason = "Reopened: ${item.task.title}", reversesId = it.id, at = now, logicalDate = today.toString())) }
        }
        if (awarded) { chest(a, "quest", "chest:$e:${item.instanceKey}", coins = Rewards.QUEST_COINS); afterActivity(a) }
    }

    /** Adds a once-only XP ledger row; false when [key] was already used (chests, bonus, week chest). */
    suspend fun ledger(a: Active, key: String, xp: Int, reason: String): Boolean =
        dao.insertXp(XpEntity(enrollmentId = a.enrollment.id, sourceKey = key, amount = xp, reason = reason, reversesId = null, at = nowMs(), logicalDate = a.today().toString())) != -1L

    suspend fun xpWith(prefix: String) = dao.xpByPrefix(prefix)

    suspend fun toggleCheck(a: Active, item: MissionItem, checkId: String) {
        val e = a.enrollment.id
        val set = checked(e)[item.instanceKey].orEmpty().toMutableSet().apply { if (!add(checkId)) remove(checkId) }
        val state = if (item.state == TaskState.AVAILABLE) TaskState.IN_PROGRESS else item.state
        dao.upsertProgress(listOf(TaskProgressEntity(e, item.instanceKey, Schedule.taskKeyOf(item.instanceKey), item.originDay,
            a.today().toString(), state.name, item.carryCount, set.joinToString(","), nowMs())))
    }

    // ---- Daily Recite ----

    private fun cards(a: Active, mission: Mission): List<Card> {
        val day = when (val s = mission.status) { is DayStatus.Journey -> s.day; is DayStatus.Maintenance -> Int.MAX_VALUE; else -> 0 }
        val completedTasks = mission.items.filter { it.done }.map { it.task.id }.toSet()
        val tracks = a.settings.quiz.dailyRecite.tracks
        return a.roadmap.questions.filter { q ->
            q.review?.enabled != false && (tracks == null || q.track in tracks) && when {
                q.unlock?.day != null -> q.unlock!!.day!! <= day
                q.unlock?.task != null -> q.unlock!!.task in completedTasks || day == Int.MAX_VALUE
                else -> true
            }
        }.flatMap { q -> listOfNotNull(Card(q.id, q, false), q.reverse?.let { Card("${q.id}~r", q, true) }) }
    }

    private suspend fun cardHistory(e: Long): Map<String, List<Attempt>> {
        val overridden = dao.overrides(e).toSet()
        return dao.attempts(e).groupBy({ it.cardKey }) {
            Attempt(LocalDate.parse(it.logicalDate), Grade.valueOf(it.grade), it.scheduling, it.id in overridden)
        }
    }

    suspend fun reciteQueue(a: Active): List<Card> {
        val today = a.today()
        val mission = mission(a)
        val all = cards(a, mission).associateBy { it.key }
        val sr = SrScheduler(a.settings.quiz.spacedRepetition.preset, a.settings.quiz.spacedRepetition.maxIntervalDays)
        val history = cardHistory(a.enrollment.id)
        val states: Map<String, CardState> = history.mapValues { (k, at) -> sr.replay(k, at) }
        val doneToday = history.filter { (_, at) -> at.any { it.date == today && it.scheduling } }.keys
        val newToday = history.count { (_, at) -> at.first().date == today }
        val cfg = if (mission.status is DayStatus.Maintenance) a.roadmap.maintenance?.dailyRecite ?: a.settings.quiz.dailyRecite else a.settings.quiz.dailyRecite
        val remaining = cfg.questionsPerDay - doneToday.size
        if (remaining <= 0) return emptyList()
        return ReciteQueue.build(all.keys.filter { it !in doneToday }, states - doneToday, today, remaining, cfg.maxNewPerDay, newToday)
            .mapNotNull { all[it] }
    }

    /** Practice drills: they don't move the review schedule (failures still count as lapses), and earn practice XP. */
    suspend fun drillQueue(a: Active, drill: Drill): List<Card> = when (drill) {
        Drill.Daily -> reciteQueue(a)
        Drill.Weak -> {
            val all = cards(a, mission(a)).associateBy { it.key }
            dao.attempts(a.enrollment.id).filter { it.grade == Grade.AGAIN.name && !it.correct }.groupingBy { it.cardKey }.eachCount()
                .entries.sortedByDescending { it.value }.mapNotNull { all[it.key] }.take(20)
        }
        Drill.Speed -> cards(a, mission(a)).filter { it.question.type != "flashcard" }.shuffled().take(60)
    }

    fun evaluate(a: Active, card: Card, response: Response): Evaluation {
        val q = a.settings.quiz
        val base = Answers.Rules().with(q.normalization)
        return Answers.evaluate(card.question, card.reverse, response, base, q.decimalComma)
    }

    /** Stores the attempt immediately (never lost), awards answer XP within the daily cap, completes recite tasks. Returns the attempt id. */
    suspend fun submit(a: Active, card: Card, response: String, grade: Grade, correct: Boolean, ms: Long, practice: Boolean = false): Long {
        val e = a.enrollment.id
        val today = a.today().toString()
        val now = nowMs()
        val id = db.withTransaction {
            val id = dao.insertAttempt(AttemptEntity(enrollmentId = e, cardKey = card.key, response = response, grade = grade.name, correct = correct,
                scheduling = !practice, responseMs = ms, at = now, logicalDate = today))
            val cap = a.settings.scoring.answerXp.dailyCap.coerceAtMost(1000)
            val xp = (if (practice) a.settings.scoring.answerXp.correctPractice else a.settings.scoring.answerXp.correctReview).coerceIn(0, 20)
            // "ans:p" keeps practice XP under the same daily answer cap ("ans:" prefix).
            if (correct && xp > 0 && dao.xpOn(today, "ans:") + xp <= cap)
                dao.insertXp(XpEntity(enrollmentId = e, sourceKey = (if (practice) "ans:p" else "ans:") + id, amount = xp,
                    reason = if (practice) "Practice answer" else "Correct answer", reversesId = null, at = now, logicalDate = today))
            id
        }
        completeReciteTasks(a)
        return id
    }

    suspend fun overrideAttempt(attemptId: Long) = dao.insertOverride(OverrideEntity(attemptId, nowMs()))

    private suspend fun completeReciteTasks(a: Active) {
        val today = a.today()
        val answered = dao.attempts(a.enrollment.id).count { it.logicalDate == today.toString() && it.scheduling }
        val noMore = reciteQueue(a).isEmpty()
        mission(a).items.filter { it.task.completion.mode == "recite" && !it.done && it.state != TaskState.SKIPPED }
            .filter { answered >= (it.task.completion.count ?: 0) || noMore }
            .forEach { setState(a, it, TaskState.COMPLETED) }
    }

    // ---- safety copies (REL-02, VER-05) ----

    /** Copies the database file; keeps the two newest copies. */
    suspend fun backupDb(reason: String): Path = withContext(Dispatchers.IO) {
        db.useWriterConnection { c -> c.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { it.step() } }
        val dir = dataPath("backups").also { fs.createDirectories(it) }
        val out = dir / "${nowMs()}-$reason.db"
        fs.copy(Env.platform.databasePath.toPath(), out)
        fs.list(dir).sortedByDescending { it.name }.drop(2).forEach { fs.delete(it) }
        out
    }

    // ---- roadmap update: new version, same enrollment, progress kept (05-engine-flows §4) ----

    suspend fun planUpdate(a: Active, new: RtrFile): UpdatePlan {
        val diff = Differ.diff(a.roadmap, new)
        val completed = dao.progress(a.enrollment.id).filter { it.state == TaskState.COMPLETED.name }.map { it.taskKey }.toSet()
        val renamedTo = diff.renamed.entries.associate { it.value to it.key }
        return UpdatePlan(diff, diff.significant.filter { it in completed || renamedTo[it] in completed })
    }

    /** reopen = put significantly changed completed tasks back to available. XP is never touched (COMPATIBILITY §6.3). */
    suspend fun applyUpdate(a: Active, files: List<SourceFile>, new: RtrFile, plan: UpdatePlan, reopen: Boolean) {
        backupDb("pre-update")
        val versionId = store(files, new)
        val e = a.enrollment.id
        val now = nowMs()
        val today = a.today().toString()
        db.withTransaction {
            dao.setVersion(e, versionId)
            // shortcut: XP source keys keep the old instance key, so a renamed task that is reopened and re-completed earns XP again; add an alias table if it matters.
            plan.diff.renamed.forEach { (old, newId) -> dao.rekey(e, old, newId) }
            if (reopen) {
                val rows = dao.progress(e).filter { it.taskKey in plan.changedCompleted && it.state == TaskState.COMPLETED.name }
                dao.upsertProgress(rows.map { it.copy(state = TaskState.AVAILABLE.name, updatedAt = now) })
                dao.insertEvents(rows.map { TaskEventEntity(enrollmentId = e, instanceKey = it.instanceKey, toState = TaskState.AVAILABLE.name, cause = "migration", at = now, logicalDate = today) })
            }
        }
    }

    // ---- export / restore ----

    private val archiveJson = Json { ignoreUnknownKeys = false }

    suspend fun exportArchive(): String = withContext(Dispatchers.IO) {
        val versions = dao.allVersions().map { v -> VersionDump(v, readDir(v.dir).map { it.second }) }
        archiveJson.encodeToString(Archive.serializer(), Archive("rtr-progress/1", nowMs(), versions, dao.allEnrollments(),
            dao.allProgress(), dao.allEvents(), dao.allDays(), dao.allAttempts(), dao.allOverrides(), dao.allXp(), dao.allFocus(), dao.allBlocks(), dao.allRepeats(), dao.allJournal(), dao.allPauses(), io.github.luffy016.roottoreal.apply.TrackerStore.export(),
            Hooks.export().takeIf { Hooks.state.value != io.github.luffy016.roottoreal.hooks.HookState() }))
    }

    /** Parses and checks an untrusted archive without changing anything. Throws with a readable message. */
    suspend fun readArchive(text: String): Archive = withContext(Dispatchers.Default) {
        val a = try { archiveJson.decodeFromString(Archive.serializer(), text) } catch (e: Exception) { error("This isn't a ROOT//TO//REAL backup file.") }
        require(a.format == "rtr-progress/1") { "This backup uses format ${a.format}; this app reads rtr-progress/1." }
        a.versions.forEach { v ->
            val r = RtrLoader.load(v.files.mapIndexed { i, t -> SourceFile("$i.json", t) })
            require(r is LoadResult.Ok) { "The backup contains a roadmap that doesn't validate (${v.entity.title})." }
        }
        a
    }

    /** Replaces all data in one transaction, after a safety copy. */
    suspend fun restore(a: Archive) {
        backupDb("pre-restore")
        val versions = withContext(Dispatchers.IO) {
            a.versions.map { v ->
                val dir = dataPath("roadmaps", v.entity.externalId, "${v.entity.version}-r${v.entity.id}-${nowMs()}")
                writeDir(dir, v.files)
                v.entity.copy(dir = dir.toString())
            }
        }
        db.withTransaction {
            dao.wipeJournal(); dao.wipePauses(); dao.wipeRepeats(); dao.wipeBlocks(); dao.wipeFocus(); dao.wipeXp(); dao.wipeOverrides(); dao.wipeAttempts(); dao.wipeDays(); dao.wipeEvents(); dao.wipeProgress(); dao.wipeEnrollments(); dao.wipeVersions()
            dao.putVersions(versions); dao.putEnrollments(a.enrollments); dao.putProgress(a.progress); dao.putEvents(a.events)
            dao.putDays(a.days); dao.putAttempts(a.attempts); dao.putOverrides(a.overrides); dao.putXp(a.xp)
            dao.putFocus(a.focus); dao.putBlocks(a.blocks); dao.putRepeats(a.repeats); dao.putJournal(a.journal); dao.putPauses(a.pauses)
        }
        cache.clear()
        // Older backups have no tracker: keep the current one rather than wiping it.
        a.tracker?.let { io.github.luffy016.roottoreal.apply.TrackerStore.restore(it) }
        a.hooks?.let(Hooks::restore)
    }

    // ---- F*CK//DISTRACTIONS ----

    suspend fun logicalToday(): LocalDate = active()?.today() ?: today()

    suspend fun startFocus(f: FocusSessionEntity): Long = dao.insertFocus(f)

    suspend fun logBlock(sessionId: Long, pkg: String, action: String) =
        dao.insertBlock(BlockEventEntity(sessionId = sessionId, packageName = pkg, at = nowMs(), action = action))

    /** Ends a session once; completed sessions of 15+ minutes earn focus XP within the daily cap (07 §2). */
    suspend fun endFocus(id: Long, at: Long, reason: String, minutes: Int, completed: Boolean) {
        val a = active()
        db.withTransaction {
            if (dao.endFocus(id, at, reason) == 0) return@withTransaction // already ended
            val s = a?.settings?.scoring?.focusXp ?: return@withTransaction
            if (!completed || minutes < s.minSessionMinutes) return@withTransaction
            val today = a.today().toString()
            val usedMin = dao.xpOn(today, "focus:") / maxOf(1, s.xp) * s.perMinutes
            val counted = minOf(minutes, maxOf(0, s.dailyCapMinutes.coerceAtMost(1440) - usedMin))
            val xp = counted / s.perMinutes * s.xp.coerceIn(0, 20)
            if (xp > 0) dao.insertXp(XpEntity(enrollmentId = a.enrollment.id, sourceKey = "focus:$id", amount = xp,
                reason = "Focus session ($minutes min)", reversesId = null, at = nowMs(), logicalDate = today))
        }
        if (a != null && completed && minutes >= 10) keepDay(a)
    }

    fun blockCount(id: Long) = dao.blockCount(id)
    fun focusMinutesOn(day: LocalDate) = dao.focusMinutesOn(day.toString())

    // ---- statistics: read-only streams of stored records ----
    fun xpFlow() = dao.xpFlow()
    fun daysFlow(e: Long) = dao.daysFlow(e)
    fun attemptsFlow(e: Long) = dao.attemptsFlow(e)
    fun progressFlow(e: Long) = dao.progressFlow(e)
    fun focusFlow() = dao.focusFlow()

    // ---- journal ----
    fun journalFlow(e: Long) = dao.journalFlow(e)
    suspend fun saveJournal(a: Active, date: LocalDate, day: Int?, text: String, feeling: Int) =
        dao.upsertJournal(JournalEntity(a.enrollment.id, date.toString(), day, text.take(4000), feeling.coerceIn(0, 4), nowMs()))

    // ---- camp mode (pause) ----
    /** Pauses from [start] for [days] days; capped by the roadmap's maxPauseDays. Starting today only if nothing is done today. */
    suspend fun pause(a: Active, start: LocalDate, days: Int) {
        val n = days.coerceIn(1, a.settings.schedule.maxPauseDays.coerceIn(1, 60))
        dao.upsertPause(PauseEntity(a.enrollment.id, start.toString(), start.plusDays(n - 1L).toString()))
    }
    /** Ends a running or upcoming pause the day before [today] (or removes it if it hasn't started). */
    suspend fun endPause(a: Active, today: LocalDate) {
        dao.pauses(a.enrollment.id).filter { LocalDate.parse(it.endDate) >= today }.forEach { p ->
            val start = LocalDate.parse(p.startDate)
            db.withTransaction {
                dao.deletePause(a.enrollment.id, p.startDate)
                if (start < today) dao.upsertPause(p.copy(endDate = today.minusDays(1).toString()))
            }
        }
    }
    suspend fun activePause(a: Active, today: LocalDate): PauseEntity? =
        dao.pauses(a.enrollment.id).firstOrNull { LocalDate.parse(it.endDate) >= today }
}

private fun Progress.toEntity(e: Long, now: Long, checked: String) =
    TaskProgressEntity(e, instanceKey, taskKey, originDay, assignedDate.toString(), state.name, carryCount, checked, now)
