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
import io.github.luffy016.roottoreal.data.weekReport
import io.github.luffy016.roottoreal.hooks.Nudge
import io.github.luffy016.roottoreal.hooks.Nudges
import io.github.luffy016.roottoreal.hooks.snapshot
import io.github.luffy016.rtr.DayStatus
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
 *  - mission, evening (20:30, or 21:00 after "Remind me at 9 pm"), last (22:00): the reminder ladder from
 *    hooks.Nudges, at most 3 a day, each with "Start 5 min"; after a week away SWIGO stops, then offers a fresh start
 *  - evening on a done day: a boss-gate warning for tomorrow
 *  - weekly (Sunday 19:00): week report, plus the automatic backup to Downloads
 *  - wrapped (the 1st, 10:00): last month's recap
 */
object Reminders {
    const val CHANNEL = "mission"
    const val CHANNEL_STREAK = "streak"
    const val CHANNEL_REPORT = "report"
    const val CHANNEL_APPLY = "apply"
    private const val PREFS = "reminders"
    private val WEEKLY = LocalTime.of(19, 0)
    private const val NUDGE_ID = 1 // one at a time: a newer reminder replaces the older one

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("on", true)
    private fun minuteTime(m: Int): LocalTime = LocalTime.of(m / 60, m % 60)
    /** The first reminder: the picked time, else learned from when the first quest usually gets done. */
    fun time(ctx: Context): LocalTime = minuteTime(ReminderPrefs.morning(io.github.luffy016.roottoreal.hooks.Hooks.snapshot()?.habit))
    fun streakGuard(ctx: Context) = prefs(ctx).getBoolean("streakGuard", true)
    fun weekly(ctx: Context) = prefs(ctx).getBoolean("weekly", true)
    fun autoBackup(ctx: Context) = prefs(ctx).getBoolean("autoBackup", true)
    fun setFlag(ctx: Context, key: String, on: Boolean) { prefs(ctx).edit().putBoolean(key, on).apply(); schedule(ctx) }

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
        listOf("mission", "dayStart", "evening", "last", "weekly", "apply", "wrapped").forEach { am.cancel(intent(ctx, it)) }
        // shortcut: inexact 10-minute windows, no exact-alarm permission; add the "on-time reminders" opt-in later (09 §2.1).
        val w = 10 * 60_000L
        if (enabled(ctx)) am.setWindow(AlarmManager.RTC_WAKEUP, nextAt(time(ctx)), w, intent(ctx, "mission"))
        val ds = prefs(ctx).getInt("dayStart", 4 * 60)
        am.setWindow(AlarmManager.RTC, nextAt(LocalTime.of(ds / 60, ds % 60)), w, intent(ctx, "dayStart"))
        if (streakGuard(ctx)) {
            // Same date the snooze was saved under (the preview build runs its plan PREVIEW_DAYS ahead).
            val snoozed = ReminderPrefs.snoozedOn(LocalDate.now().plusDays(BuildConfig.PREVIEW_DAYS.toLong()).toString())
            am.setWindow(AlarmManager.RTC_WAKEUP, nextAt(minuteTime(if (snoozed) Nudges.SNOOZED else Nudges.EVENING)), w, intent(ctx, "evening"))
            am.setWindow(AlarmManager.RTC_WAKEUP, nextAt(minuteTime(Nudges.LAST_CALL)), w, intent(ctx, "last"))
        }
        val first = ZonedDateTime.now().withDayOfMonth(1).plusMonths(1).with(LocalTime.of(10, 0))
        am.setWindow(AlarmManager.RTC_WAKEUP, first.toInstant().toEpochMilli(), w, intent(ctx, "wrapped"))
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
    private fun post(ctx: Context, id: Int, channel: String, pose: Int, title: String, text: String, open: PendingIntent, vararg actions: Notification.Action) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        nm.notify(id, Notification.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_swigo)
            .setLargeIcon(BitmapFactory.decodeResource(ctx.resources, pose))
            .setContentTitle(title).setContentText(text.lineSequence().first()).setStyle(Notification.BigTextStyle().bigText(text))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open).setActions(*actions).build())
    }

    private fun action(ctx: Context, label: String, pi: PendingIntent) =
        Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_stat_swigo), label, pi).build()

    /** "Start 5 min" (straight into a sprint on the next quest) and, before 9 pm, "Remind me at 9 pm". */
    private fun nudgeActions(ctx: Context, kind: String): Array<Notification.Action> = listOfNotNull(
        action(ctx, "Start 5 min", open(ctx, "sprint")),
        if (kind != "last" && LocalTime.now() < LocalTime.of(21, 0)) action(ctx, "Remind me at 9 pm", PendingIntent.getBroadcast(ctx, "snooze".hashCode(),
            Intent(ctx, AlarmReceiver::class.java).putExtra("kind", "snooze"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) else null,
    ).toTypedArray()

    private fun poseOf(mood: String) = when (mood) {
        "shocked" -> R.drawable.swigo_shocked; "disappointed" -> R.drawable.swigo_disappointed; "comeback" -> R.drawable.swigo_comeback
        "sleepy" -> R.drawable.swigo_sleepy; "happy" -> R.drawable.swigo_happy; else -> R.drawable.swigo_curious
    }

    private fun postNudge(ctx: Context, n: Nudge, id: Int = NUDGE_ID) =
        post(ctx, id, if (n.kind == "mission") CHANNEL else CHANNEL_STREAK, poseOf(n.pose), n.title, n.body, open(ctx), *nudgeActions(ctx, n.kind))

    private fun once(ctx: Context, key: String, stamp: String): Boolean {
        if (prefs(ctx).getString(key, null) == stamp) return false
        prefs(ctx).edit().putString(key, stamp).apply(); return true
    }

    /**
     * A rung of the ladder: recomputes today from the database, then posts [kind] if today's plan still has it
     * (nothing done yet, not in quiet hours, SWIGO not gone quiet), once per day and at most [Nudges.MAX] a day.
     */
    suspend fun nudge(ctx: Context, kind: String): Boolean {
        val repo = (ctx.applicationContext as RtrApp).repo
        repo.active()?.let { repo.catchUp(it) }
        val a = repo.active() ?: return false
        val today = a.today()
        val n = ReminderPrefs.plan(repo.snapshot(a), today).firstOrNull { it.kind == kind } ?: return false
        val minute = LocalTime.now().let { it.hour * 60 + it.minute }
        val sent = prefs(ctx).getString("nudged", "")!!.split(',').filter { it.startsWith("$today:") }
        if (minute >= Nudges.QUIET_START || "$today:$kind" in sent || sent.size >= Nudges.MAX) return false
        prefs(ctx).edit().putString("nudged", (sent + "$today:$kind").joinToString(",")).apply()
        postNudge(ctx, n)
        return true
    }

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
     * Settings "Preview notifications": today's reminder ladder as if nothing were done yet, and the weekly report,
     * with real numbers, ignoring clock times and once-a-day rules. False when notifications are off or no plan runs.
     */
    suspend fun preview(ctx: Context): Boolean {
        if (!ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) return false
        val repo = (ctx.applicationContext as RtrApp).repo
        val a = repo.active() ?: return false
        val snap = repo.snapshot(a)
        if (snap.floor == null) return false
        Nudges.plan(snap.copy(done = false, stake = maxOf(snap.stake, 1)), 8 * 60, a.today()).forEachIndexed { i, n -> postNudge(ctx, n, listOf(1, 2, 6)[i]) }
        postReport(ctx, repo.weekReport(a))
        applyRun(ctx, force = true) // the next application reminders, if there's a tracker
        return true
    }

    /** Evening: the ladder's 20:30 rung, or on a done day a warning about tomorrow's boss gate. */
    private suspend fun evening(ctx: Context) {
        if (nudge(ctx, "evening")) return
        val repo = (ctx.applicationContext as RtrApp).repo
        val a = repo.active() ?: return
        val m = repo.mission(a)
        if (m.status !is DayStatus.Journey || m.items.none { it.done }) return
        val today = a.today()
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
        if (enabled(ctx) && LocalTime.now() >= time(ctx) && LocalTime.now() < LocalTime.NOON) nudge(ctx, "mission")
        schedule(ctx)
    }

    /** The 1st of the month: last month's Wrapped, if there was a plan running and that month has something in it. */
    private suspend fun wrapped(ctx: Context) {
        val repo = (ctx.applicationContext as RtrApp).repo
        if (repo.active() == null) return
        // The month the app opens when tapped (the plan's date, as in App.kt). A month of zeros isn't worth a notification.
        val last = LocalDate.parse(repo.logicalToday().toString()).minusMonths(1).toString().take(7)
        val active = repo.xpFlow().first().any { it.amount > 0 && it.logicalDate.startsWith(last) } ||
            io.github.luffy016.roottoreal.hooks.Hooks.state.value.kept.any { it.startsWith(last) }
        if (!active || !once(ctx, "wrapped", LocalDate.now().toString())) return
        val month = LocalDate.parse("$last-01").month.name.lowercase().replaceFirstChar { it.uppercase() }
        post(ctx, 7, CHANNEL_REPORT, R.drawable.swigo_celebrating, "Your $month, wrapped", "Quests, floors, your best day and longest streak. Ready to share.", open(ctx, "wrapped"))
    }

    suspend fun fire(ctx: Context, kind: String) {
        when (kind) {
            "mission", "last" -> nudge(ctx, kind)
            "evening" -> evening(ctx)
            "weekly" -> weeklyRun(ctx)
            "apply" -> applyRun(ctx)
            "wrapped" -> wrapped(ctx)
            "snooze" -> { // "Remind me at 9 pm": tonight's 20:30 rung moves to 21:00, and comes again if it already came
                ctx.getSystemService(NotificationManager::class.java).cancel(NUDGE_ID)
                val today = (ctx.applicationContext as RtrApp).repo.logicalToday().toString()
                val sent = prefs(ctx).getString("nudged", "")!!.split(',').filter { it != "$today:evening" }
                prefs(ctx).edit().putString("nudged", sent.joinToString(",")).apply()
                ReminderPrefs.snooze(today)
            }
        }
    }

}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { Reminders.fire(ctx, intent.getStringExtra("kind") ?: "dayStart"); TodayWidget.update(ctx); BoardWidget.update(ctx); HeatWidget.update(ctx) }
            finally { Reminders.schedule(ctx); done.finish() }
        }
    }
}

/** Alarms are cleared on reboot and drift on clock changes: re-arm and refresh (NOT-02). */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { Reminders.recover(ctx); TodayWidget.update(ctx); BoardWidget.update(ctx); HeatWidget.update(ctx); io.github.luffy016.roottoreal.focus.Focus.restore(ctx) } finally { done.finish() }
        }
    }
}
