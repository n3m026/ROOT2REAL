package io.github.luffy016.roottoreal

/**
 * The user's reminder choices, shared by every platform. Same store and keys the Android alarms always used
 * ("reminders"), so existing settings carry over. Each platform turns them into its own scheduled notifications.
 */
object ReminderPrefs {
    private fun p() = store("reminders")
    /** On unless turned off: reminders are how SWIGO pulls you back (the OS still asks for permission first). */
    fun enabled() = p().getBoolean("on", true)
    /** Minutes after midnight for the morning reminder. */
    fun minutes() = p().getInt("at", 7 * 3600) / 60
    /** The time the user picked, or null to use the learned habit time. */
    fun pickedMinutes(): Int? = if (p().contains("at")) minutes() else null
    /** First reminder of the day: the picked time, else 15 minutes before the usual first quest, else 08:00. */
    fun morning(habit: Int?): Int = pickedMinutes() ?: habit ?: 8 * 60
    /** Back to the learned time. */
    fun useHabit() { p().edit().remove("at").apply(); Env.platform.scheduleReminders() }
    fun streakGuard() = p().getBoolean("streakGuard", true)
    fun weekly() = p().getBoolean("weekly", true)
    fun autoBackup() = p().getBoolean("autoBackup", true)
    /** Daily 09:00 digest from the admissions tracker. */
    fun applyReminders() = p().getBoolean("apply", true)
    fun lastBackup(): String? = p().getString("lastBackup", null)
    fun dayStart() = p().getInt("dayStart", 4 * 60)

    fun setFlag(key: String, on: Boolean) { p().edit().putBoolean(key, on).apply(); Env.platform.scheduleReminders() }
    fun set(on: Boolean, minutes: Int) {
        p().edit().putBoolean("on", on).putInt("at", minutes * 60).apply()
        if (on) Env.platform.requestNotificationPermission()
        Env.platform.scheduleReminders()
    }
    fun markBackup(date: String) = p().edit().putString("lastBackup", date).apply()
    /** "Remind me at 9 pm" was tapped on [date]: tonight's 20:30 reminder moves to 21:00. */
    fun snoozedOn(date: String) = p().getString("snoozed", null) == date
    fun snooze(date: String) { p().edit().putString("snoozed", date).apply(); Env.platform.scheduleReminders() }
    /** Today's reminder plan with the user's switches applied: the first one needs reminders on, the evening ones the streak guard. */
    fun plan(s: io.github.luffy016.roottoreal.hooks.Snapshot, today: kotlinx.datetime.LocalDate): List<io.github.luffy016.roottoreal.hooks.Nudge> =
        io.github.luffy016.roottoreal.hooks.Nudges.plan(s, morning(s.habit), today, snoozedOn(today.toString()))
            .filter { if (it.kind == "mission") enabled() else streakGuard() }
    /** The active plan's day start, so reminders and the widget roll over with it. */
    fun rememberDayStart(minutes: Int) {
        if (p().getInt("dayStart", -1) != minutes) { p().edit().putInt("dayStart", minutes).apply(); Env.platform.scheduleReminders() }
    }
}
