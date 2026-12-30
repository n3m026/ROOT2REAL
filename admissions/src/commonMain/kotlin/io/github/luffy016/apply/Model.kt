package io.github.luffy016.apply

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable

// The admissions tracker (spec/admissions/TRACKER-SPEC.md). Statuses are kept as the workbook's own words.

fun LocalDate.plusDays(n: Int): LocalDate = plus(n, DateTimeUnit.DAY)
fun daysBetween(from: LocalDate, to: LocalDate): Int = from.daysUntil(to)

object Codes {
    val DOC = listOf("NOT_STARTED", "IN_PROGRESS", "READY", "VERIFIED", "NOT_APPLICABLE")
    val CUSTOM = listOf("NOT_STARTED", "IN_PROGRESS", "DRAFTING", "READY", "UPLOADED", "NA")
    /** A requirement counts as done in one of these states. */
    val COMPLETE = setOf("READY", "VERIFIED", "UPLOADED")
    /** Doesn't count toward readiness at all. */
    val NOT_NEEDED = setOf("NOT_APPLICABLE", "NA")
    val APP = listOf("SHORTLISTED", "DOCS_PENDING", "VPD_ORDERED", "VPD_RECEIVED", "READY_TO_SUBMIT", "SUBMITTED",
        "ACTION_NEEDED", "INTERVIEW_TEST", "ADMITTED", "REJECTED", "SKIPPED")
    /** Applying is over (or in someone else's hands): reminders to prepare and submit stop. */
    val APPLIED = setOf("SUBMITTED", "ACTION_NEEDED", "INTERVIEW_TEST", "ADMITTED", "REJECTED", "SKIPPED")
    val VPD_DONE = APPLIED + setOf("VPD_ORDERED", "VPD_RECEIVED")
    val TIERS = listOf("Dream", "Core", "Safety", "Stretch", "Optional")
    val CHANNELS = listOf("uni-assist", "VPD_then_Direct", "Direct_Portal")
    val MANDATORY = listOf("YES", "OPTIONAL", "CONDITIONAL")
    val SOURCE = listOf("GLOBAL_REUSE", "UNI_CUSTOM")
    /** The 7 baseline documents used when a workbook has no per-university checklist. */
    val BASELINE = listOf("DOC_APS", "DOC_PASSPORT", "DOC_PROVISIONAL_OD", "DOC_TRANSCRIPTS", "DOC_GRADING_SCALE", "DOC_IELTS", "DOC_CV")
}

@Serializable
data class Profile(
    val studentName: String = "",
    val targetCountry: String = "Germany",
    val targetIntake: String = "",
    val semesterStart: LocalDate? = null,
    val bachelorsCgpa: Double? = null,
    val germanGrade: Double? = null,
    val ieltsStatus: String = "NOT_BOOKED",
    val ieltsExamOrScore: String = "",
    val greStatus: String = "NOT_TAKING",
    val apsStatus: String = "NOT_STARTED",
    val vfsJurisdiction: String = "",
    val remindBeforeOpenDays: Int = 7,
    val remindBeforeVpdDays: Int = 14,
    val nagCadenceDays: List<Int> = listOf(14, 7, 3, 1),
    val reminderChannel: String = "APP_PUSH",
)

@Serializable
data class Doc(
    val id: String, val name: String, val category: String = "", val requiredFor: String = "",
    val status: String = "NOT_STARTED", val expiry: LocalDate? = null, val fileOrUrl: String = "", val notes: String = "",
)

@Serializable
data class Uni(
    val id: String, val university: String, val program: String,
    val tier: String = "Core", val admissionMode: String = "", val channel: String = "",
    val feeEur: Double? = null, val minIelts: Double? = null, val moiAccepted: Boolean = false,
    val vpdRequired: Boolean = false, val vpdOrderBy: LocalDate? = null, val vpdOrderByEstimated: Boolean = false,
    val portalOpen: LocalDate? = null, val targetApply: LocalDate? = null, val hardDeadline: LocalDate,
    val expectedDecision: LocalDate? = null, val status: String = "SHORTLISTED", val submitted: LocalDate? = null,
    val portalUrl: String = "", val notes: String = "",
    /** Schema 1.1: when status is ACTION_NEEDED (a faulty document, a second portal), the fix is due by this date. */
    val actionDue: LocalDate? = null,
)

@Serializable
data class Check(
    val id: String, val uniId: String, val docId: String, val requirement: String,
    val source: String = "GLOBAL_REUSE", val mandatory: String = "YES",
    /** Only university-specific items use their own status ("NA" for reused global documents, as in the workbook). */
    val customStatus: String = if (source == "UNI_CUSTOM") "NOT_STARTED" else "NA", val notes: String = "",
)

/** The user's own calendar entry: anything worth remembering (an interview slot, an IELTS date, a call). */
@Serializable
data class CustomEvent(
    val id: String, val title: String, val date: LocalDate,
    /** Optional link to a university on the shortlist. */
    val uniId: String? = null,
    /** One of [CustomEvent.COLORS]. */
    val color: String = "blue",
    /** Remind this many days before (0 = on the day). */
    val remindDaysBefore: List<Int> = listOf(1, 0),
    val notes: String = "",
    val done: Boolean = false,
) {
    companion object { val COLORS = listOf("blue", "green", "orange", "red", "purple", "teal") }
}

@Serializable
data class Tracker(
    val schemaVersion: String = "1.0",
    val profile: Profile = Profile(),
    val docs: List<Doc> = emptyList(),
    val unis: List<Uni> = emptyList(),
    val checklist: List<Check> = emptyList(),
    /** Statuses and dates changed in the app ("uni:UNI_01", "dates:UNI_01", "doc:DOC_CV", "chk:CHK_010"); a re-import keeps these. */
    val edited: Set<String> = emptySet(),
    val custom: List<CustomEvent> = emptyList(),
) {
    fun doc(id: String) = docs.firstOrNull { it.id == id }
    fun uni(id: String) = unis.firstOrNull { it.id == id }
    fun itemsFor(uniId: String) = checklist.filter { it.uniId == uniId }

    /** Live status: a reused global document's status, or the university-specific one. */
    fun status(c: Check): String = if (c.source == "GLOBAL_REUSE") doc(c.docId)?.status ?: "MISSING" else c.customStatus

    /** (done, total) over mandatory requirements that apply. */
    fun readiness(uniId: String): Pair<Int, Int> {
        val counted = itemsFor(uniId).filter { it.mandatory == "YES" && status(it) !in Codes.NOT_NEEDED }
        return counted.count { status(it) in Codes.COMPLETE } to counted.size
    }

    /** How many universities reuse a global document. */
    fun usedBy(docId: String) = checklist.filter { it.source == "GLOBAL_REUSE" && it.docId == docId }.map { it.uniId }.distinct().size

    fun withDocStatus(id: String, s: String) = copy(docs = docs.map { if (it.id == id) it.copy(status = s) else it }, edited = edited + "doc:$id")
    fun withCheckStatus(id: String, s: String) = copy(checklist = checklist.map { if (it.id == id) it.copy(customStatus = s) else it }, edited = edited + "chk:$id")
    /** Submitting records today's date; moving back before submission clears it. */
    fun withUniStatus(id: String, s: String, today: LocalDate) = copy(unis = unis.map { u ->
        if (u.id != id) u else u.copy(status = s, submitted = when {
            s in Codes.APPLIED && s != "SKIPPED" -> u.submitted ?: today
            s in Codes.APPLIED -> u.submitted
            else -> null
        })
    }, edited = edited + "uni:$id")
    fun withoutUni(id: String) = copy(unis = unis.filter { it.id != id }, checklist = checklist.filter { it.uniId != id },
        custom = custom.map { if (it.uniId == id) it.copy(uniId = null) else it })

    /** A date changed in the app; kept when the workbook is imported again. */
    fun withUniDates(id: String, change: (Uni) -> Uni) = copy(unis = unis.map { if (it.id == id) change(it) else it }, edited = edited + "dates:$id")

    fun withCustom(e: CustomEvent) = copy(custom = custom.filter { it.id != e.id } + e)
    fun withoutCustom(id: String) = copy(custom = custom.filter { it.id != id })
    /** A fresh id for a new event. */
    fun newCustomId(): String = "EVT_" + ((custom.mapNotNull { it.id.removePrefix("EVT_").toIntOrNull() }.maxOrNull() ?: 0) + 1).toString().padStart(3, '0')
}
