package io.github.luffy016.apply

import kotlinx.datetime.LocalDate

/** The tracker back to a workbook in the same format it was imported from (formula columns written as values). */
object TrackerExport {
    fun xlsx(t: Tracker, today: LocalDate): ByteArray {
        val p = t.profile
        val profile = listOf(listOf("config_key", "config_value", "data_type", "app_usage_notes")) + listOf(
            row("schema_version", t.schemaVersion, "string"), row("student_name", p.studentName, "string"), row("target_country", p.targetCountry, "string"),
            row("target_intake", p.targetIntake, "string"), row("semester_start_date", p.semesterStart, "date"), row("bachelors_cgpa", p.bachelorsCgpa, "float"),
            row("german_grade_bavarian", p.germanGrade, "float"), row("ielts_status", p.ieltsStatus, "enum"), row("ielts_exam_or_score", p.ieltsExamOrScore, "string"),
            row("gre_status", p.greStatus, "enum"), row("aps_status", p.apsStatus, "enum"), row("vfs_jurisdiction", p.vfsJurisdiction, "string"),
            row("remind_before_open_days", p.remindBeforeOpenDays, "int"), row("remind_before_vpd_days", p.remindBeforeVpdDays, "int"),
            row("nag_cadence_days", p.nagCadenceDays.joinToString(","), "csv_int"), row("reminder_channel", p.reminderChannel, "enum"),
        )
        val docs = listOf(listOf("doc_id", "doc_name", "category", "required_for", "status", "expiry_date", "file_name_or_url", "notes")) +
            t.docs.map { listOf(it.id, it.name, it.category, it.requiredFor, it.status, it.expiry, it.fileOrUrl, it.notes) }
        val unis = listOf(listOf("uni_id", "university_name", "program_name", "priority_tier", "admission_mode", "channel", "fee_eur", "min_ielts",
            "moi_accepted", "vpd_required", "vpd_order_by_date", "portal_open_date", "target_apply_date", "hard_deadline", "expected_decision_date",
            "app_status", "submitted_date", "docs_ready", "docs_total", "doc_readiness_pct", "portal_url", "key_gate_notes", "action_due_date")) +
            t.unis.map { u ->
                val (ready, total) = t.readiness(u.id)
                listOf(u.id, u.university, u.program, u.tier, u.admissionMode, u.channel, u.feeEur, u.minIelts, yes(u.moiAccepted), yes(u.vpdRequired),
                    u.vpdOrderBy, u.portalOpen, u.targetApply, u.hardDeadline, u.expectedDecision, u.status, u.submitted,
                    ready, total, if (total == 0) 0 else ready * 100 / total, u.portalUrl, u.notes, u.actionDue)
            }
        val checks = listOf(listOf("checklist_id", "uni_id", "university_name", "doc_id", "requirement_name", "source_type", "mandatory",
            "effective_status", "custom_status", "due_by_date", "spec_or_notes")) +
            t.checklist.map { c ->
                val u = t.uni(c.uniId)
                listOf(c.id, c.uniId, u?.university, c.docId, c.requirement, c.source, c.mandatory, t.status(c), c.customStatus,
                    u?.let { it.targetApply ?: it.hardDeadline }, c.notes)
            }
        val events = t.events(today)
        val calendar = listOf(listOf("event_id", "uni_id", "university_name", "event_type", "event_date", "reminder_start_date", "current_app_status",
            "reminder_state", "calendar_label")) +
            events.mapIndexed { i, e -> listOf("EVT_" + (i + 1).toString().padStart(3, '0'), e.uni?.id, e.uni?.university, e.type.name, e.date, e.start,
                e.uni?.status, e.state.name, "${e.title} (${e.date})") }
        val custom = listOf(listOf("event_id", "title", "event_date", "uni_id", "remind_days_before", "color", "notes", "done")) +
            t.custom.map { listOf(it.id, it.title, it.date, it.uniId, it.remindDaysBefore.joinToString(","), it.color, it.notes, yes(it.done)) }
        val lists = listOf(listOf("list_id", "list_title", "color", "item_id", "item_text", "done")) +
            t.lists.flatMap { l -> if (l.items.isEmpty()) listOf(listOf(l.id, l.title, l.color, null, null, null))
                else l.items.map { listOf(l.id, l.title, l.color, it.id, it.text, yes(it.done)) } }
        val submitted = t.unis.count { it.status in setOf("SUBMITTED", "INTERVIEW_TEST", "ADMITTED") }
        val dashboard = listOf(
            listOf("GERMANY MASTER'S TRACKER: exported by ROOT//TO//REAL on $today"),
            listOf("Shortlisted", "Submitted", "Global docs ready", "Total fees (EUR)", "Active reminders"),
            listOf(t.unis.size, submitted, "${t.docs.count { it.status in Codes.COMPLETE }} / ${t.docs.size}", t.unis.sumOf { it.feeEur ?: 0.0 },
                events.count { it.state == EventState.ACTIVE_NAG }),
            emptyList(), listOf("Sheets 1 to 4 are the data; sheet 5 and the formula-style columns are recomputed by the app on import."),
        )
        return Workbook.write(listOf("0_Dashboard_&_Schema" to dashboard, "1_Student_Profile" to profile, "2_Global_Docs_Bucket" to docs,
            "3_Uni_Shortlist" to unis, "4_Uni_Doc_Checklist" to checks, "5_Calendar_Triggers" to calendar, "6_Custom_Events" to custom, "7_My_Checklists" to lists))
    }

    private fun row(key: String, value: Any?, type: String) = listOf(key, value, type, null)
    private fun yes(b: Boolean) = if (b) "YES" else "NO"

    /** All events as an iCalendar file, with alarms on the nag days, for Google, Apple or Outlook calendars. */
    fun ics(t: Tracker, today: LocalDate): String {
        fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")
        fun d(x: LocalDate) = x.toString().replace("-", "")
        val lines = mutableListOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//ROOT2REAL//Admissions Tracker//EN", "CALSCALE:GREGORIAN")
        t.events(today).filter { it.state != EventState.DONE }.forEach { e ->
            val u = e.uni
            val about = listOfNotNull(e.custom?.notes, u?.program, u?.channel, u?.portalUrl).filter { it.isNotBlank() }
            lines += listOf("BEGIN:VEVENT", "UID:${e.key}@root2real", "DTSTAMP:${d(today)}T000000Z",
                "DTSTART;VALUE=DATE:${d(e.date)}", "DTEND;VALUE=DATE:${d(e.date.plusDays(1))}",
                "SUMMARY:${esc(e.title)}", "DESCRIPTION:${esc(about.joinToString(" · "))}")
            val leads = when (e.type) {
                EventType.HARD_DEADLINE, EventType.ACTION_DUE -> t.profile.nagCadenceDays
                EventType.CUSTOM -> e.custom!!.remindDaysBefore
                else -> listOf(daysBetween(e.start, e.date))
            }
            (leads.filter { it > 0 } + 0).distinct().forEach { n ->
                lines += listOf("BEGIN:VALARM", "ACTION:DISPLAY", "DESCRIPTION:${esc(e.title)}", if (n == 0) "TRIGGER:PT0S" else "TRIGGER:-P${n}D", "END:VALARM")
            }
            lines += "END:VEVENT"
        }
        lines += "END:VCALENDAR"
        return lines.joinToString("\r\n") + "\r\n"
    }
}
