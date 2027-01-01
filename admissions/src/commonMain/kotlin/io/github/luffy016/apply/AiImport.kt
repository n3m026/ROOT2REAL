package io.github.luffy016.apply

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Any spreadsheet, through the student's own AI: they give it [PROMPT] with their sheet, and paste its JSON reply here.
 * The JSON keys are the workbook's headers (TRACKER-SPEC.md), so the reply becomes a [Workbook] and goes through
 * [TrackerImport.parse]: the same checks, defaults and warnings as an .xlsx file.
 */
object TrackerAi {
    const val PROMPT = """Convert my university-application spreadsheet into JSON for the ROOT//TO//REAL app.

My spreadsheet is attached or pasted below. It can have any layout: read every sheet and find my universities, documents and dates, whatever the columns are called.

Reply with ONE ```json code block and nothing else, in exactly this shape:

{
  "rtr_tracker": 1,
  "profile": { },
  "universities": [ ],
  "documents": [ ],
  "checklist": [ ],
  "events": [ ],
  "skipped": [ ],
  "notes": [ ]
}

Rules:
1. Copy only what my sheet says. Never invent or look up deadlines, dates, fees, scores or requirements. If something isn't in my sheet, leave that key out.
2. Dates are YYYY-MM-DD only. If a date is unclear (no year, or the day and month could be swapped), leave it out and explain it in "notes".
3. Every university needs "uni_id", "university_name" and "hard_deadline" (the last day to apply). A university without a clear deadline goes in "skipped" as {"university_name": "...", "reason": "..."}, not in "universities".
4. IDs are short and unique, with no spaces: U01, U02... for universities; DOC_ plus a name for documents (DOC_PASSPORT, DOC_IELTS, DOC_CV, DOC_SOP...). The same document keeps the same doc_id for every university.
5. Status words: use only the values listed below. Pick the closest; if none fits, leave it out.
6. YES/NO fields take "YES" or "NO". Numbers are plain numbers, without currency signs.
7. "notes" is a list of short sentences about anything you couldn't convert.

Keys you may use:

profile (one object): student_name, target_country, target_intake, semester_start_date, bachelors_cgpa, german_grade_bavarian, ielts_exam_or_score, ielts_status (NOT_BOOKED, SCHEDULED, COMPLETED), gre_status (NOT_TAKING, SCHEDULED, COMPLETED), aps_status (NOT_STARTED, APPLIED, VERIFIED)

universities (one object per university): uni_id, university_name, hard_deadline, program_name, priority_tier (Dream, Core, Safety, Stretch, Optional), admission_mode, channel (uni-assist, VPD_then_Direct, Direct_Portal), fee_eur, min_ielts, moi_accepted (YES/NO), vpd_required (YES/NO), vpd_order_by_date, portal_open_date, target_apply_date, expected_decision_date, app_status (SHORTLISTED, DOCS_PENDING, VPD_ORDERED, VPD_RECEIVED, READY_TO_SUBMIT, SUBMITTED, ACTION_NEEDED, INTERVIEW_TEST, ADMITTED, REJECTED, SKIPPED), submitted_date, action_due_date, portal_url, key_gate_notes

documents (one object per document, shared by all universities): doc_id, doc_name, category, required_for, status (NOT_STARTED, IN_PROGRESS, READY, VERIFIED, NOT_APPLICABLE), expiry_date, file_name_or_url, notes

checklist (only if my sheet says which university needs which document; one object per pair): checklist_id, uni_id, doc_id, requirement_name, mandatory (YES, OPTIONAL, CONDITIONAL), source_type (GLOBAL_REUSE when the status comes from documents, UNI_CUSTOM when it is specific to that university), custom_status (NOT_STARTED, IN_PROGRESS, DRAFTING, READY, UPLOADED, NA), spec_or_notes

events (other dated things, like exams, interviews or appointments): event_id, title, event_date, uni_id, notes

If the reply would get very long, keep every university and drop free-text fields first."""

    private val SHEETS = listOf(
        "universities" to "3_Uni_Shortlist", "documents" to "2_Global_Docs_Bucket",
        "checklist" to "4_Uni_Doc_Checklist", "events" to "6_Custom_Events",
    )

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { isLenient = true; allowTrailingComma = true; allowComments = true }

    /** The AI's reply, as pasted: prose and code fences around the JSON are fine. */
    fun read(text: String): ImportResult {
        val root = parse(text) ?: return ImportResult(null, listOf(Issue(true, "Pasted text",
            if (PROMPT.lineSequence().first() in text) "That's our prompt, not the AI's reply. Send it with your spreadsheet in your AI chat, then copy only the reply and paste it here."
            else "No tracker JSON found. Copy the AI's whole reply (the part in { }), then paste again.")))
        val profile = (root["profile"] as? JsonObject).orEmpty()
        val kv = listOf(mapOf(0 to "config_key", 1 to "config_value")) +
            (if ("schema_version" in profile) emptyList() else listOf(mapOf(0 to "schema_version", 1 to "1.1"))) +
            profile.mapNotNull { (k, v) -> cell(v)?.let { mapOf(0 to k, 1 to it) } }
        val sheets = listOf(Sheet("1_Student_Profile", kv)) +
            SHEETS.mapNotNull { (key, name) -> sheet(name, (root[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()) }
        val r = TrackerImport.parse(Workbook(sheets, date1904 = false))
        // What the AI said it couldn't convert comes first, so a missing university isn't a surprise.
        val told = (root["skipped"] as? JsonArray).orEmpty().mapNotNull { s ->
            val o = s as? JsonObject
            val name = o?.get("university_name")?.let(::cell) ?: cell(s) ?: return@mapNotNull null
            Issue(false, "Not imported", name + (o?.get("reason")?.let(::cell)?.let { ": $it" } ?: ""))
        } + (root["notes"] as? JsonArray).orEmpty().mapNotNull { n -> cell(n)?.let { Issue(false, "AI note", it) } }
        return ImportResult(r.tracker, told + r.issues.map(::relabel))
    }

    /** The reply's last ```json block if there is one (a whole copied chat has the prompt above it), else the whole text. */
    private fun parse(text: String): JsonObject? {
        val fenced = text.lastIndexOf("```json").takeIf { it >= 0 }?.let { text.substring(it + 7).substringBefore("```") }
        return listOfNotNull(fenced, text).firstNotNullOfOrNull(::outermost)
    }

    /** The outermost { ... } in the text; curly quotes from a chat app are straightened if that's what breaks it. */
    private fun outermost(text: String): JsonObject? {
        val start = text.indexOf('{'); val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val body = text.substring(start, end + 1)
        fun obj(s: String) = runCatching { json.parseToJsonElement(s) as? JsonObject }.getOrNull()
        return (obj(body) ?: obj(body.replace('\u201C', '"').replace('\u201D', '"')))
            ?.takeIf { "universities" in it || "rtr_tracker" in it }
    }

    private fun sheet(name: String, rows: List<JsonObject>): Sheet? {
        if (rows.isEmpty()) return null
        val headers = rows.flatMap { it.keys }.distinct()
        return Sheet(name, listOf(headers.withIndex().associate { (i, h) -> i to h }) +
            rows.map { o -> headers.withIndex().mapNotNull { (i, h) -> cell(o[h])?.let { i to it } }.toMap() })
    }

    private fun cell(e: JsonElement?): String? = when (e) {
        null, JsonNull -> null
        is JsonPrimitive -> e.content.trim().ifEmpty { null }
        is JsonArray -> e.mapNotNull(::cell).joinToString(",").ifEmpty { null }
        is JsonObject -> null
    }

    /** "3_Uni_Shortlist row 4" reads as "universities #3": the names the reply used. */
    private fun relabel(i: Issue): Issue {
        var w = i.where.replace("1_Student_Profile", "profile")
        SHEETS.forEach { (key, name) -> w = w.replace(name, key) }
        w = Regex("""row (\d+)""").replace(w) { "#${it.groupValues[1].toInt() - 1}" }
        return Issue(i.error, w, i.message)
    }
}
