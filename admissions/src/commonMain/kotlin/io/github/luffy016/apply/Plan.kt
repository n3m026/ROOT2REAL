package io.github.luffy016.apply

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

enum class EventType(val label: String) {
    VPD_ORDER("Order VPD"), PORTAL_OPEN("Portal opens"), TARGET_APPLY("Target submit"), HARD_DEADLINE("Deadline"), ACTION_DUE("Fix due"), CUSTOM("My event")
}
enum class EventState { UPCOMING, ACTIVE_NAG, OVERDUE_MISSED, DONE }

/**
 * One calendar entry, always recomputed from the universities, the profile and the user's own events (never stored).
 * [uni] is null only for a personal event not linked to a university; [custom] is set for the user's own events.
 */
data class Event(val uni: Uni?, val type: EventType, val date: LocalDate, val start: LocalDate, val state: EventState, val custom: CustomEvent? = null) {
    /** "Deadline: TU X" or the user's own title. */
    val title: String get() = custom?.title ?: "${type.label}: ${uni?.university.orEmpty()}"
    val key: String get() = custom?.id ?: "${uni?.id}-${type.name}"
}

/** The university date behind an event type (CUSTOM has none). */
fun Uni.dateOf(type: EventType): LocalDate? = when (type) {
    EventType.VPD_ORDER -> vpdOrderBy; EventType.PORTAL_OPEN -> portalOpen; EventType.TARGET_APPLY -> targetApply
    EventType.HARD_DEADLINE -> hardDeadline; EventType.ACTION_DUE -> actionDue; EventType.CUSTOM -> null
}

fun Uni.withDate(type: EventType, d: LocalDate): Uni = when (type) {
    EventType.VPD_ORDER -> copy(vpdOrderBy = d, vpdOrderByEstimated = false); EventType.PORTAL_OPEN -> copy(portalOpen = d)
    EventType.TARGET_APPLY -> copy(targetApply = d); EventType.HARD_DEADLINE -> copy(hardDeadline = d); EventType.ACTION_DUE -> copy(actionDue = d)
    EventType.CUSTOM -> this
}

/** One reminder for a given day; a day's reminders are shown as one notification. */
data class Reminder(val uni: Uni?, val type: EventType, val text: String, val urgent: Boolean)

/** A document that runs out too early. */
data class ExpiryWarning(val doc: Doc, val needed: LocalDate)

fun Tracker.events(today: LocalDate): List<Event> = (unis.flatMap { u ->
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
} + custom.map { c ->
    val start = c.date.plusDays(-(c.remindDaysBefore.maxOrNull() ?: 0))
    Event(c.uniId?.let { uni(it) }, EventType.CUSTOM, c.date, start, when { c.done -> EventState.DONE; today > c.date -> EventState.OVERDUE_MISSED
        today >= start -> EventState.ACTIVE_NAG; else -> EventState.UPCOMING }, c)
}).sortedWith(compareBy({ it.date }, { it.type.ordinal }))

/**
 * What to remind about on [day]:
 *  - deadlines and fixes: on each nag_cadence day before (14, 7, 3, 1), on the day, then every 3 days for up to 30 days
 *    after, until the status says it's submitted or dropped;
 *  - VPD order, portal opening and target date: when the reminder window starts, and on the day;
 *  - the user's own events: on each chosen day before, until marked done.
 */
fun Tracker.remindersOn(day: LocalDate): List<Reminder> = events(day).filter { it.state != EventState.DONE }.mapNotNull { e ->
    val left = daysBetween(day, e.date); val u = e.uni
    if (e.type == EventType.CUSTOM) {
        val c = e.custom!!
        return@mapNotNull if (left in c.remindDaysBefore) Reminder(u, e.type, if (left == 0) "${c.title}: today." else "${c.title}: in ${days(left)} (${e.date}).", left <= 1) else null
    }
    u!!; val name = u.university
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
    val unis = new.unis.map { u0 ->
        val o = old.uni(u0.id)
        var u = u0
        if (o != null && "uni:${u.id}" in old.edited) u = u.copy(status = o.status, submitted = o.submitted)
        if (o != null && "dates:${u.id}" in old.edited) u = u.copy(vpdOrderBy = o.vpdOrderBy, vpdOrderByEstimated = o.vpdOrderByEstimated, portalOpen = o.portalOpen,
            targetApply = o.targetApply, hardDeadline = o.hardDeadline, expectedDecision = o.expectedDecision, actionDue = o.actionDue)
        u
    }
    val checks = new.checklist.map { c ->
        old.checklist.firstOrNull { it.id == c.id }?.takeIf { "chk:${c.id}" in old.edited }?.let { c.copy(customStatus = it.customStatus) } ?: c
    }
    val goneUnis = old.unis.filter { o -> unis.none { it.id == o.id } }
    goneUnis.filter { "added:${it.id}" !in old.edited }
        .forEach { issues += Issue(false, "3_Uni_Shortlist", "${it.university} (${it.id}) isn't in the new file; kept it. Remove it in the app if you dropped it.") }
    val goneDocs = old.docs.filter { o -> docs.none { it.id == o.id } }
    goneDocs.forEach { issues += Issue(false, "2_Global_Docs_Bucket", "${it.name} (${it.id}) isn't in the new file; kept it.") }
    val keptChecks = old.checklist.filter { o -> o.uniId in goneUnis.map { it.id } && checks.none { it.id == o.id } }
    // The user's own events belong to the app: keep them all, and add any new ones from the file.
    val custom = old.custom + new.custom.filter { n -> old.custom.none { it.id == n.id } }
    val lists = old.lists + new.lists.filter { n -> old.lists.none { it.id == n.id } }
    val profile = if ("profile" in old.edited) old.profile else new.profile
    return Tracker(new.schemaVersion, profile, docs + goneDocs, unis + goneUnis, checks + keptChecks, old.edited, custom, lists) to issues
}

/** One step on a university's road, from shortlist to result. [date] is when it happened or is expected. */
data class Step(val title: String, val date: LocalDate?, val done: Boolean, val note: String = "")

fun Tracker.timeline(u: Uni, today: LocalDate): List<Step> {
    val (ready, total) = readiness(u.id)
    val decided = u.status == "ADMITTED" || u.status == "REJECTED"
    val submitted = u.submitted != null || u.status in Codes.APPLIED && u.status != "SKIPPED"
    return listOfNotNull(
        Step("Shortlisted", null, true),
        u.portalOpen?.let { Step("Portal opens", it, today >= it) },
        Step("VPD ordered", u.vpdOrderBy, u.status in Codes.VPD_DONE, if (u.vpdOrderByEstimated) "estimated date" else "").takeIf { u.vpdRequired },
        Step("Documents ready", null, total > 0 && ready == total, if (total > 0) "$ready of $total" else ""),
        Step("Application submitted", u.submitted ?: u.targetApply ?: u.hardDeadline, submitted, if (submitted) "" else "deadline ${u.hardDeadline}"),
        Step("Awaiting decision", u.expectedDecision, decided),
        Step(when (u.status) { "ADMITTED" -> "Admitted"; "REJECTED" -> "Not admitted"; else -> "Result" }, null, decided),
    )
}

/** Mandatory requirements over the active universities: (complete, in progress, not started). */
fun Tracker.overall(): Triple<Int, Int, Int> {
    val active = unis.filter { it.status != "SKIPPED" && it.status != "REJECTED" }.map { it.id }.toSet()
    val items = checklist.filter { it.uniId in active && it.mandatory == "YES" }.map { status(it) }.filter { it !in Codes.NOT_NEEDED }
    val done = items.count { it in Codes.COMPLETE }
    val started = items.count { it in setOf("IN_PROGRESS", "DRAFTING") }
    return Triple(done, started, items.size - done - started)
}

/** Worth a celebration: a university newly submitted or admitted, its documents newly all ready, or one of the user's checklists finished. */
fun reachedMilestone(old: Tracker, new: Tracker): Boolean = new.unis.any { u ->
    val o = old.uni(u.id) ?: return@any false
    val (r, n) = new.readiness(u.id); val (or, on) = old.readiness(u.id)
    (u.status == "ADMITTED" && o.status != "ADMITTED") || (u.status == "SUBMITTED" && o.status !in Codes.APPLIED) || (n > 0 && r == n && !(on > 0 && or == on))
} || new.lists.any { l -> val o = old.lists.firstOrNull { it.id == l.id } ?: return@any false; l.items.isNotEmpty() && l.done == l.items.size && o.done < o.items.size }
