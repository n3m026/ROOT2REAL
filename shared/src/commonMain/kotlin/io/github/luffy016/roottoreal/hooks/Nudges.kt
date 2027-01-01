package io.github.luffy016.roottoreal.hooks

import io.github.luffy016.rtr.plusDays
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** One reminder: when ([minute] of the day), what SWIGO says, and his face ([pose]: a SWIGO mood key). */
data class Nudge(val kind: String, val minute: Int, val title: String, val body: String, val pose: String)

/**
 * The reminder ladder, the same on every platform. Every reminder leads to a quest (the app opens on today's
 * quests or a 5-minute start); none fire in quiet hours; at most [MAX] a day. After a week away SWIGO stops,
 * and tries once more on a fresh start: the next Monday or 1st of the month.
 */
object Nudges {
    const val QUIET_END = 7 * 60
    const val QUIET_START = 22 * 60 + 30
    const val EVENING = 20 * 60 + 30
    const val SNOOZED = 21 * 60
    const val LAST_CALL = 22 * 60
    const val MAX = 3

    /** The fresh-start day after a long break: the first Monday or 1st of the month after SWIGO went quiet. */
    fun offerDate(lastActive: LocalDate): LocalDate {
        var d = lastActive.plusDays(9) // away 8: the day after "I'll stop"
        while (d.dayOfWeek != DayOfWeek.MONDAY && d.day != 1) d = d.plusDays(1)
        return d
    }

    /**
     * Today's reminders in time order. Empty when today is done, the journey isn't running, or SWIGO is quiet.
     * [snoozed]: "Remind me at 9 pm" was tapped, so the 20:30 one comes at 21:00 instead.
     */
    fun plan(s: Snapshot, morning: Int, today: LocalDate, snoozed: Boolean = false): List<Nudge> =
        ladder(s, morning, today).map { if (snoozed && it.kind == "evening") it.copy(minute = SNOOZED) else it }

    private fun ladder(s: Snapshot, morning: Int, today: LocalDate): List<Nudge> {
        if (s.done || s.floor == null) return emptyList()
        val next = s.next?.let { "\"$it\"" } ?: "Today's floor"
        val keep = if (s.stake > 0) "your ${s.stake}-day streak" else "a new streak"
        return when (s.away) {
            0 -> listOfNotNull(
                Nudge("mission", morning, if (s.boss) "Boss gate today! Floor ${s.floor}" else "Ohayo! Floor ${s.floor} is open",
                    "$next is waiting for us." + if (s.left > 1) " ${s.left} quests today." else "", if (s.boss) "shocked" else "curious"),
                Nudge("evening", EVENING, if (s.stake > 0) "Your ${s.stake}-day streak ends tonight" else "Still time for one quest",
                    "One quest or 10 minutes of focus keeps $keep. Start with 5?", "disappointed"),
                if (s.stake > 0) Nudge("last", LAST_CALL, "Last call, Boss", "5 minutes keeps $keep. I'll wait up.", "shocked") else null,
            )
            1 -> listOfNotNull(
                Nudge("mission", morning, "Comeback day!", "One quest or 10 minutes brings back $keep. I'm waiting at the door.", "comeback"),
                Nudge("evening", EVENING, "Still waiting at the door", "$next takes a few minutes. Tonight still counts.", "disappointed"),
                if (s.stake > 0) Nudge("last", LAST_CALL, "Last chance for your ${s.stake}-day streak", "When today ends it's gone. 5 minutes, Boss?", "shocked") else null,
            )
            2 -> listOf(Nudge("mission", morning, "Two days, Boss...", "I miss you. One quest and we start a new streak together.", "disappointed"))
            in 3..6 -> listOf(Nudge("mission", morning, "It's getting dusty in here", "Floor ${s.floor} is still open. 5 minutes is enough to start again.", "disappointed"))
            7 -> listOf(Nudge("mission", morning, "These reminders don't seem to be working", "So I'll stop sending them. I'm still here whenever you want to come back.", "sleepy"))
            else -> {
                val last = s.lastActive?.let(LocalDate::parse) ?: return emptyList()
                if (today != offerDate(last)) emptyList()
                else listOf(Nudge("mission", morning, if (today.day == 1) "New month, fresh start" else "New week, fresh start",
                    "Clean slate, Boss. Start with 5 minutes today?", "happy"))
            }
        }
    }
}
