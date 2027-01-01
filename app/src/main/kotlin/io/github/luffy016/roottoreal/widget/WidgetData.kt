package io.github.luffy016.roottoreal.widget

import io.github.luffy016.rtr.minusDays
import android.content.Context
import io.github.luffy016.roottoreal.RtrApp
import io.github.luffy016.roottoreal.data.SimClock
import io.github.luffy016.roottoreal.ReminderPrefs
import io.github.luffy016.roottoreal.data.record
import io.github.luffy016.roottoreal.data.streakRecords
import io.github.luffy016.roottoreal.hooks.Hooks
import io.github.luffy016.roottoreal.focus.Focus
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.MissionItem
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.TaskState
import io.github.luffy016.rtr.Xp
import kotlinx.coroutines.flow.first
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** A mission row in the widget; [toggleable] = its box can be ticked or unticked from the widget (otherwise it opens the app). */
data class WMission(val key: String, val title: String, val done: Boolean, val toggleable: Boolean)

/** Everything one widget update shows, read from the same records as the app (the widget never invents progress). */
data class WidgetData(
    val mood: Mood, val clip: Clip, val bubble: String,
    val dayLabel: String, val dayPct: Int, val dayPctLabel: String, val done: Int, val count: Int, val streak: Int,
    /** Today's first quest is done: the streak is safe for today (the flame is lit). */
    val streakLit: Boolean,
    /** After 8 pm with nothing done and a streak to lose: the chip shows an hourglass and when the day ends. */
    val streakEnds: String?,
    /** Today is a boss gate. */
    val boss: Boolean,
    /** The castle (stage) the player is in, for the widget's place line. */
    val stage: String?,
    val xp: Int, val level: Int, val levelXp: Int, val levelSpan: Int,
    val next: String, val missions: List<WMission>, val milestone: String?, val milestoneIn: String?,
    /** When the automatic mood next changes by the clock alone (evening, night, morning, end of celebration). */
    val nextMoodChange: Long?,
)

/** Same rule as the Quests screen: checklists need every item, practice quests complete themselves. */
fun tickable(item: MissionItem, checked: Set<String>): Boolean = !item.done && item.state != TaskState.LOCKED && item.state != TaskState.SKIPPED &&
    when (item.task.completion.mode) {
        "recite" -> false
        "checklist" -> item.task.completion.checklist.all { it.id in checked }
        else -> true
    }

/** Owner-approved automatic mood; first matching rule wins. [hour] is local 0-23. */
fun autoMood(focusing: Boolean, celebrating: Boolean, hour: Int, cleared: Boolean, doneToday: Int, missedYesterday: Boolean, paused: Boolean = false, away: Int = 0): String = when {
    paused -> "sleepy"                    // camp: never angry about a planned break
    focusing -> "focused"
    celebrating -> "celebrating"          // within an hour of clearing the day
    hour >= 23 || hour < 5 -> "sleepy"
    cleared -> "proud"
    doneToday == 0 && away >= 7 -> "sleepy"      // a week away: SWIGO stopped nagging and waits quietly
    doneToday == 0 && (missedYesterday || away >= 1) -> "comeback"
    doneToday == 0 && hour >= 21 -> "frustrated"
    doneToday == 0 && hour >= 18 -> "angry"
    doneToday == 0 -> "curious"
    else -> "happy"
}

object WidgetLoader {
    suspend fun load(ctx: Context): WidgetData {
        val repo = (ctx.applicationContext as RtrApp).repo
        // Close any past days first, or the streak and "missed yesterday" stay stale until the app is opened.
        // shortcut: not under the app's write mutex (same as CompleteMissionAction); closing is idempotent.
        repo.catchUp(repo.active() ?: return empty(ctx))
        val a = repo.active()!!
        val m = repo.mission(a)
        val checked = repo.checked(a.enrollment.id)
        val xpRows = repo.xpFlow().first()
        val days = repo.daysFlow(a.enrollment.id).first()
        val total = xpRows.sumOf { it.amount }
        val level = Xp.level(total)
        val streakLit = m.items.any { it.done }
        val streak = Streaks.current(a.streakRecords(days, streakLit), a.settings.streak.freezes)
        val n = a.roadmap.roadmap!!.durationDays
        val req = m.items.filter { it.task.priority == "required" }
        val left = req.filter { !it.done && it.state != TaskState.SKIPPED }
        val cleared = req.isNotEmpty() && left.isEmpty()
        val doneAny = m.items.count { it.done }
        val today = a.today()

        // ---- automatic mood (owner-approved rules) ----
        val now = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(SimClock.now().toEpochMilliseconds()), java.time.ZoneId.of(a.zone.id))
        val h = now.hour
        val lastTaskAt = xpRows.filter { it.logicalDate == today.toString() && it.sourceKey.startsWith("task:") }.maxOfOrNull { it.at }
        val missedYesterday = days.any { it.logicalDate == today.minusDays(1).toString() && it.result == "MISSED" }
        val focusing = Focus.active(ctx)?.running() == true
        val celebrateUntil = lastTaskAt?.plus(60 * 60_000L)?.takeIf { cleared && it > now.toInstant().toEpochMilli() }
        val status0 = m.status
        val paused = status0 is DayStatus.Paused
        val away = if (doneAny > 0) 0 else Hooks.away(days.map { it.record() }, Hooks.state.value.kept).first
        val auto = autoMood(focusing, celebrateUntil != null, h, cleared, doneAny, missedYesterday, paused, away)
        // A fresh world event (castle conquered, floor cleared...) wins over the clock-driven mood until it expires.
        val event = Swigo.activeEvent()
        val override = Swigo.moodOverride().takeIf { it != "auto" }
        val mood = Swigo.MOODS[override ?: event?.first ?: auto] ?: Swigo.MOODS.getValue(auto)
        val line = when {
            override == null && event != null -> event.second
            override == null && paused -> Swigo.format(Swigo.CAMP, "Boss")
            override == null && away >= 7 -> "I'll be right here when you're ready, Boss."
            override == null && away >= 2 -> "It's getting dusty in here. 5 minutes, Boss?"
            else -> Swigo.lineFor(mood).first
        }
        val ds = ReminderPrefs.dayStart()
        val streakEnds = if (!streakLit && streak > 0 && status0 is DayStatus.Journey && (h >= 20 || h < ds / 60)) "ends %d:%02d".format(ds / 60, ds % 60) else null
        val temp = Swigo.temp()
        val from = Xp.xpForLevel(level); val to = Xp.xpForLevel(level + 1)
        Swigo.remember(mood.key, level, to - total)

        val status = m.status
        val dayLabel = when (status) {
            is DayStatus.Journey -> "%03d / %03d".format(status.day, n) + if (status.attempt > 0) " · RETRY" else ""
            is DayStatus.Maintenance -> "Journey done"
            DayStatus.Paused -> "Paused"
            DayStatus.NotStarted -> "Starts ${a.plan.startDate}"
        }
        val current = (status as? DayStatus.Journey)?.day ?: if (status is DayStatus.Maintenance) n + 1 else 0
        val stage = a.roadmap.phases.firstOrNull { current in it.fromDay..it.toDay }?.title
        // Next boss gate (or the journey's end) with a day-level countdown.
        val gate = (maxOf(current, 1)..n).firstOrNull(a.schedule::isGate)
        val target = gate ?: n.takeIf { current <= n }
        val milestone = target?.let { d ->
            val phase = a.roadmap.phases.firstOrNull { d in it.fromDay..it.toDay }?.title
            if (gate != null) "Boss gate on floor $d" else "Journey's end, floor $d"
        }
        val milestoneIn = target?.let { d ->
            val date = a.schedule.dateOf(d, a.plan)
            when (val k = io.github.luffy016.rtr.daysBetween(today, date)) { 0L -> "today"; 1L -> "tomorrow"; else -> "in $k days" }
        }
        return WidgetData(
            mood = mood, clip = temp?.let { Clips.reaction(it.clip) } ?: Clips.mood(mood.key), bubble = temp?.text ?: line,
            dayLabel = dayLabel, dayPct = if (current in 1..n) current * 100 / n else if (current > n) 100 else 0,
            dayPctLabel = io.github.luffy016.roottoreal.ui.percentLabel(current.coerceIn(0, n), n),
            done = req.count { it.done }, count = req.size, streak = streak, streakLit = streakLit, streakEnds = streakEnds, boss = m.dayType == "assessment", stage = stage,
            xp = total, level = level, levelXp = total - from, levelSpan = to - from,
            next = m.items.firstOrNull { !it.done && it.state != TaskState.SKIPPED }?.task?.title ?: "All missions complete",
            missions = m.items.take(5).map { WMission(it.instanceKey, it.task.title, it.done, it.done || tickable(it, checked[it.instanceKey].orEmpty())) },
            milestone = milestone, milestoneIn = milestoneIn,
            nextMoodChange = listOfNotNull(celebrateUntil, nextBoundary(now)).minOrNull(),
        )
    }

    private fun nextBoundary(now: ZonedDateTime): Long =
        listOf(5, 18, 20, 21, 23).map { now.toLocalDate().atTime(it, 0).atZone(now.zone) }.plus(now.toLocalDate().plusDays(1).atTime(5, 0).atZone(now.zone))
            .first { it.isAfter(now) }.toInstant().toEpochMilli()

    private fun empty(ctx: Context): WidgetData {
        val mood = Swigo.MOODS.getValue("curious")
        return WidgetData(mood, Clips.mood("idle"), Swigo.format(Line("Nani?! No roadmap yet. Open the app!", "Huh?! No roadmap yet. Open the app!", "Nani?! Roadmap ga nai! App hiraite!"), "Boss"),
            "—", 0, "0%", 0, 0, 0, false, null, false, null, 0, 1, 0, 100, "Add a roadmap in the app", emptyList(), null, null, null)
    }
}
