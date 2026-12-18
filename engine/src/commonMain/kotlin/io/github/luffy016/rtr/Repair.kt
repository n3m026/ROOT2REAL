package io.github.luffy016.rtr

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * Forgiving import. AI tools (free ones especially) forget ids, misspell references, put a task before the one it
 * depends on, or write a question the app can't grade. Instead of refusing the whole roadmap, each such mistake is
 * fixed here and reported as a warning (W400), so the import succeeds and the user can see what changed.
 * Only what no repair can solve (no tasks at all, broken JSON) stays an error.
 */
object Repair {
    private val BUILTIN_TEMPLATES = setOf("rtr.lab", "rtr.project", "rtr.reflection", "rtr.note")
    private val PRIORITIES = setOf("required", "recommended", "optional")
    private val MODES = setOf("manual", "checklist", "timer", "quiz", "recite", "journal")
    private val FREE_ANSWER = setOf("recall", "flashcard")

    fun repair(input: RtrFile, file: String): Pair<RtrFile, List<Finding>> {
        val out = mutableListOf<Finding>()
        fun w(msg: String) { out += Finding("W400", Severity.WARNING, file, "", "Fixed: $msg") }
        var generated = 0

        // ---- days and length ----
        val numbered = input.days.filter { it.day >= 1 }
        if (numbered.size < input.days.size) w("removed ${input.days.size - numbered.size} day(s) without a valid day number.")
        val days0 = numbered.groupBy { it.day }.map { (d, list) ->
            if (list.size > 1) w("day $d was written ${list.size} times; merged into one day.")
            list.first().copy(
                title = list.firstNotNullOfOrNull { it.title }, notes = list.firstNotNullOfOrNull { it.notes },
                type = list.firstOrNull { it.type != "study" }?.type ?: "study", tasks = list.flatMap { it.tasks },
            )
        }.sortedBy { it.day }
        val meta0 = input.roadmap ?: Meta()
        val maxDay = days0.maxOfOrNull { it.day } ?: 0
        val n = when {
            meta0.durationDays >= maxDay && meta0.durationDays > 0 -> meta0.durationDays
            maxDay > 0 -> { if (meta0.durationDays > 0) w("durationDays was ${meta0.durationDays}, but the days go up to $maxDay; set to $maxDay."); maxDay }
            else -> { w("no length given; set durationDays to 30."); 30 }
        }.coerceAtMost(3650)
        val title = meta0.title.ifBlank { "My roadmap" }
        val meta = meta0.copy(
            id = meta0.id.ifBlank { "rtr." + slug(title) }, title = title, durationDays = n,
            version = meta0.version.ifBlank { "1.0.0" }, createdAt = meta0.createdAt.ifBlank { today().toString() },
        )
        if (meta0.id.isBlank()) w("no roadmap id; using \"${meta.id}\". Keep this id when you update the roadmap.")
        val recitePerDay = input.settings?.quiz?.dailyRecite?.questionsPerDay ?: 20
        val quizzes = input.quizzes.mapNotNull { (it["id"] as? JsonPrimitive)?.content }.toSet()
        val templates = input.journalTemplates.mapNotNull { (it["id"] as? JsonPrimitive)?.content }.toSet() + BUILTIN_TEMPLATES

        // ---- task and routine ids (one namespace) ----
        val used = HashSet<String>()
        val renamed = HashMap<String, String>()
        fun uniqueId(raw: String, fallback: String, used: MutableSet<String>, what: String): String {
            val base = sanitize(raw).ifBlank { generated++; sanitize(fallback) }
            if (raw.isNotBlank() && base != raw) w("$what id \"$raw\" had invalid characters; now \"$base\".")
            var id = base; var i = 2
            while (id in used) id = "${base.take(58)}-${i++}"
            if (id != base) w("$what id \"$base\" was used twice; one is now \"$id\".")
            used += id
            if (raw.isNotBlank() && raw !in renamed) renamed[raw] = id
            return id
        }

        fun fixTask(t: Task, id: String, where: String, routine: Boolean): Task {
            var c = t.completion
            val needsManual = when (c.mode) {
                "checklist" -> c.checklist.isEmpty()
                "timer" -> c.minMinutes == null
                "quiz" -> c.quiz == null || c.quiz !in quizzes
                "journal" -> c.journalTemplate == null || c.journalTemplate !in templates
                else -> c.mode !in MODES
            }
            if (needsManual) { w("$where: completion \"${c.mode}\" was incomplete or unknown; now a manual tick."); c = c.copy(mode = "manual") }
            if (c.mode == "recite" && c.count == null) c = c.copy(count = recitePerDay)
            if (c.checklist.isNotEmpty()) {
                val seen = HashSet<String>()
                c = c.copy(checklist = c.checklist.mapIndexed { i, item ->
                    var cid = item.id.ifBlank { "c${i + 1}" }; var k = 2
                    while (cid in seen) cid = "${item.id.ifBlank { "c" }}-${k++}"
                    seen += cid; item.copy(id = cid, text = item.text.ifBlank { "Step ${i + 1}" })
                })
            }
            val minutes = when {
                t.durationMinutes < 1 -> { w("$where: duration ${t.durationMinutes} min; set to 30."); 30 }
                t.durationMinutes > 1440 -> { w("$where: duration over a day; set to 1440 min."); 1440 }
                else -> t.durationMinutes
            }
            val priority = if (t.priority in PRIORITIES) t.priority else { w("$where: unknown priority \"${t.priority}\"; set to required."); "required" }
            val schedule = when {
                routine && t.schedule == null -> { w("$where had no schedule; it now repeats every day."); RoutineSchedule() }
                !routine && t.schedule != null -> { w("$where is inside a day, so its schedule was removed."); null }
                else -> t.schedule
            }
            return t.copy(id = id, title = t.title.ifBlank { "Task" }, durationMinutes = minutes, priority = priority,
                completion = c, schedule = schedule, tags = t.tags.distinct())
        }

        var days = days0.map { d ->
            d.copy(tasks = d.tasks.mapIndexed { i, t ->
                val id = uniqueId(t.id, "d${d.day.toString().padStart(3, '0')}-${i + 1}", used, "Day ${d.day} task")
                fixTask(t, id, "Day ${d.day}, task \"${t.title.ifBlank { id }}\"", routine = false)
            })
        }
        val routines = input.routines.mapIndexed { i, t ->
            fixTask(t, uniqueId(t.id, "routine-${i + 1}", used, "Routine"), "Routine \"${t.title.ifBlank { "#${i + 1}" }}\"", routine = true)
        }.map { rt -> rt.copy(schedule = rt.schedule?.let { clampSchedule(it, n) }) }
        val maintenance = input.maintenance?.let { m ->
            m.copy(routines = m.routines.mapIndexed { i, t ->
                fixTask(t, uniqueId(t.id, "maintenance-${i + 1}", used, "Maintenance routine"), "Maintenance routine \"${t.title}\"", routine = true)
            })
        }

        // ---- dependencies: same or earlier day, existing, acyclic ----
        val dayOf = days.flatMap { d -> d.tasks.map { it.id to d.day } }.toMap()
        val routineIds = routines.map { it.id }.toSet()
        days = days.map { d ->
            d.copy(tasks = d.tasks.map { t ->
                val keep = t.dependsOn.mapNotNull { dep ->
                    val target = renamed[dep] ?: dep
                    val why = when {
                        target in routineIds -> "a repeating routine"
                        target !in dayOf -> "a task that doesn't exist"
                        dayOf.getValue(target) > d.day -> "a task on a later day (${dayOf[target]})"
                        target == t.id -> "itself"
                        else -> null
                    }
                    if (why != null) { w("Day ${d.day}, task \"${t.title}\": removed its dependency on \"$dep\" ($why)."); null } else target
                }.distinct()
                t.copy(dependsOn = keep)
            })
        }
        while (true) {
            val cycle = Validator.findCycle(days.flatMap { it.tasks }.associate { it.id to it.dependsOn }) ?: break
            val inCycle = cycle.toSet()
            w("tasks ${cycle.distinct().joinToString(", ")} depended on each other in a loop; those dependencies were removed.")
            days = days.map { d -> d.copy(tasks = d.tasks.map { if (it.id in inCycle) it.copy(dependsOn = it.dependsOn.filterNot { x -> x in inCycle }) else it }) }
        }

        // ---- rest days hold only optional work ----
        days = days.map { d ->
            if (d.type != "rest" || d.tasks.all { it.priority == "optional" }) d
            else { w("day ${d.day} is a rest day; its tasks are now optional."); d.copy(tasks = d.tasks.map { it.copy(priority = "optional") }) }
        }

        // ---- resources: unique ids, references that exist ----
        val resources = input.resources.filter { it.id == null || it.id.isNotBlank() }.distinctBy { it.id ?: it.hashCode().toString() }
            .map { it.copy(title = it.title.ifBlank { it.id ?: "Resource" }) }
        if (resources.size < input.resources.size) w("removed ${input.resources.size - resources.size} duplicate resource(s).")
        val resourceIds = resources.mapNotNull { it.id }.toSet()
        fun fixRefs(t: Task, where: String): Task {
            val bad = t.resources.filterIsInstance<JsonPrimitive>().map { it.content }.filter { it !in resourceIds }
            if (bad.isEmpty()) return t
            w("$where: removed unknown resource reference(s) ${bad.joinToString()}.")
            return t.copy(resources = t.resources.filterNot { it is JsonPrimitive && it.content in bad })
        }
        days = days.map { d -> d.copy(tasks = d.tasks.map { fixRefs(it, "Day ${d.day}, task \"${it.title}\"") }) }
        val routines2 = routines.map { fixRefs(it, "Routine \"${it.title}\"") }
        val maintenance2 = maintenance?.let { m -> m.copy(routines = m.routines.map { fixRefs(it, "Maintenance routine \"${it.title}\"") }) }

        // ---- phases: inside the plan, in order, no overlap ----
        var nextFree = 1
        val phases = input.phases.filter { it.fromDay >= 1 && it.toDay >= it.fromDay }.sortedBy { it.fromDay }.mapIndexedNotNull { i, p ->
            val from = maxOf(p.fromDay, nextFree); val to = minOf(p.toDay, n)
            if (from > to) { w("phase \"${p.title}\" overlapped the previous one or lay outside the plan; removed."); return@mapIndexedNotNull null }
            if (from != p.fromDay || to != p.toDay) w("phase \"${p.title}\" moved to days $from–$to so phases don't overlap.")
            nextFree = to + 1
            p.copy(id = p.id.ifBlank { "phase-${i + 1}" }, title = p.title.ifBlank { "Phase ${i + 1}" }, fromDay = from, toDay = to)
        }
        if (phases.size < input.phases.size && input.phases.any { it.fromDay < 1 || it.toDay < it.fromDay }) w("removed phase(s) with an invalid day range.")

        // ---- questions: valid ids, gradable answers ----
        val qUsed = HashSet<String>()
        val allTaskIds = dayOf.keys + routineIds
        val tracksSoFar = input.tracks.map { it.id }.toMutableSet()
        val questions = input.questions.mapIndexedNotNull { i, q0 ->
            var q = q0.copy(id = uniqueId(q0.id, "q-${i + 1}", qUsed, "Question"))
            q.unlock?.task?.let { t ->
                val target = renamed[t] ?: t
                q = if (target in allTaskIds) q.copy(unlock = q.unlock?.copy(task = target))
                else { w("question \"${q.id}\" unlocked after a task that doesn't exist; it now unlocks from the start."); q.copy(unlock = q.unlock?.copy(task = null)) }
            }
            if (q.reverse != null && q.type !in FREE_ANSWER) { w("question \"${q.id}\": only recall and flashcard can be reversed; reverse removed."); q = q.copy(reverse = null) }
            q.track?.let { tracksSoFar += it } // missing tracks are added below
            val problems = mutableListOf<String>()
            Validator.checkQuestion(q, tracksSoFar, allTaskIds) { _, _, msg -> problems += msg }
            if (problems.isNotEmpty()) { w("removed question \"${q.id}\": ${problems.first().substringAfter(": ")}"); null } else q
        }

        // ---- tracks: every referenced track exists, ids unique ----
        val referenced = (days.flatMap { it.tasks } + routines2 + (maintenance2?.routines ?: emptyList())).mapNotNull { it.track } + questions.mapNotNull { it.track }
        val tracks0 = input.tracks.filter { it.id.isNotBlank() }.distinctBy { it.id }.map { it.copy(title = it.title.ifBlank { pretty(it.id) }) }
        val missingTracks = referenced.distinct().filter { r -> tracks0.none { it.id == r } }
        if (missingTracks.isNotEmpty()) w("added track(s) that were used but not defined: ${missingTracks.joinToString()}.")
        val tracks = tracks0 + missingTracks.map { Track(it, pretty(it)) }

        val milestones = input.milestones.mapIndexed { i, m -> m.copy(id = m.id.ifBlank { "milestone-${i + 1}" }) }.distinctBy { it.id }

        // ---- dates and times the app parses ----
        val settings = input.settings?.let { s ->
            val p = s.profile
            val start = p.startDate?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
            if (p.startDate != null && start == null) w("start date \"${p.startDate}\" isn't YYYY-MM-DD; removed (you choose the start date when importing).")
            val dayStart = p.dayStartsAt.takeIf { runCatching { LocalTime.parse(it) }.isSuccess }
                ?: "04:00".also { w("day start \"${p.dayStartsAt}\" isn't HH:MM; set to 04:00.") }
            s.copy(profile = p.copy(startDate = start, dayStartsAt = dayStart))
        }

        if (generated > 0) w("$generated task or question id(s) were missing and have been generated.")
        return input.copy(
            roadmap = meta, settings = settings, days = days, routines = routines2, maintenance = maintenance2, resources = resources,
            phases = phases, questions = questions, tracks = tracks, milestones = milestones,
        ) to out
    }

    private fun clampSchedule(s: RoutineSchedule, n: Int): RoutineSchedule {
        val from = (s.fromDay ?: 1).coerceIn(1, n); val to = (s.toDay ?: n).coerceIn(1, n)
        return s.copy(
            fromDay = s.fromDay?.let { minOf(from, to) }, toDay = s.toDay?.let { maxOf(from, to) },
            every = s.every?.takeIf { it >= 1 }, days = s.days?.filter { it in 1..n }, exceptDays = s.exceptDays.filter { it in 1..n },
        )
    }

    /** Lowercase letters, digits, '.', '_' and '-'; starts and ends with a letter or digit; at most 64 characters. */
    internal fun sanitize(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9._-]+"), "-").take(64).trim('-', '.', '_')

    private fun slug(s: String) = sanitize(s.replace(Regex("[._]+"), "-")).take(48).trim('-').ifBlank { "roadmap" }
    private fun pretty(id: String) = id.replace(Regex("[-_.]+"), " ").replaceFirstChar { it.uppercase() }
}
