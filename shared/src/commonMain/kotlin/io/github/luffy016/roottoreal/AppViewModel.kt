package io.github.luffy016.roottoreal

import io.github.luffy016.rtr.plusDays
import io.github.luffy016.rtr.minusDays
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.luffy016.roottoreal.data.Active
import io.github.luffy016.roottoreal.data.Archive
import io.github.luffy016.roottoreal.data.Card
import io.github.luffy016.roottoreal.data.UpdatePlan
import io.github.luffy016.rtr.Grade
import io.github.luffy016.rtr.Response
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.rtr.Finding
import io.github.luffy016.rtr.LoadResult
import io.github.luffy016.rtr.Mission
import io.github.luffy016.rtr.MissionItem
import io.github.luffy016.rtr.RtrFile
import io.github.luffy016.rtr.RtrLoader
import io.github.luffy016.rtr.Severity
import io.github.luffy016.rtr.SourceFile
import io.github.luffy016.rtr.TaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import io.github.luffy016.roottoreal.hooks.claimBonus
import io.github.luffy016.roottoreal.hooks.keepDay
import io.github.luffy016.roottoreal.hooks.snapshot

sealed interface ImportUi {
    data object Idle : ImportUi
    data object Working : ImportUi
    data class Failed(val findings: List<Finding>, val pasted: Boolean = false) : ImportUi
    /** update != null: same roadmap id as the active one, so it can be updated in place. */
    data class Preview(val roadmap: RtrFile, val files: List<SourceFile>, val warnings: List<Finding>, val update: UpdatePlan? = null, val pasted: Boolean = false) : ImportUi
}

data class Feedback(val correct: Boolean, val canonical: String, val explanation: String?, val attemptId: Long, val overridable: Boolean, val overridden: Boolean = false)

data class ReciteUi(val queue: List<Card>, val index: Int = 0, val feedback: Feedback? = null, val answered: Int = 0, val correct: Int = 0,
    val drill: io.github.luffy016.roottoreal.data.Drill = io.github.luffy016.roottoreal.data.Drill.Daily, val endsAt: Long? = null) {
    val practice get() = drill != io.github.luffy016.roottoreal.data.Drill.Daily
    val card get() = queue.getOrNull(index)
}

data class TodayUi(val active: Active, val mission: Mission, val checked: Map<String, Set<String>>)

class AppViewModel(val repo: Repo) : ViewModel() {

    private val _today = MutableStateFlow<TodayUi?>(null)
    val today = _today.asStateFlow()
    private val _ready = MutableStateFlow(0)
    /** Practice cards available right now, shown before starting a session. */
    val ready = _ready.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded = _loaded.asStateFlow()
    private val _import = MutableStateFlow<ImportUi>(ImportUi.Idle)
    val import = _import.asStateFlow()
    private val writes = Mutex() // single writer: closing and user actions never interleave

    init { refresh() }

    fun refresh() = viewModelScope.launch {
        writes.withLock {
            if (Env.platform.previewDays > 0) Env.platform.seed(repo)
            val a0 = repo.active()
            if (a0 == null) { _today.value = null; _loaded.value = true; return@withLock }
            repo.catchUp(a0)
            val a = repo.active()!!
            repo.claimBonus(a) // today's side quest opens its chest as soon as it's done
            _today.value = TodayUi(a, repo.mission(a), repo.checked(a.enrollment.id))
            // Reminders follow the day: done, learned habit time, days away. Re-arm only when that changed.
            val before = io.github.luffy016.roottoreal.hooks.Hooks.snapshot()
            if (repo.snapshot(a) != before) Env.platform.scheduleReminders()
            Env.platform.refreshWidget()
            _ready.value = repo.reciteQueue(a).size
            ReminderPrefs.rememberDayStart(a.enrollment.dayStartMin)
            _loaded.value = true
        }
    }

    fun setState(item: MissionItem, to: TaskState) = act { repo.setState(it, item, to) }
    fun saveJournal(text: String, feeling: Int) = act { a -> repo.saveJournal(a, a.today(), (repo.mission(a).status as? io.github.luffy016.rtr.DayStatus.Journey)?.day, text, feeling) }
    fun makeCamp(startTomorrow: Boolean, days: Int) = act { a -> repo.pause(a, a.today().plusDays(if (startTomorrow) 1 else 0), days) }
    fun breakCamp() = act { a -> repo.endPause(a, a.today()) }
    /** Starts the same roadmap again with day 1 on [date]; the current run is archived with its history. */
    fun restartOn(date: kotlinx.datetime.LocalDate) = act { a -> repo.activate(a.enrollment.versionId, date, 1) }
    fun backupNow() = viewModelScope.launch {
        _message.value = runCatching { val j = writes.withLock { repo.exportArchive() }; "Backup saved to " + withContext(Dispatchers.IO) { Env.platform.saveBackup(j) } + "." }
            .getOrElse { "Backup failed: ${it.message}" }
    }
    fun previewNotifications() = viewModelScope.launch(Dispatchers.Default) {
        if (!Env.platform.previewNotifications()) _message.value = "Turn on notifications for ROOT//TO//REAL first (system settings), then try again."
    }
    fun toggleCheck(item: MissionItem, id: String) = act { repo.toggleCheck(it, item, id) }
    /** 10 minutes of focus without a quest: the day still counts for the streak. */
    fun keepDay() = act { repo.keepDay(it) }

    private fun act(block: suspend (Active) -> Unit) = viewModelScope.launch {
        writes.withLock { _today.value?.active?.let { block(it) } }
        refresh()
    }

    private val _recite = MutableStateFlow<ReciteUi?>(null)
    val recite = _recite.asStateFlow()
    private var shownAt = 0L

    fun startRecite(drill: io.github.luffy016.roottoreal.data.Drill = io.github.luffy016.roottoreal.data.Drill.Daily) = viewModelScope.launch {
        val a = _today.value?.active ?: return@launch
        _recite.value = ReciteUi(writes.withLock { repo.drillQueue(a, drill) }, drill = drill,
            endsAt = if (drill == io.github.luffy016.roottoreal.data.Drill.Speed) nowMs() + 60_000 else null)
        shownAt = nowMs()
    }

    /** Auto-graded answer: evaluate, store at once, show feedback. */
    fun answer(response: Response, text: String) = viewModelScope.launch {
        val a = _today.value?.active ?: return@launch
        val ui = _recite.value ?: return@launch
        val card = ui.card ?: return@launch
        val ev = repo.evaluate(a, card, response)
        val id = writes.withLock { repo.submit(a, card, text, if (ev.correct) Grade.GOOD else Grade.AGAIN, ev.correct, nowMs() - shownAt, ui.practice) }
        // Speed round: no feedback pause, straight to the next card.
        if (ui.drill == io.github.luffy016.roottoreal.data.Drill.Speed) {
            _recite.value = ui.copy(index = ui.index + 1, answered = ui.answered + 1, correct = ui.correct + if (ev.correct) 1 else 0)
            shownAt = nowMs(); return@launch
        }
        _recite.value = ui.copy(
            feedback = Feedback(ev.correct, ev.canonical, card.question.explanation, id, overridable = !ev.correct),
            answered = ui.answered + 1, correct = ui.correct + if (ev.correct) 1 else 0,
            // Wrong in Daily Recite: ask again a few cards later (relearning step, 06 §4.1).
            queue = if (ev.correct || ui.practice) ui.queue else ui.queue.toMutableList().apply { add(minOf(size, ui.index + 4), card) },
        )
    }

    /** Self-graded flashcard. */
    fun grade(grade: Grade) = viewModelScope.launch {
        val a = _today.value?.active ?: return@launch
        val ui = _recite.value ?: return@launch
        val card = ui.card ?: return@launch
        val ok = grade != Grade.AGAIN
        writes.withLock { repo.submit(a, card, "self:${grade.name}", grade, ok, nowMs() - shownAt, ui.practice) }
        _recite.value = ui.copy(index = ui.index + 1, answered = ui.answered + 1, correct = ui.correct + if (ok) 1 else 0,
            queue = if (ok) ui.queue else ui.queue.toMutableList().apply { add(minOf(size, ui.index + 4), card) })
        shownAt = nowMs()
    }

    fun overrideLast() = viewModelScope.launch {
        val ui = _recite.value ?: return@launch
        val fb = ui.feedback ?: return@launch
        writes.withLock { repo.overrideAttempt(fb.attemptId) }
        // The re-queued copy is no longer needed once the learner was right.
        val q = ui.queue.toMutableList().apply { val i = indexOfLast { it == ui.card }; if (i > ui.index) removeAt(i) }
        _recite.value = ui.copy(queue = q, feedback = fb.copy(overridden = true, overridable = false))
    }

    fun next() {
        val ui = _recite.value ?: return
        _recite.value = ui.copy(index = ui.index + 1, feedback = null)
        shownAt = nowMs()
        refresh()
    }

    fun endRecite() {
        val ui = _recite.value
        // Finished a real training session: SWIGO remembers it on the widget for a while.
        if (ui != null && ui.answered > 0 && !ui.practice)
            io.github.luffy016.roottoreal.widget.Swigo.event("training:${_today.value?.mission?.date}", "proud",
                io.github.luffy016.roottoreal.widget.Swigo.TRAINING_DONE, 3, mapOf("right" to "${ui.correct}/${ui.answered}"))
        _recite.value = null; refresh()
    }

    /** Files the user picked, already read by the screen ([tooBig] names any over 20 MB). */
    fun importFiles(files: List<SourceFile>, tooBig: String? = null) = viewModelScope.launch {
        if (files.isEmpty() && tooBig == null) return@launch
        pasted = emptyList()
        _import.value = if (tooBig != null) ImportUi.Failed(listOf(Finding("E101", Severity.ERROR, tooBig, "", "$tooBig is larger than 20 MB.")))
        else { _import.value = ImportUi.Working; check(files) }
    }

    private suspend fun check(fs: List<SourceFile>): ImportUi = when (val r = repo.validate(fs)) {
        is LoadResult.Ok -> {
            val active = _today.value?.active
            val plan = active?.takeIf { it.roadmap.roadmap!!.id == r.roadmap.roadmap!!.id }?.let { repo.planUpdate(it, r.roadmap) }
            ImportUi.Preview(r.roadmap, fs, r.findings.filter { it.severity != Severity.ERROR }, plan, pasted = pasted.isNotEmpty())
        }
        is LoadResult.Failed -> ImportUi.Failed(r.findings, pasted = pasted.isNotEmpty())
    }

    /** Text copied from an AI chat. [append] adds it to what was pasted before, so a roadmap sent in several replies can be pasted one reply at a time. */
    private var pasted = emptyList<SourceFile>()
    fun paste(text: String?, append: Boolean) {
        if (text.isNullOrBlank()) { _message.value = "The clipboard is empty. Copy the AI's reply first, then tap Paste."; return }
        if (text.length > RtrLoader.MAX_BYTES) { _message.value = "That text is larger than 20 MB."; return }
        pasted = (if (append) pasted else emptyList()) + SourceFile("Pasted reply ${if (append) pasted.size + 1 else 1}", text)
        viewModelScope.launch { _import.value = ImportUi.Working; _import.value = check(pasted) }
    }

    fun cancelImport() { _import.value = ImportUi.Idle; pasted = emptyList() }

    fun confirmUpdate(p: ImportUi.Preview, reopen: Boolean) = viewModelScope.launch {
        val a = _today.value?.active ?: return@launch
        writes.withLock { repo.applyUpdate(a, p.files, p.roadmap, p.update!!, reopen) }
        _import.value = ImportUi.Idle
        _message.value = "Updated to v${p.roadmap.roadmap!!.version}. Progress kept."
        refresh()
    }

    // ---- export / restore ----
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    fun clearMessage() { _message.value = null }
    private val _restore = MutableStateFlow<Archive?>(null)
    val restore = _restore.asStateFlow()

    /** Writes a full backup through [write] (the screen's save dialog). */
    fun export(write: suspend (ByteArray) -> Unit) = viewModelScope.launch {
        _message.value = runCatching {
            val text = writes.withLock { repo.exportArchive() }
            withContext(Dispatchers.IO) { write(text.encodeToByteArray()) }
            "Backup saved."
        }.getOrElse { "Backup failed: ${it.message}" }
    }

    /** A backup file the user picked; null text means it was over the size limit. */
    fun pickRestore(text: String?) = viewModelScope.launch {
        runCatching {
            repo.readArchive(text ?: error("This file is too large to be a ROOT//TO//REAL backup."))
        }.onSuccess { _restore.value = it }.onFailure { _message.value = it.message }
    }

    fun cancelRestore() { _restore.value = null }

    fun confirmRestore() = viewModelScope.launch {
        val a = _restore.value ?: return@launch
        _restore.value = null
        _message.value = runCatching { writes.withLock { repo.restore(a) }; "Backup restored." }.getOrElse { "Restore failed, nothing changed: ${it.message}" }
        refresh()
    }

    fun confirmImport(p: ImportUi.Preview, startDate: LocalDate, joinDay: Int) = viewModelScope.launch {
        writes.withLock {
            val id = repo.store(p.files, p.roadmap)
            repo.activate(id, startDate, joinDay)
        }
        _import.value = ImportUi.Idle
        refresh()
    }
}
