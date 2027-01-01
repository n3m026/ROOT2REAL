package io.github.luffy016.roottoreal

import io.github.luffy016.rtr.plusDays
import io.github.luffy016.rtr.minusDays
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.luffy016.roottoreal.data.WeekReport
import io.github.luffy016.roottoreal.data.streakRecords
import io.github.luffy016.roottoreal.data.weekReport
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.MissionItem
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.TaskState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * SWIGO's notifications (09-notifications-and-widget §2). Each is one inexact alarm armed for its next occurrence;
 * on firing it re-checks the real state, posts at most once per logical date (or week), and re-arms. Nothing polls.
 *  - mission: morning reminder at the user's time, with today's quests
 *  - evening (20:30): streak guard if nothing is done yet, or a boss-gate warning for tomorrow
 *  - weekly (Sunday 19:00): week report, plus the automatic backup to Downloads
 */
object Reminders {
    const val CHANNEL = "mission"
    const val CHANNEL_STREAK = "streak"
    const val CHANNEL_REPORT = "report"
    const val CHANNEL_APPLY = "apply"
    private const val PREFS = "reminders"
    private val EVENING = LocalTime.of(20, 30)
    private val WEEKLY = LocalTime.of(19, 0)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("on", false)
    fun time(ctx: Context): LocalTime = LocalTime.ofSecondOfDay(prefs(ctx).getInt("at", 7 * 3600).toLong())
    fun streakGuard(ctx: Context) = prefs(ctx).getBoolean("streakGuard", true)
    fun weekly(ctx: Context) = prefs(ctx).getBoolean("weekly", true)
    fun autoBackup(ctx: Context) = prefs(ctx).getBoolean("autoBackup", true)
    fun setFlag(ctx: Context, key: String, on: Boolean) { prefs(ctx).edit().putBoolean(key, on).apply(); schedule(ctx) }

    fun set(ctx: Context, on: Boolean, at: LocalTime) {
        prefs(ctx).edit().putBoolean("on", on).putInt("at", at.toSecondOfDay()).apply()
        schedule(ctx)
    }

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(CHANNEL, "Daily mission", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CHANNEL_STREAK, "Streak guard and boss gates", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CHANNEL_REPORT, "Weekly report", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(CHANNEL_APPLY, "Application deadlines", NotificationManager.IMPORTANCE_HIGH),
        ))
    }

    private fun intent(ctx: Context, kind: String) = PendingIntent.getBroadcast(
        ctx, kind.hashCode(), Intent(ctx, AlarmReceiver::class.java).putExtra("kind", kind),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The app records the active enrollment's day start so the widget can roll over without opening the DB here. */
    fun rememberDayStart(ctx: Context, minutes: Int) {
        if (prefs(ctx).getInt("dayStart", -1) != minutes) { prefs(ctx).edit().putInt("dayStart", minutes).apply(); schedule(ctx) }
    }

    private fun nextAt(t: LocalTime, day: DayOfWeek? = null): Long {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        var next = now.with(t).withSecond(0).withNano(0)
        while (!next.isAfter(now) || (day != null && next.dayOfWeek != day)) next = next.plusDays(1)
        return next.toInstant().toEpochMilli()
    }

    /** Arms every alarm from local time, so DST and travel are handled. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        listOf("mission", "dayStart", "evening", "weekly", "apply").forEach { am.cancel(intent(ctx, it)) }
        // shortcut: inexact 10-minute windows, no exact-alarm permission; add the "on-time reminders" opt-in later (09 §2.1).
        val w = 10 * 60_000L
        if (enabled(ctx)) am.setWindow(AlarmManager.RTC_WAKEUP, nextAt(time(ctx)), w, intent(ctx, "mission"))
        val ds = prefs(ctx).getInt("dayStart", 4 * 60)
        am.setWindow(AlarmManager.RTC, nextAt(LocalTime.of(ds / 60, ds % 60)), w, intent(ctx, "dayStart"))
        if (streakGuard(ctx)) am.setWindow(AlarmManager.RTC_WAKEUP, nextAt(EVENING), w, intent(ctx, "evening"))
        if (weekly(ctx) || autoBackup(ctx)) am.setWindow(AlarmManager.RTC_WAKEUP, nextAt(WEEKLY, DayOfWeek.SUNDAY), w, intent(ctx, "weekly"))
        if (ReminderPrefs.applyReminders() && io.github.luffy016.roottoreal.apply.TrackerStore.load() != null)
            am.setWindow(AlarmManager.RTC_WAKEUP, nextAt(LocalTime.of(9, 0)), w, intent(ctx, "apply"))
    }

    /** 09:00: the admissions tracker's reminders for today, as one notification, at most once a day. */
    private fun applyRun(ctx: Context, force: Boolean = false) {
        val today = io.github.luffy016.rtr.today()
        val (title, body) = io.github.luffy016.roottoreal.apply.applyDigest(today)
            ?: if (force) (1..60).firstNotNullOfOrNull { io.github.luffy016.roottoreal.apply.applyDigest(today.plusDays(it)) } ?: return else return
        if (!force && !once(ctx, "applyPosted", today.toString())) return
        post(ctx, 5, CHANNEL_APPLY, R.drawable.swigo_focused, title, body, open(ctx, "apply"))
    }

    private fun open(ctx: Context, extra: String? = null) = PendingIntent.getActivity(ctx, extra?.hashCode() ?: 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply { extra?.let { putExtra(it, true) } },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** One look for every SWIGO notification: his face as the large icon, his line as the title, details below. */
    private fun post(ctx: Context, id: Int, channel: String, pose: Int, title: String, text: String, open: PendingIntent) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        nm.notify(id, Notification.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_swigo)
            .setLargeIcon(BitmapFactory.decodeResource(ctx.resources, pose))
            .setContentTitle(title).setContentText(text.lineSequence().first()).setStyle(Notification.BigTextStyle().bigText(text))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open).build())
    }

    private fun once(ctx: Context, key: String, stamp: String): Boolean {
        if (prefs(ctx).getString(key, null) == stamp) return false
        prefs(ctx).edit().putString(key, stamp).apply(); return true
    }

    /** Morning: today's quests in SWIGO's voice. Skipped when the day is already done, paused, or nothing is active. */
    suspend fun postIfDue(ctx: Context) {
        val repo = (ctx.applicationContext as RtrApp).repo
        val a = repo.active() ?: return
        val m = repo.mission(a)
        val day = (m.status as? DayStatus.Journey)?.day ?: return
        val open = m.items.filter { !it.done && it.task.priority == "required" && it.state != TaskState.SKIPPED }
        if (open.isEmpty() || !once(ctx, "posted", a.today().toString())) return
        postMorning(ctx, day, a.roadmap.roadmap!!.durationDays, m.dayType == "assessment", open)
    }

    private fun postMorning(ctx: Context, day: Int, total: Int, boss: Boolean, open: List<MissionItem>) {
        val title = if (boss) "Boss gate today, Boss! Floor $day" else "Ohayo! Floor $day of $total is open"
        val body = (if (boss) "Ooooh... this one looks serious. Clear these to conquer the gate:\n" else "\"${open.first().task.title}\" is waiting for us.\n") +
            open.joinToString("\n") { "• ${it.task.title}" }
        post(ctx, 1, CHANNEL, if (boss) R.drawable.swigo_shocked else R.drawable.swigo_curious, title, body, open(ctx))
    }

    private fun postGuard(ctx: Context, streak: Int, quest: String?) =
        post(ctx, 2, CHANNEL_STREAK, R.drawable.swigo_angry, "BAKA! Your $streak-day streak ends at midnight",
            "One quest is all it takes to keep it alive. \"${quest ?: "Open your quests"}\" Five minutes, Boss.", open(ctx))

    private fun postReport(ctx: Context, r: WeekReport) {
        val lines = listOfNotNull(
            "${r.floorsCleared} of ${r.floorsTotal} floors cleared, +${"%,d".format(r.xp)} XP",
            r.rightPct?.let { "Training: $it% right over ${r.answers} answers" },
            "Streak: ${r.streak} days",
            r.weak.firstOrNull()?.let { "Trickiest: $it" },
            r.nextGate?.let { "Next boss gate: floor $it, in ${r.nextGateInDays} days" },
        )
        post(ctx, 4, CHANNEL_REPORT, if (r.floorsCleared >= 5) R.drawable.swigo_proud else R.drawable.swigo_focused,
            if (r.floorsCleared >= 5) "Sugoi week, Boss! Here's your report" else "Your week with SWIGO", lines.joinToString("\n"), open(ctx, "report"))
    }

    /**
     * Settings "Preview notifications": the morning, streak-guard and weekly notifications with today's real numbers,
     * ignoring their clock times and once-a-day rules. Returns false when notifications are off or no plan is running.
     */
    suspend fun preview(ctx: Context): Boolean {
        if (!ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) return false
        val repo = (ctx.applicationContext as RtrApp).repo
        val a = repo.active() ?: return false
        val m = repo.mission(a)
        val day = (m.status as? DayStatus.Journey)?.day ?: return false
        val required = m.items.filter { it.task.priority == "required" }.ifEmpty { m.items }
        if (required.isNotEmpty()) postMorning(ctx, day, a.roadmap.roadmap!!.durationDays, m.dayType == "assessment", required)
        val streak = Streaks.current(a.streakRecords(repo.daysFlow(a.enrollment.id).first(), m.items.any { it.done }), a.settings.streak.freezes)
        postGuard(ctx, maxOf(streak, 1), m.items.firstOrNull { !it.done }?.task?.title)
        postReport(ctx, repo.weekReport(a))
        applyRun(ctx, force = true) // the next application reminders, if there's a tracker
        return true
    }

    /** Evening: guard the streak, or warn about tomorrow's boss gate. */
    private suspend fun evening(ctx: Context) {
        val repo = (ctx.applicationContext as RtrApp).repo
        val a = repo.active() ?: return
        val m = repo.mission(a)
        if (m.status !is DayStatus.Journey) return
        val today = a.today()
        val doneToday = m.items.any { it.done }
        val streak = Streaks.current(a.streakRecords(repo.daysFlow(a.enrollment.id).first(), doneToday), a.settings.streak.freezes)
        if (!doneToday && streak > 0 && once(ctx, "guard", today.toString())) {
            postGuard(ctx, streak, m.items.firstOrNull { !it.done }?.task?.title)
            return
        }
        val tomorrow = repo.mission(a, today.plusDays(1))
        val gateDay = (tomorrow.status as? DayStatus.Journey)?.day
        if (tomorrow.dayType == "assessment" && gateDay != null && once(ctx, "gateEve", today.toString())) {
            post(ctx, 3, CHANNEL_STREAK, R.drawable.swigo_focused, "Boss gate tomorrow: floor $gateDay",
                "Rest well tonight. Tomorrow we prove this stage:\n" + tomorrow.items.joinToString("\n") { "• ${it.task.title}" }, open(ctx))
        }
    }

    /** Sunday: the week in numbers, and an automatic backup file in Downloads. */
    private suspend fun weeklyRun(ctx: Context) {
        val repo = (ctx.applicationContext as RtrApp).repo
        val a = repo.active() ?: return
        val week = a.today().toString()
        if (autoBackup(ctx) && once(ctx, "backupWeek", week)) runCatching { saveBackup(ctx, repo.exportArchive()) }
        if (!weekly(ctx) || !once(ctx, "reportWeek", week)) return
        postReport(ctx, repo.weekReport(a))
    }

    /** Writes the backup to Downloads/ROOT2ROUTE (visible to the user, survives uninstall); keeps the newest four. */
    fun saveBackup(ctx: Context, json: String) {
        val name = "rtr-backup-${LocalDate.now()}.json"
        if (Build.VERSION.SDK_INT >= 29) {
            val cr = ctx.contentResolver
            val folder = Environment.DIRECTORY_DOWNLOADS + "/ROOT2ROUTE/"
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            }
            val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return
            cr.openOutputStream(uri)?.use { it.write(json.encodeToByteArray()) }
            // Prune: our own files only (scoped storage only lists what this app created).
            cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE 'rtr-backup-%'", arrayOf(folder),
                "${MediaStore.MediaColumns.DISPLAY_NAME} DESC")?.use { c ->
                var i = 0
                while (c.moveToNext()) if (++i > 4) cr.delete(android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)), null, null)
            }
        } else {
            // shortcut: Android 9 and older keep the copy in app storage (no permission needed); move to Downloads if that matters.
            val dir = File(ctx.getExternalFilesDir(null), "backups").apply { mkdirs() }
            File(dir, name).writeText(json)
            dir.listFiles()!!.sortedByDescending { it.name }.drop(4).forEach { it.delete() }
        }
        prefs(ctx).edit().putString("lastBackup", LocalDate.now().toString()).apply()
    }

    fun lastBackup(ctx: Context): String? = prefs(ctx).getString("lastBackup", null)

    /** Recovery after reboot or time change (09 §2.3): post once if today's time passed, within the morning grace window. */
    suspend fun recover(ctx: Context) {
        if (enabled(ctx) && LocalTime.now() >= time(ctx) && LocalTime.now() < LocalTime.NOON) postIfDue(ctx)
        schedule(ctx)
    }

    suspend fun fire(ctx: Context, kind: String) = when (kind) {
        "mission" -> postIfDue(ctx)
        "evening" -> evening(ctx)
        "weekly" -> weeklyRun(ctx)
        "apply" -> applyRun(ctx)
        else -> Unit
    }

}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { Reminders.fire(ctx, intent.getStringExtra("kind") ?: "dayStart"); TodayWidget.update(ctx); BoardWidget.update(ctx) }
            finally { Reminders.schedule(ctx); done.finish() }
        }
    }
}

/** Alarms are cleared on reboot and drift on clock changes: re-arm and refresh (NOT-02). */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { Reminders.recover(ctx); TodayWidget.update(ctx); BoardWidget.update(ctx); io.github.luffy016.roottoreal.focus.Focus.restore(ctx) } finally { done.finish() }
        }
    }
}
