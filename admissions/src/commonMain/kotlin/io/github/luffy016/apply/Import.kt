package io.github.luffy016.apply

import kotlinx.datetime.LocalDate

class Issue(val error: Boolean, val where: String, val message: String) {
    override fun toString() = (if (error) "Error" else "Warning") + " · $where: $message"
}

class ImportResult(val tracker: Tracker?, val issues: List<Issue>) {
    val errors get() = issues.filter { it.error }
    val warnings get() = issues.filter { !it.error }
}

/**
 * Reads the tracker workbook (TRACKER-SPEC.md): sheets 1–4 by their Row-1 snake_case headers. Sheet 0 and the
 * calendar sheet 5 are ignored (the app recomputes them), as are formula columns. Forgiving where it's safe:
 * optional columns default, unknown statuses fall back with a warning, a bad checklist row is skipped.
 */
object TrackerImport {
    fun read(bytes: ByteArray): ImportResult = try {
        parse(Workbook.read(bytes))
    } catch (e: Exception) {
        ImportResult(null, listOf(Issue(true, "File", e.message ?: "This file couldn't be read as an Excel workbook.")))
    }

    fun parse(wb: Workbook): ImportResult {
        val issues = mutableListOf<Issue>()
        fun err(w: String, m: String) { issues += Issue(true, w, m) }
        fun warn(w: String, m: String) { issues += Issue(false, w, m) }

        // ---- 1_Student_Profile (key-value) ----
        val kv = table(wb.sheet("1_Student_Profile"), "1_Student_Profile", listOf("config_key", "config_value"), issues)
            ?.associate { it.get("config_key").orEmpty().trim() to it.get("config_value") }.orEmpty()
        // A number cell holding 1.0 is stored as "1"; treat it as "1.0".
        val version = kv["schema_version"]?.trim()?.let { v -> if ('.' !in v && v.toIntOrNull() != null) "$v.0" else v }
        if (version == null) warn("1_Student_Profile", "No schema_version; read as 1.0.")
        else if (!version.startsWith("1.")) err("1_Student_Profile", "schema_version $version isn't supported (this app reads 1.x).")
        fun date(raw: String?, where: String): LocalDate? = parseDate(raw, wb)?.getOrElse { warn(where, "\"$raw\" isn't a date (use YYYY-MM-DD)."); null }
        val p = Profile(
            studentName = kv["student_name"].orEmpty(),
            targetCountry = kv["target_country"]?.takeIf { it.isNotBlank() } ?: "Germany",
            targetIntake = kv["target_intake"].orEmpty(),
            semesterStart = date(kv["semester_start_date"], "semester_start_date"),
            bachelorsCgpa = kv["bachelors_cgpa"]?.toDoubleOrNull(),
            germanGrade = kv["german_grade_bavarian"]?.toDoubleOrNull(),
            ieltsStatus = enum(kv["ielts_status"], listOf("NOT_BOOKED", "SCHEDULED", "COMPLETED"), "NOT_BOOKED", "ielts_status", issues),
            ieltsExamOrScore = kv["ielts_exam_or_score"].orEmpty(),
            greStatus = enum(kv["gre_status"], listOf("NOT_TAKING", "SCHEDULED", "COMPLETED"), "NOT_TAKING", "gre_status", issues),
            apsStatus = enum(kv["aps_status"], listOf("NOT_STARTED", "APPLIED", "VERIFIED"), "NOT_STARTED", "aps_status", issues),
            vfsJurisdiction = kv["vfs_jurisdiction"].orEmpty(),
            remindBeforeOpenDays = int(kv["remind_before_open_days"]) ?: 7,
            remindBeforeVpdDays = int(kv["remind_before_vpd_days"]) ?: 14,
            nagCadenceDays = kv["nag_cadence_days"]?.split(',', ';', ' ')?.mapNotNull { int(it) }?.filter { it > 0 }?.distinct()?.sortedDescending()
                ?.ifEmpty { null } ?: listOf(14, 7, 3, 1),
            reminderChannel = enum(kv["reminder_channel"], listOf("APP_PUSH", "EMAIL", "WHATSAPP", "APP_PUSH+EMAIL"), "APP_PUSH", "reminder_channel", issues),
        )

        // ---- 2_Global_Docs_Bucket ----
        val docs = table(wb.sheet("2_Global_Docs_Bucket"), "2_Global_Docs_Bucket", listOf("doc_id", "doc_name"), issues).orEmpty().mapNotNull { r ->
            val id = r.get("doc_id")?.trim()
            if (id.isNullOrEmpty()) { warn(r.where, "Row without doc_id skipped."); return@mapNotNull null }
            Doc(id, r.get("doc_name") ?: id, r.get("category").orEmpty(), r.get("required_for").orEmpty(),
                enum(r.get("status"), Codes.DOC, "NOT_STARTED", "${r.where} status", issues), date(r.get("expiry_date"), "${r.where} expiry_date"),
                r.get("file_name_or_url").orEmpty(), r.get("notes").orEmpty())
        }.let { dedupe(it, { it.id }, "2_Global_Docs_Bucket", "doc_id", issues) }

        // ---- 3_Uni_Shortlist (required) ----
        val uniRows = table(wb.sheet("3_Uni_Shortlist"), "3_Uni_Shortlist", listOf("uni_id", "university_name", "hard_deadline"), issues)
        if (uniRows == null) return ImportResult(null, issues)
        val unis = uniRows.mapNotNull { r ->
            val id = r.get("uni_id")?.trim()
            val name = r.get("university_name")
            if (id.isNullOrEmpty() || name.isNullOrEmpty()) { if (r.values.isNotEmpty()) err(r.where, "uni_id and university_name are required."); return@mapNotNull null }
            val deadline = date(r.get("hard_deadline"), "${r.where} hard_deadline")
            if (deadline == null) { err(r.where, "$name has no valid hard_deadline."); return@mapNotNull null }
            val vpd = bool(r.get("vpd_required"))
            var vpdBy = date(r.get("vpd_order_by_date"), "${r.where} vpd_order_by_date")
            val estimated = vpd && vpdBy == null
            if (estimated) { vpdBy = deadline.plusDays(-56); warn(r.where, "$name needs a VPD but has no vpd_order_by_date; estimated $vpdBy (8 weeks before the deadline).") }
            val u = Uni(id, name, r.get("program_name").orEmpty(),
                tier = enum(r.get("priority_tier"), Codes.TIERS, "Core", "${r.where} priority_tier", issues),
                admissionMode = r.get("admission_mode").orEmpty(),
                channel = enum(r.get("channel"), Codes.CHANNELS, r.get("channel").orEmpty(), "${r.where} channel", issues),
                feeEur = r.get("fee_eur")?.toDoubleOrNull(), minIelts = r.get("min_ielts")?.toDoubleOrNull(),
                moiAccepted = bool(r.get("moi_accepted")), vpdRequired = vpd, vpdOrderBy = vpdBy, vpdOrderByEstimated = estimated,
                portalOpen = date(r.get("portal_open_date"), "${r.where} portal_open_date"),
                targetApply = date(r.get("target_apply_date"), "${r.where} target_apply_date"), hardDeadline = deadline,
                expectedDecision = date(r.get("expected_decision_date"), "${r.where} expected_decision_date"),
                status = enum(r.get("app_status"), Codes.APP, "SHORTLISTED", "${r.where} app_status", issues),
                submitted = date(r.get("submitted_date"), "${r.where} submitted_date"),
                portalUrl = r.get("portal_url").orEmpty(), notes = r.get("key_gate_notes").orEmpty(),
                actionDue = date(r.get("action_due_date"), "${r.where} action_due_date"),
            )
            // Order sanity: warnings only (rolling admissions and early decisions are real).
            fun before(a: LocalDate?, b: LocalDate?, what: String) { if (a != null && b != null && a > b) warn(r.where, "$name: $what") }
            before(u.portalOpen, u.hardDeadline, "the portal opens after the hard deadline.")
            before(u.targetApply, u.hardDeadline, "the target date is after the hard deadline.")
            before(u.vpdOrderBy, u.hardDeadline, "the VPD order date is after the hard deadline.")
            if (u.expectedDecision != null && u.expectedDecision < u.hardDeadline) warn(r.where, "$name: the expected decision date is before the hard deadline.")
            if (u.status == "ACTION_NEEDED" && u.actionDue == null) warn(r.where, "$name is ACTION_NEEDED but has no action_due_date, so there's nothing to remind about.")
            u
        }.let { dedupe(it, { it.id }, "3_Uni_Shortlist", "uni_id", issues) }
        if (unis.isEmpty()) err("3_Uni_Shortlist", "No universities found.")

        // ---- 4_Uni_Doc_Checklist (optional: hydrated from the baseline when absent) ----
        val uniIds = unis.map { it.id }.toSet(); val docIds = docs.map { it.id }.toSet()
        val checkRows = table(wb.sheet("4_Uni_Doc_Checklist"), "4_Uni_Doc_Checklist", listOf("checklist_id", "uni_id", "doc_id"), issues, optional = true).orEmpty()
        var checklist = checkRows.mapNotNull { r ->
            val id = r.get("checklist_id")?.trim(); val uni = r.get("uni_id")?.trim(); val doc = r.get("doc_id")?.trim()
            if (id.isNullOrEmpty() || uni.isNullOrEmpty() || doc.isNullOrEmpty()) { if (r.values.isNotEmpty()) warn(r.where, "Row needs checklist_id, uni_id and doc_id; skipped."); return@mapNotNull null }
            if (uni !in uniIds) { warn(r.where, "$id points to $uni, which isn't in 3_Uni_Shortlist; skipped."); return@mapNotNull null }
            var source = enum(r.get("source_type"), Codes.SOURCE, if (doc in docIds) "GLOBAL_REUSE" else "UNI_CUSTOM", "${r.where} source_type", issues)
            if (source == "GLOBAL_REUSE" && doc !in docIds) { warn(r.where, "$id reuses $doc, which isn't in 2_Global_Docs_Bucket; tracked as a university-specific item."); source = "UNI_CUSTOM" }
            Check(id, uni, doc, r.get("requirement_name") ?: docs.firstOrNull { it.id == doc }?.name ?: doc, source,
                enum(r.get("mandatory"), Codes.MANDATORY, "YES", "${r.where} mandatory", issues),
                enum(r.get("custom_status"), Codes.CUSTOM, "NOT_STARTED", "${r.where} custom_status", issues).takeIf { source == "UNI_CUSTOM" } ?: "NA",
                r.get("spec_or_notes").orEmpty())
        }.let { dedupe(it, { it.id }, "4_Uni_Doc_Checklist", "checklist_id", issues) }
        if (checklist.isEmpty()) {
            checklist = hydrate(unis, docIds)
            if (unis.isNotEmpty()) warn("4_Uni_Doc_Checklist", "No checklist found; created the 7 baseline documents for every university (plus a VPD item where needed).")
        }

        // ---- 6_Custom_Events (optional: the user's own calendar entries, written by the app's export) ----
        val custom = table(wb.sheet("6_Custom_Events"), "6_Custom_Events", listOf("event_id", "title", "event_date"), issues, optional = true).orEmpty().mapNotNull { r ->
            val id = r.get("event_id"); val title = r.get("title"); val day = date(r.get("event_date"), "${r.where} event_date")
            if (id == null || title == null || day == null) { warn(r.where, "Row needs event_id, title and a valid event_date; skipped."); return@mapNotNull null }
            val uni = r.get("uni_id")?.takeIf { it in uniIds }
            if (r.get("uni_id") != null && uni == null) warn(r.where, "$title points to ${r.get("uni_id")}, which isn't in 3_Uni_Shortlist; kept it without a university.")
            CustomEvent(id, title, day, uni, r.get("color")?.lowercase()?.takeIf { it in CustomEvent.COLORS } ?: "blue",
                r.get("remind_days_before")?.split(',')?.mapNotNull { int(it) }?.filter { it >= 0 }?.distinct() ?: listOf(1, 0),
                r.get("notes").orEmpty(), bool(r.get("done")))
        }.let { dedupe(it, { it.id }, "6_Custom_Events", "event_id", issues) }

        // ---- 7_My_Checklists (optional: the user's own checklists, one row per item) ----
        val lists = table(wb.sheet("7_My_Checklists"), "7_My_Checklists", listOf("list_id", "list_title"), issues, optional = true).orEmpty()
            .filter { it.get("list_id") != null }.groupBy { it.get("list_id")!! }.map { (id, rows) ->
                val first = rows.first()
                MyList(id, first.get("list_title") ?: id, first.get("color")?.lowercase()?.takeIf { it in CustomEvent.COLORS } ?: "blue",
                    rows.mapNotNull { r -> r.get("item_id")?.let { ListItem(it, r.get("item_text").orEmpty(), bool(r.get("done"))) } })
            }

        val tracker = Tracker((version ?: "1.0"), p, docs, unis, checklist, custom = custom, lists = lists)
        return ImportResult(tracker.takeIf { issues.none { it.error } }, issues)
    }

    /** The baseline checklist when the workbook has none. */
    fun hydrate(unis: List<Uni>, docIds: Set<String>): List<Check> {
        var n = 0
        fun id() = "CHK_" + (++n).toString().padStart(3, '0')
        return unis.flatMap { u ->
            Codes.BASELINE.map { d -> Check(id(), u.id, d, d.removePrefix("DOC_").replace('_', ' '), if (d in docIds) "GLOBAL_REUSE" else "UNI_CUSTOM") } +
                listOfNotNull(Check(id(), u.id, "CUSTOM_${u.id}_VPD", "uni-assist VPD for ${u.university}", "UNI_CUSTOM").takeIf { u.vpdRequired })
        }
    }

    // ---- helpers ----

    /** A sheet's data rows keyed by header; null (with an error) when the sheet or a required header is missing. */
    private fun table(sheet: Sheet?, name: String, required: List<String>, issues: MutableList<Issue>, optional: Boolean = false): List<Row>? {
        if (sheet == null) { if (!optional) issues += Issue(true, name, "Sheet not found."); return null }
        val header = sheet.rows.firstOrNull().orEmpty().mapValues { it.value.trim().lowercase() }
        val missing = required.filter { it !in header.values }
        if (missing.isNotEmpty()) {
            if (!optional || sheet.rows.size > 1) issues += Issue(!optional, name, "Missing column(s) in row 1: ${missing.joinToString()}.")
            return null
        }
        val cols = header.entries.associate { it.value to it.key }
        return sheet.rows.drop(1).mapIndexed { i, cells -> Row("$name row ${i + 2}", cells, cols) }.filter { it.values.isNotEmpty() }
    }

    private class Row(val where: String, private val cells: Map<Int, String>, private val cols: Map<String, Int>) {
        val values get() = cells.values.filter { it.isNotBlank() }
        fun get(col: String): String? = cols[col]?.let { cells[it] }?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun <T> dedupe(items: List<T>, key: (T) -> String, sheet: String, col: String, issues: MutableList<Issue>): List<T> {
        val seen = HashSet<String>()
        return items.filter { val k = key(it); if (!seen.add(k)) { issues += Issue(true, sheet, "$col \"$k\" is used more than once."); false } else true }
    }

    private fun enum(raw: String?, allowed: List<String>, default: String, where: String, issues: MutableList<Issue>): String {
        if (raw.isNullOrBlank()) return default
        val v = raw.trim()
        return allowed.firstOrNull { it.equals(v, ignoreCase = true) || it.equals(v.replace(' ', '_'), ignoreCase = true) }
            ?: default.also { issues += Issue(false, where, "\"$v\" isn't one of ${allowed.joinToString(" | ")}; using ${default.ifEmpty { "blank" }}.") }
    }

    private fun bool(raw: String?) = raw?.trim()?.uppercase() in setOf("YES", "Y", "TRUE", "1")
    private fun int(raw: String?) = raw?.trim()?.toDoubleOrNull()?.toInt()

    /** Excel date number, or ISO YYYY-MM-DD (optionally with a time). null when blank; failure when unreadable. */
    internal fun parseDate(raw: String?, wb: Workbook): Result<LocalDate>? {
        val t = raw?.trim().orEmpty(); if (t.isEmpty()) return null
        t.toDoubleOrNull()?.let { return Result.success(wb.serialDate(it)) }
        return runCatching { LocalDate.parse(t.take(10)) }
    }
}
