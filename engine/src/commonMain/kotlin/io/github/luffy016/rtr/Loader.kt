package io.github.luffy016.rtr

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class Severity { ERROR, WARNING, INFO }

data class Finding(val code: String, val severity: Severity, val file: String, val path: String, val message: String)

sealed interface LoadResult {
    data class Ok(val roadmap: RtrFile, val findings: List<Finding>) : LoadResult
    data class Failed(val findings: List<Finding>) : LoadResult
}

/** One input file (or pasted text): its display name and full text. Size is checked by the caller before reading (E101). */
data class SourceFile(val name: String, val text: String)

/**
 * Forgiving importer. Any text works: a .json file, several part files, or a whole AI chat reply pasted in, with
 * ```json fences and prose around the JSON. Every JSON block found is merged into one roadmap. Part counts and
 * fragment headers are optional, unknown fields are ignored with a warning, and Repair fixes common AI mistakes.
 * Only broken JSON, a newer major format, hostile input or a roadmap with no work at all is refused.
 */
object RtrLoader {
    const val MAX_BYTES = 20 * 1024 * 1024
    const val SUPPORTED_MINOR = 0
    private const val MAX_DEPTH = 32
    private const val MAX_STRING = 20_000
    private val ROADMAP_KEYS = setOf("rtr", "kind", "roadmap", "days", "routines", "questions", "tracks", "phases", "settings", "resources", "maintenance", "fragmentOf")

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; allowTrailingComma = true; allowComments = true; coerceInputValues = true }

    fun load(files: List<SourceFile>): LoadResult {
        val findings = mutableListOf<Finding>()
        val blocks = mutableListOf<Pair<String, RtrFile>>()
        for (f in files) {
            if (f.text.length > MAX_BYTES) { findings += err("E101", f.name, "", "The file is larger than 20 MB."); continue }
            val depth = maxDepth(f.text)
            if (depth > MAX_DEPTH) { findings += err("E104", f.name, "", "The JSON is nested $depth levels deep; the limit is $MAX_DEPTH."); continue }
            val objects = extractObjects(f.text.removePrefix("﻿"))
            val parsed = objects.mapIndexedNotNull { i, text ->
                val name = if (objects.size > 1) "${f.name} (block ${i + 1})" else f.name
                val tree = try { json.parseToJsonElement(text) } catch (e: SerializationException) {
                    if (ROADMAP_KEYS.any { "\"$it\"" in text }) findings += err("E103", name, "", "Not valid JSON: ${e.message?.lineSequence()?.firstOrNull()}. Ask your AI to resend this block.")
                    return@mapIndexedNotNull null
                }
                (tree as? JsonObject)?.takeIf { o -> o.keys.any { it in ROADMAP_KEYS } }?.let { name to it }
            }
            if (parsed.isEmpty() && findings.none { it.file.startsWith(f.name) }) findings += warn("W403", f.name, "", "No roadmap JSON found in this text; skipped it.")
            parsed.forEach { (name, o) -> parseOne(name, o, findings)?.let { blocks += name to it } }
        }
        if (findings.any { it.severity == Severity.ERROR }) return LoadResult.Failed(findings)
        if (blocks.isEmpty()) return LoadResult.Failed(listOf(err("E103", files.firstOrNull()?.name ?: "", "", "No roadmap JSON found.")))

        val (mainName, main) = blocks.firstOrNull { it.second.roadmap != null } ?: blocks.first()
        val headers = blocks.count { it.second.roadmap != null }
        if (headers > 1) findings += warn("W401", mainName, "/roadmap", "Found $headers roadmap headers; used the first and merged the days and questions from all blocks.")
        val mainId = main.roadmap?.id.orEmpty()
        blocks.filter { it.second !== main }.forEach { (name, b) ->
            val claims = b.fragmentOf?.id ?: b.roadmap?.id
            if (!claims.isNullOrBlank() && mainId.isNotBlank() && claims != mainId) findings += warn("W402", name, "/fragmentOf", "This block says it belongs to \"$claims\"; merged it into \"$mainId\" anyway.")
        }
        val others = blocks.map { it.second }.filter { it !== main }
        val merged = others.fold(main.copy(roadmap = main.roadmap ?: Meta())) { acc, b ->
            acc.copy(
                days = acc.days + b.days, routines = acc.routines + b.routines, resources = acc.resources + b.resources,
                questions = acc.questions + b.questions, tracks = acc.tracks + b.tracks, phases = acc.phases.ifEmpty { b.phases },
                settings = acc.settings ?: b.settings, maintenance = acc.maintenance ?: b.maintenance,
                projects = acc.projects + b.projects, milestones = acc.milestones + b.milestones, deadlines = acc.deadlines + b.deadlines,
                quizzes = acc.quizzes + b.quizzes, journalTemplates = acc.journalTemplates + b.journalTemplates,
                achievements = acc.achievements + b.achievements, notifications = acc.notifications + b.notifications,
            )
        }
        val (fixed, fixes) = Repair.repair(merged, mainName)
        findings += fixes
        findings += Validator.validate(fixed, mainName)
        return if (findings.any { it.severity == Severity.ERROR }) LoadResult.Failed(findings) else LoadResult.Ok(fixed, findings)
    }

    private fun parseOne(name: String, tree: JsonObject, out: MutableList<Finding>): RtrFile? {
        longStringPath(tree, "")?.let { out += err("E105", name, it, "A text value is longer than $MAX_STRING characters."); return null }
        (tree["rtr"] as? JsonPrimitive)?.content?.let { version ->
            val m = Regex("""^(\d+)(?:\.(\d+))?""").find(version)
            if (m != null && m.groupValues[1] != "1") { out += err("E202", name, "/rtr", "This file uses RTR $version. This app supports RTR 1.x; a newer app version is needed."); return null }
            if ((m?.groupValues?.get(2)?.toIntOrNull() ?: 0) > SUPPORTED_MINOR)
                out += warn("W203", name, "/rtr", "This file uses RTR $version, newer than this app (1.$SUPPORTED_MINOR). Unknown fields are ignored.")
        }
        val unknown = mutableListOf<String>().also { unknownKeys(tree, RtrFile.serializer().descriptor, "", it) }
        if (unknown.isNotEmpty()) {
            val byKey = unknown.groupBy { it.substringAfterLast('/') }
            out += warn("W204", name, unknown.first(), "Ignored unknown field(s): " + byKey.entries.take(8).joinToString("; ") { (k, paths) ->
                val hint = KNOWN_KEYS.minByOrNull { editDistance(it, k) }?.takeIf { editDistance(it, k) <= 3 }
                "\"$k\"" + (if (paths.size > 1) " ×${paths.size}" else "") + (hint?.let { " (did you mean \"$it\"?)" } ?: "")
            } + if (byKey.size > 8) "; and ${byKey.size - 8} more" else "")
        }
        return try { json.decodeFromJsonElement(RtrFile.serializer(), salvage(name, tree, out)) } catch (e: SerializationException) {
            out += err("E205", name, "", friendly(e.message ?: "Structure error")); null
        } catch (e: IllegalArgumentException) {
            out += err("E206", name, "", friendly(e.message ?: "Structure error")); null
        }
    }

    /**
     * One malformed item mustn't sink the roadmap: list items (days, tasks, routines, questions, …) and sections
     * (roadmap, settings, maintenance) that can't be read are dropped with a warning; the rest imports.
     */
    private fun salvage(name: String, tree: JsonObject, out: MutableList<Finding>): JsonObject {
        val lists = mapOf<String, kotlinx.serialization.KSerializer<*>>(
            "days" to Day.serializer(), "routines" to Task.serializer(), "questions" to Question.serializer(), "tracks" to Track.serializer(),
            "phases" to Phase.serializer(), "resources" to Resource.serializer(), "milestones" to Milestone.serializer(),
        )
        val sections = mapOf<String, kotlinx.serialization.KSerializer<*>>("roadmap" to Meta.serializer(), "settings" to Settings.serializer(), "maintenance" to Maintenance.serializer())
        fun ok(ser: kotlinx.serialization.KSerializer<*>, e: JsonElement) = runCatching { json.decodeFromJsonElement(ser, e) }.isSuccess
        fun keepTasks(day: JsonElement): JsonElement {
            val tasks = (day as? JsonObject)?.get("tasks") as? JsonArray ?: return day
            val good = tasks.filter { ok(Task.serializer(), it) }
            if (good.size < tasks.size) out += warn("W405", name, "/days", "Skipped ${tasks.size - good.size} task(s) on day ${day["day"]} that couldn't be read.")
            return JsonObject(day + ("tasks" to JsonArray(good)))
        }
        return JsonObject(tree.mapValues { (k, v) ->
            when {
                k in sections && !ok(sections.getValue(k), v) -> { out += warn("W405", name, "/$k", "Skipped the \"$k\" section: it couldn't be read."); JsonObject(emptyMap()) }
                k in lists && v !is JsonArray -> { out += warn("W405", name, "/$k", "\"$k\" should be a list; skipped it."); JsonArray(emptyList()) }
                k in lists -> {
                    val items = (v as JsonArray).map { if (k == "days") keepTasks(it) else it }
                    val good = items.filter { ok(lists.getValue(k), it) }
                    if (good.size < items.size) out += warn("W405", name, "/$k", "Skipped ${items.size - good.size} item(s) in \"$k\" that couldn't be read.")
                    JsonArray(good)
                }
                else -> v
            }
        })
    }

    /** Every top-level {…} in the text, so prose and ```json fences around the JSON don't matter. */
    internal fun extractObjects(text: String): List<String> {
        val found = mutableListOf<String>()
        var depth = 0; var start = -1; var inStr = false; var esc = false
        for ((i, c) in text.withIndex()) {
            if (inStr) { if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false; continue }
            when (c) {
                '"' -> if (depth > 0) inStr = true
                '{' -> { if (depth == 0) start = i; depth++ }
                '}' -> if (depth > 0) { depth--; if (depth == 0) found += text.substring(start, i + 1) }
            }
        }
        if (depth > 0 && start >= 0) found += text.substring(start) // unfinished block: reported as invalid JSON if it looks like a roadmap
        return found
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun unknownKeys(e: JsonElement, d: SerialDescriptor, path: String, out: MutableList<String>) {
        when (d.kind) {
            StructureKind.CLASS -> if (e is JsonObject) {
                val known = (0 until d.elementsCount).associate { d.getElementName(it) to d.getElementDescriptor(it) }
                e.forEach { (k, v) -> known[k]?.let { unknownKeys(v, it, "$path/$k", out) } ?: run { if (!k.startsWith("x-")) out += "$path/$k" } }
            }
            StructureKind.LIST -> if (e is JsonArray) e.forEachIndexed { i, v -> unknownKeys(v, d.getElementDescriptor(0), "$path/$i", out) }
            else -> Unit // maps, raw JSON fields and primitives accept anything
        }
    }

    private fun friendly(msg: String) = msg.lineSequence().first().trim()

    private val KNOWN_KEYS = listOf(
        "durationMinutes", "dependsOn", "instructions", "completion", "resources", "priority", "track", "title", "type",
        "schedule", "fromDay", "toDay", "every", "daysOfWeek", "exceptDays", "continueInMaintenance", "minMinutes",
        "checklist", "journalTemplate", "minScorePercent", "renamedFrom", "durationDays", "createdAt", "authors",
        "language", "subject", "version", "accepted", "explanation", "unlock", "reverse", "prompt", "answer", "tags",
        "difficulty", "maxCarriedTasks", "maxCarriedMinutes", "carryForward", "carryExpiresAfterDays", "dayStartsAt",
        "dailyMinutes", "questionsPerDay", "maxNewPerDay", "missedGate", "repeatDays", "maxRepeats", "fragmentOf", "description", "notes", "tasks", "day",
        "criteria", "count", "routines", "questions", "phases", "tracks", "days", "settings", "roadmap",
    )

    private fun longStringPath(e: JsonElement, path: String): String? = when (e) {
        is JsonObject -> e.entries.firstNotNullOfOrNull { (k, v) -> longStringPath(v, "$path/$k") }
        is JsonArray -> e.withIndex().firstNotNullOfOrNull { (i, v) -> longStringPath(v, "$path/$i") }
        is JsonPrimitive -> if (e.isString && e.content.length > MAX_STRING) path else null
    }

    /** Bracket depth outside strings, scanned before parsing so hostile nesting can't overflow the parser. */
    internal fun maxDepth(text: String): Int {
        var depth = 0; var max = 0; var inStr = false; var esc = false
        for (c in text) {
            if (inStr) { if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false; continue }
            when (c) { '"' -> inStr = true; '{', '[' -> { depth++; if (depth > max) max = depth }; '}', ']' -> depth-- }
        }
        return max
    }

    internal fun err(code: String, file: String, path: String, msg: String) = Finding(code, Severity.ERROR, file, path, msg)
    private fun warn(code: String, file: String, path: String, msg: String) = Finding(code, Severity.WARNING, file, path, msg)
}

internal fun editDistance(a: String, b: String): Int {
    val d = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var prev = d[0]; d[0] = i
        for (j in 1..b.length) {
            val tmp = d[j]
            d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = tmp
        }
    }
    return d[b.length]
}
