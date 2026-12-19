package io.github.luffy016.apply

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

enum class EventType(val label: String) {
    VPD_ORDER("Order VPD"), PORTAL_OPEN("Portal opens"), TARGET_APPLY("Target submit"), HARD_DEADLINE("Deadline"), ACTION_DUE("Fix due")
}
enum class EventState { UPCOMING, ACTIVE_NAG, OVERDUE_MISSED, DONE }

/** One calendar entry, always recomputed from the universities and the profile (never stored). */
data class Event(val uni: Uni, val type: EventType, val date: LocalDate, val start: LocalDate, val state: EventState)

/** One reminder for a given day; a day's reminders are shown as one notification. */
data class Reminder(val uni: Uni, val type: EventType, val text: String, val urgent: Boolean)

/** A document that runs out too early. */
data class ExpiryWarning(val doc: Doc, val needed: LocalDate)

fun Tracker.events(today: LocalDate): List<Event> = unis.flatMap { u ->
    val p = profile
    val applied = u.status in Codes.APPLIED || u.submitted != null
    listOfNotNull(
        u.vpdOrderBy?.takeIf { u.vpdRequired }?.let { Triple(EventType.VPD_ORDER, it, p.remindBeforeVpdDays) to (u.status in Codes.VPD_DONE) },
        u.portalOpen?.let { Triple(EventType.PORTAL_OPEN, it, p.remindBeforeOpenDays) to applied },
        u.targetApply?.let { Triple(EventType.TARGET_APPLY, it, p.remindBeforeOpenDays) to applied },
        Triple(EventType.HARD_DEADLINE, u.hardDeadline, p.nagCadenceDays.maxOrNull() ?: 14) to applied,
        u.actionDue?.takeIf { u.status == "ACTION_NEEDED" }?.let { Triple(EventType.ACTION_DUE, it, p.nagCadenceDays.maxOrNull() ?: 14) to false },
    ).map { (t, done) ->
        val (type, date, lead) = t
        val start = date.plusDays(-lead)
        // A portal that has opened isn't missed, it's open: that event is simply over.
        val passed = today > date
        Event(u, type, date, start, when { done || (passed && type == EventType.PORTAL_OPEN) -> EventState.DONE; passed -> EventState.OVERDUE_MISSED
            today >= start -> EventState.ACTIVE_NAG; else -> EventState.UPCOMING })
    }
}.sortedWith(compareBy({ it.date }, { it.type.ordinal }))

/**
 * What to remind about on [day]:
 *  - deadlines and fixes: on each nag_cadence day before (14, 7, 3, 1), on the day, then every 3 days for up to 30 days
 *    after, until the status says it's submitted or dropped;
 *  - VPD order, portal opening and target date: when the reminder window starts, and on the day.
 */
fun Tracker.remindersOn(day: LocalDate): List<Reminder> = events(day).filter { it.state != EventState.DONE }.mapNotNull { e ->
    val left = daysBetween(day, e.date); val u = e.uni; val name = u.university
    val (ready, total) = readiness(u.id)
    val docs = if (total > 0) " ($ready of $total documents ready)" else ""
    when (e.type) {
        EventType.HARD_DEADLINE, EventType.ACTION_DUE -> {
            val what = if (e.type == EventType.HARD_DEADLINE) "deadline" else "requested fix"
            when {
                left > 0 && left in profile.nagCadenceDays -> Reminder(u, e.type, "$name: $what in ${days(left)}$docs.", left <= 3)
                left == 0 -> Reminder(u, e.type, "$name: the $what is TODAY$docs.", true)
                left < 0 && -left <= 30 && -left % 3 == 0 -> Reminder(u, e.type, "$name: the $what passed ${days(-left)} ago. Submitted? Update the status.", true)
                else -> null
            }
        }
        else -> when (day) {
            e.start -> Reminder(u, e.type, when (e.type) {
                EventType.VPD_ORDER -> "$name: order the VPD by ${e.date} (in ${days(left)})."
                EventType.PORTAL_OPEN -> "$name: the portal opens in ${days(left)}. Get the documents ready$docs."
                else -> "$name: aim to submit by ${e.date} (in ${days(left)})$docs."
            }, false)
            e.date -> Reminder(u, e.type, when (e.type) {
                EventType.VPD_ORDER -> "$name: order the VPD today."
                EventType.PORTAL_OPEN -> "$name: the portal is open today."
                else -> "$name: today is your target day to submit$docs."
            }, e.type == EventType.VPD_ORDER)
            else -> null
        }
    }
}

private fun days(n: Int) = if (n == 1) "1 day" else "$n days"

/** Documents that expire before the semester starts (a passport needs 12 more months for the visa). */
fun Tracker.expiryWarnings(): List<ExpiryWarning> {
    val start = profile.semesterStart ?: return emptyList()
    return docs.filter { it.status !in Codes.NOT_NEEDED }.mapNotNull { d ->
        val passport = d.id == "DOC_PASSPORT" || d.name.contains("passport", ignoreCase = true) && !d.name.contains("photo", ignoreCase = true)
        val needed = if (passport) start.plus(12, DateTimeUnit.MONTH) else start
        d.expiry?.takeIf { it < needed }?.let { ExpiryWarning(d, needed) }
    }
}

/**
 * A re-imported workbook merged into the current tracker by id: new rows are added and every field is updated,
 * except statuses that were changed in the app since. Rows missing from the new file are kept and reported.
 */
fun merge(old: Tracker, new: Tracker): Pair<Tracker, List<Issue>> {
    val issues = mutableListOf<Issue>()
    val docs = new.docs.map { d -> old.doc(d.id)?.takeIf { "doc:${d.id}" in old.edited }?.let { d.copy(status = it.status) } ?: d }
    val unis = new.unis.map { u ->
        old.uni(u.id)?.takeIf { "uni:${u.id}" in old.edited }?.let { u.copy(status = it.status, submitted = it.submitted) } ?: u
    }
    val checks = new.checklist.map { c ->
        old.checklist.firstOrNull { it.id == c.id }?.takeIf { "chk:${c.id}" in old.edited }?.let { c.copy(customStatus = it.customStatus) } ?: c
    }
    val goneUnis = old.unis.filter { o -> unis.none { it.id == o.id } }
    goneUnis.forEach { issues += Issue(false, "3_Uni_Shortlist", "${it.university} (${it.id}) isn't in the new file; kept it. Remove it in the app if you dropped it.") }
    val goneDocs = old.docs.filter { o -> docs.none { it.id == o.id } }
    goneDocs.forEach { issues += Issue(false, "2_Global_Docs_Bucket", "${it.name} (${it.id}) isn't in the new file; kept it.") }
    val keptChecks = old.checklist.filter { o -> o.uniId in goneUnis.map { it.id } && checks.none { it.id == o.id } }
    val kept = setOf("uni:", "doc:", "chk:")
    return Tracker(new.schemaVersion, new.profile, docs + goneDocs, unis + goneUnis, checks + keptChecks,
        old.edited.filter { k -> kept.any { k.startsWith(it) } }.toSet()) to issues
}
