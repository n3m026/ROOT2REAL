package io.github.luffy016.rtr

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Stage-4 semantic rules from spec/VALIDATION.md §3.4–3.8. */
object Validator {
    internal val ID = Regex("^[a-z0-9](?:[a-z0-9._-]{0,62}[a-z0-9])?$")
    private val BUILTIN_TEMPLATES = setOf("rtr.lab", "rtr.project", "rtr.reflection", "rtr.note")

    fun validate(r: RtrFile, file: String): List<Finding> {
        val out = mutableListOf<Finding>()
        fun e(code: String, path: String, msg: String) { out += Finding(code, Severity.ERROR, file, path, msg) }
        fun w(code: String, path: String, msg: String) { out += Finding(code, Severity.WARNING, file, path, msg) }
        val meta = r.roadmap ?: return out
        val n = meta.durationDays

        // ids (E310)
        fun dupes(kind: String, ids: List<String>) =
            ids.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { e("E310", "", "The $kind id \"$it\" is used more than once.") }
        val dayTasks = r.days.flatMap { d -> d.tasks.map { d.day to it } }
        val allTaskIds = dayTasks.map { it.second.id } + r.routines.map { it.id } + (r.maintenance?.routines?.map { it.id } ?: emptyList())
        dupes("task/routine", allTaskIds)
        dupes("question", r.questions.map { it.id })
        dupes("track", r.tracks.map { it.id })
        dupes("resource", r.resources.mapNotNull { it.id })
        dupes("milestone", r.milestones.map { it.id })
        (allTaskIds + r.questions.map { it.id }).filterNot { ID.matches(it) }.forEach {
            e("E209", "", "\"$it\" isn't a valid id: use lowercase letters, digits, '.', '_' or '-', starting and ending with a letter or digit.")
        }
        r.days.groupBy { it.day }.filter { it.value.size > 1 }.keys.forEach { e("E311", "/days", "Day $it is defined more than once.") }

        // references (E312)
        val tracks = r.tracks.map { it.id }.toSet()
        val resources = r.resources.mapNotNull { it.id }.toSet()
        val dayOf = dayTasks.associate { (d, t) -> t.id to d }
        val routineIds = r.routines.map { it.id }.toSet()
        val templates = r.journalTemplates.mapNotNull { (it["id"] as? JsonPrimitive)?.content }.toSet() + BUILTIN_TEMPLATES
        val quizzes = r.quizzes.mapNotNull { (it["id"] as? JsonPrimitive)?.content }.toSet()
        val all = dayTasks.map { it.second } + r.routines + (r.maintenance?.routines ?: emptyList())
        all.forEach { t ->
            val where = dayOf[t.id]?.let { "Day $it, task \"${t.title}\"" } ?: "Routine \"${t.title}\""
            if (t.track != null && t.track !in tracks) e("E312", "", "$where uses track \"${t.track}\", which isn't defined in \"tracks\".")
            t.resources.filterIsInstance<JsonPrimitive>().map { it.content }.filter { it !in resources }
                .forEach { e("E312", "", "$where references resource \"$it\", which isn't defined.") }
            t.completion.journalTemplate?.takeIf { it !in templates }?.let { e("E312", "", "$where uses journal template \"$it\", which isn't defined.") }
            t.completion.quiz?.takeIf { it !in quizzes }?.let { e("E312", "", "$where uses quiz \"$it\", which isn't defined.") }
            val needs = mapOf("checklist" to t.completion.checklist.isEmpty(), "timer" to (t.completion.minMinutes == null),
                "quiz" to (t.completion.quiz == null), "recite" to (t.completion.count == null), "journal" to (t.completion.journalTemplate == null))
            if (needs[t.completion.mode] == true) e("E205", "", "$where: completion mode \"${t.completion.mode}\" is missing its required field.")
            if (t.completion.mode !in setOf("manual", "checklist", "timer", "quiz", "recite", "journal")) e("E207", "", "$where: unknown completion mode \"${t.completion.mode}\".")
            if (t.durationMinutes !in 1..1440) e("E208", "", "$where: durationMinutes must be 1–1440.")
        }
        dayTasks.forEach { (_, t) -> if (t.schedule != null) e("E211", "", "Task \"${t.title}\" inside a day can't have a \"schedule\"; make it a routine.") }
        r.routines.forEach { if (it.schedule == null) e("E205", "/routines", "Routine \"${it.title}\" needs a \"schedule\".") }

        // schedule (E320–E327)
        r.days.filter { it.day !in 1..n }.forEach { e("E320", "/days", "Day ${it.day} is outside 1–$n (durationDays).") }
        r.phases.forEach { p -> if (p.fromDay > p.toDay || p.toDay > n) e("E321", "/phases", "Phase \"${p.title}\" has an invalid day range ${p.fromDay}–${p.toDay}.") }
        r.phases.sortedBy { it.fromDay }.zipWithNext().forEach { (a, b) -> if (b.fromDay <= a.toDay) e("E322", "/phases", "Phases \"${a.title}\" and \"${b.title}\" overlap.") }
        r.routines.forEach { rt ->
            val s = rt.schedule ?: return@forEach
            val from = s.fromDay ?: 1; val to = s.toDay ?: n
            if (from > to || to > n) e("E321", "/routines", "Routine \"${rt.title}\" has an invalid day range $from–$to.")
            if ((s.days.orEmpty() + s.exceptDays).any { it !in 1..n }) e("E320", "/routines", "Routine \"${rt.title}\" names a day outside 1–$n.")
            if (Occurrences.daysFor(rt, n).isEmpty()) w("W331", "/routines", "Routine \"${rt.title}\" never occurs.")
        }
        dayTasks.forEach { (d, t) ->
            t.dependsOn.forEach { dep ->
                when {
                    dep in routineIds -> e("E325", "", "Day $d, task \"${t.title}\" depends on routine \"$dep\". Routines repeat, so a dependency on them is ambiguous.")
                    dep !in dayOf -> e("E312", "", "Day $d, task \"${t.title}\" depends on \"$dep\", which isn't defined.")
                    dayOf.getValue(dep) > d -> e("E323", "", "Day $d, task \"${t.title}\" depends on \"$dep\", scheduled on day ${dayOf[dep]}. A task can only depend on tasks from the same or an earlier day.")
                }
            }
        }
        findCycle(dayTasks.associate { it.second.id to it.second.dependsOn })?.let { e("E324", "", "Dependency cycle: ${it.joinToString(" → ")}.") }
        r.days.filter { it.type == "rest" }.forEach { d ->
            if (d.tasks.any { it.priority != "optional" }) e("E326", "/days", "Day ${d.day} is a rest day but has required or recommended tasks.")
        }
        if (all.isEmpty()) e("E327", "", "The roadmap has no tasks and no routines.")
        r.settings?.profile?.dailyMinutes?.let { budget ->
            r.days.forEach { d ->
                val mins = d.tasks.filter { it.priority == "required" }.sumOf { it.durationMinutes } +
                    r.routines.filter { d.day in Occurrences.daysFor(it, n) && it.priority == "required" }.sumOf { it.durationMinutes }
                if (mins > budget * 1.25) w("W330", "/days", "Day ${d.day} plans $mins required minutes, more than 25% over the daily $budget.")
            }
        }

        // questions (E340–E343)
        r.questions.forEach { q -> checkQuestion(q, tracks, dayOf.keys + routineIds, ::e) }
        return out
    }

    /** All rules for one question; [e] receives (code, path, message). Repair uses it to drop questions practice can't grade. */
    fun checkQuestion(q: Question, tracks: Set<String>, taskIds: Set<String>, e: (String, String, String) -> Unit) {
            val where = "Question \"${q.id}\""
            if (q.track != null && q.track !in tracks) e("E312", "", "$where uses track \"${q.track}\", which isn't defined.")
            q.unlock?.task?.takeIf { it !in taskIds }?.let { e("E312", "", "$where unlocks after task \"$it\", which isn't defined.") }
            if (q.reverse != null && q.type !in setOf("recall", "flashcard")) e("E211", "", "$where: only recall and flashcard questions can have \"reverse\".")
            try {
                when (q.type) {
                    "recall" -> checkFree(q.answer, where, e)
                    "flashcard" -> require(q.answer["text"] is JsonPrimitive) { "needs answer.text" }
                    "truefalse" -> require(q.answer["value"]?.jsonPrimitive?.content in setOf("true", "false")) { "needs answer.value true/false" }
                    "mcq" -> {
                        val opts = q.answer["options"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
                        q.answer["correct"]!!.jsonArray.map { it.jsonPrimitive.content }.filter { it !in opts }
                            .forEach { e("E341", "", "$where: correct option \"$it\" isn't one of the options.") }
                    }
                    "match" -> {
                        val pairs = q.answer["pairs"]!!.jsonArray.map { it.jsonObject }
                        val lefts = pairs.map { it["left"]!!.jsonPrimitive.content }; val rights = pairs.map { it["right"]!!.jsonPrimitive.content }
                        val distractors = (q.answer["distractors"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
                        if (lefts.toSet().size != lefts.size || rights.toSet().size != rights.size || distractors.any { it in rights })
                            e("E344", "", "$where: duplicate match values make grading ambiguous.")
                    }
                    "order" -> {
                        val items = q.answer["items"]!!.jsonArray.map { it.jsonPrimitive.content }
                        if (items.toSet().size != items.size) e("E344", "", "$where: duplicate items make the order ambiguous.")
                    }
                    "cloze" -> {
                        val blanks = q.answer["blanks"]!!.jsonObject
                        val placeholders = Regex("""\{\{([a-z0-9._-]+)\}\}""").findAll(q.prompt).map { it.groupValues[1] }.toSet()
                        if (placeholders != blanks.keys) e("E340", "", "$where: blanks in the prompt ${placeholders.sorted()} don't match answer.blanks ${blanks.keys.sorted()}.")
                        blanks.values.forEach { checkFree(it.jsonObject, where, e) }
                    }
                    else -> e("E207", "", "$where has unknown type \"${q.type}\".")
                }
                // Grade once, both ways: any answer shape the grader can't read fails here instead of crashing practice later.
                val probe: Response? = when (q.type) {
                    "recall" -> Response.Text("0")
                    "cloze" -> Response.Blanks((q.answer["blanks"] as? JsonObject)?.keys?.associateWith { "0" }.orEmpty())
                    "mcq" -> Response.Choices(emptySet())
                    "truefalse" -> Response.Bool(true)
                    "match" -> Response.Pairs(emptyMap())
                    "order" -> Response.Order(emptyList())
                    else -> null
                }
                probe?.let { Answers.evaluate(q, false, it, Answers.Rules(), true); if (q.reverse != null) Answers.evaluate(q, true, it, Answers.Rules(), true) }
                if (q.type == "flashcard" && q.reverse != null) require(q.reverse.answer["text"] is JsonPrimitive) { "reverse needs answer.text" }
            } catch (x: Exception) {
                e("E205", "", "$where: the answer is incomplete for type \"${q.type}\" (${x.message ?: "missing field"}).")
            }
    }

    private fun checkFree(a: JsonObject, where: String, e: (String, String, String) -> Unit) {
        val accepted = a["accepted"]!!.jsonArray.map { it.jsonPrimitive.content }
        if ((a["match"] as? JsonPrimitive)?.content == "numeric")
            accepted.filter { Answers.parseNumber(it, decimalComma = true) == null }.forEach { e("E342", "", "$where: \"$it\" isn't a number but the answer is numeric.") }
        else accepted.filter { Answers.normalize(it, Answers.Rules()).isEmpty() }.forEach { e("E343", "", "$where: accepted answer \"$it\" is empty after normalization.") }
    }

    /** Iterative DFS, so long chains can't overflow the stack. Returns one cycle, or null. */
    internal fun findCycle(graph: Map<String, List<String>>): List<String>? {
        val state = HashMap<String, Int>() // 1 = on stack, 2 = done
        for (start in graph.keys) {
            if (state[start] != null) continue
            val stack = ArrayDeque(listOf(start to 0)); val path = ArrayList<String>()
            state[start] = 1; path += start
            while (stack.isNotEmpty()) {
                val (node, i) = stack.removeLast()
                val next = graph[node].orEmpty()
                if (i < next.size) {
                    stack.addLast(node to i + 1)
                    val m = next[i]
                    when (state[m]) {
                        1 -> return path.subList(path.indexOf(m), path.size) + m
                        null -> if (m in graph) { state[m] = 1; path += m; stack.addLast(m to 0) }
                    }
                } else { state[node] = 2; path.removeAt(path.lastIndex) }
            }
        }
        return null
    }
}
