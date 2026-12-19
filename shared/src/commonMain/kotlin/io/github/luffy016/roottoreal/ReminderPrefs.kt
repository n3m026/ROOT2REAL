package io.github.luffy016.roottoreal

/**
 * The user's reminder choices, shared by every platform. Same store and keys the Android alarms always used
 * ("reminders"), so existing settings carry over. Each platform turns them into its own scheduled notifications.
 */
object ReminderPrefs {
    private fun p() = store("reminders")
    fun enabled() = p().getBoolean("on", false)
    /** Minutes after midnight for the morning reminder. */
    fun minutes() = p().getInt("at", 7 * 3600) / 60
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
    /** The active plan's day start, so reminders and the widget roll over with it. */
    fun rememberDayStart(minutes: Int) {
        if (p().getInt("dayStart", -1) != minutes) { p().edit().putInt("dayStart", minutes).apply(); Env.platform.scheduleReminders() }
    }
}
