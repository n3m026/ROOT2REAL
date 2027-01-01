package io.github.luffy016.roottoreal.focus

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import io.github.luffy016.roottoreal.MainActivity
import io.github.luffy016.roottoreal.Reminders
import io.github.luffy016.roottoreal.RtrApp
import io.github.luffy016.roottoreal.data.FocusSessionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class FocusMode { NORMAL, STRICT, IRON }

/**
 * The short-video players F*CK//DISTRACTIONS can close while the rest of the app keeps working, found by their view ids.
 * Ids change with app updates, so each feed lists the current and older ones (from other open-source blockers'
 * dumps); an id that no longer exists matches nothing. Ids seen outside the players (YouTube's reel_time_bar) stay out.
 */
enum class Feed(val key: String, val label: String, val packages: Set<String>, val ids: List<String>) {
    REELS("feed.reels", "Reels", setOf("com.instagram.android"),
        listOf("clips_viewer_view_pager", "clips_viewer_container", "clips_view_pager", "clips_viewer_fragment_container", "clips_viewer_pager")),
    SHORTS("feed.shorts", "Shorts", setOf("com.google.android.youtube", "app.revanced.android.youtube", "app.morphe.android.youtube"),
        listOf("reel_recycler", "reel_player_page_container", "reel_watch_player")),
}

/** What the accessibility service needs per event, kept in memory-cheap SharedPreferences (08-block-it §7, concurrency). */
data class ActiveFocus(val id: Long, val mode: FocusMode, val startAt: Long, val endAt: Long, val apps: Set<String>) {
    fun running(now: Long = System.currentTimeMillis()) = now < endAt
}

object Focus {
    private const val PREFS = "focus"
    const val IRON_COOLDOWN_MS = 3 * 60_000L

    internal fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Turning a protection off waits this long, so a weak moment passes. A commitment, not a lock: it does turn off. */
    const val COOL_OFF_MS = 3 * 60_000L

    /** On, or still on while a turn-off waits out [COOL_OFF_MS]. */
    fun guard(ctx: Context, key: String): Boolean {
        val p = prefs(ctx)
        if (!p.getBoolean(key, false)) return false
        val at = p.getLong("$key.offAt", 0)
        if (at != 0L && System.currentTimeMillis() >= at) { p.edit().putBoolean(key, false).remove("$key.offAt").apply(); return false }
        return true
    }

    /** When a waiting turn-off happens, or null. */
    fun offAt(ctx: Context, key: String): Long? = prefs(ctx).getLong("$key.offAt", 0).takeIf { it > 0 && guard(ctx, key) }

    /** On at once. Off only after [COOL_OFF_MS]; turning it on again meanwhile cancels the wait. */
    fun setGuard(ctx: Context, key: String, on: Boolean) {
        val p = prefs(ctx)
        if (on) p.edit().putBoolean(key, true).remove("$key.offAt").apply()
        else if (guard(ctx, key) && !p.contains("$key.offAt")) p.edit().putLong("$key.offAt", System.currentTimeMillis() + COOL_OFF_MS).apply()
    }

    /** Reels and Shorts blocks: always on once chosen, with or without a focus session. */
    fun blockedFeeds(ctx: Context) = Feed.entries.filter { guard(ctx, it.key) }

    fun active(ctx: Context): ActiveFocus? {
        val p = prefs(ctx)
        val id = p.getLong("id", 0); if (id == 0L) return null
        return ActiveFocus(id, FocusMode.valueOf(p.getString("mode", "NORMAL")!!), p.getLong("start", 0), p.getLong("end", 0), p.getStringSet("apps", emptySet())!!)
    }

    /** Counts one stopped distraction (a cover or a Reels/Shorts back-out) and returns today's count. */
    fun dodge(ctx: Context): Int {
        val p = prefs(ctx)
        val n = dodgesToday(ctx) + 1
        p.edit().putString("dodgeDay", java.time.LocalDate.now().toString()).putInt("dodgeToday", n).putInt("dodgeTotal", dodgesTotal(ctx) + 1).apply()
        return n
    }
    fun dodgesToday(ctx: Context): Int = prefs(ctx).let { if (it.getString("dodgeDay", null) == java.time.LocalDate.now().toString()) it.getInt("dodgeToday", 0) else 0 }
    fun dodgesTotal(ctx: Context): Int = prefs(ctx).getInt("dodgeTotal", 0)

    /** "Go home" on a cover pays [OUT_COINS], [OUT_PAID_PER_DAY] times a day: backing out is rewarded but can't be farmed. */
    const val OUT_COINS = 2
    private const val OUT_PAID_PER_DAY = 3
    fun outPays(ctx: Context): Boolean = prefs(ctx).let { it.getString("outDay", null) != java.time.LocalDate.now().toString() || it.getInt("outToday", 0) < OUT_PAID_PER_DAY }
    fun goneHome(ctx: Context): Boolean {
        if (!outPays(ctx)) return false
        val p = prefs(ctx); val today = java.time.LocalDate.now().toString()
        p.edit().putString("outDay", today).putInt("outToday", (if (p.getString("outDay", null) == today) p.getInt("outToday", 0) else 0) + 1).apply()
        io.github.luffy016.roottoreal.hooks.Hooks.update { it.copy(coins = it.coins + OUT_COINS) }
        return true
    }

    /** A completed session not celebrated yet: (id, minutes), taken once by the focus screen. */
    fun takeWon(ctx: Context): Pair<Long, Int>? {
        val p = prefs(ctx); val id = p.getLong("won", 0)
        if (id == 0L) return null
        p.edit().remove("won").apply()
        return id to p.getInt("wonMin", 0)
    }

    fun chosenApps(ctx: Context): Set<String> = prefs(ctx).getStringSet("chosen", emptySet())!!
    fun setChosenApps(ctx: Context, apps: Set<String>) = prefs(ctx).edit().putStringSet("chosen", apps).apply()

    /** "Earn your scroll": the chosen apps ask for a quest first, every day until one is done. Off unless turned on. */
    fun earn(ctx: Context) = guard(ctx, "earn")
    /** Strict: no "Open anyway" on the earn screen. */
    fun earnStrict(ctx: Context) = guard(ctx, "earnStrict")

    fun serviceEnabled(ctx: Context): Boolean {
        val me = ComponentName(ctx, BlockItService::class.java)
        val on = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        // Entries may be stored in short (pkg/.Cls) or full (pkg/pkg.Cls) form: compare parsed components.
        return on.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** Never blockable: this app, phone/emergency, SMS, settings, system UI, launchers, keyboards (08 §5). */
    fun protectedPackages(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val launchers = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }
        val imes = ctx.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }
        return (launchers + imes + listOfNotNull(
            ctx.packageName, "com.android.systemui", "com.android.settings", "com.android.phone", "com.android.emergency",
            "com.android.server.telecom", "com.google.android.dialer", "com.android.dialer",
            ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            Telephony.Sms.getDefaultSmsPackage(ctx),
        )).toSet()
    }

    /** Launchable apps only, via the <queries> launcher intent (no QUERY_ALL_PACKAGES). */
    fun pickableApps(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val prot = protectedPackages(ctx)
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first !in prot }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }

    suspend fun start(ctx: Context, minutes: Int, mode: FocusMode, apps: Set<String>) {
        val repo = (ctx.applicationContext as RtrApp).repo
        val now = System.currentTimeMillis(); val end = now + minutes * 60_000L
        val clean = apps - protectedPackages(ctx)
        val id = repo.startFocus(FocusSessionEntity(mode = mode.name, plannedMin = minutes, startedAt = now, plannedEndAt = end, apps = clean.joinToString(","), logicalDate = repo.logicalToday().toString()))
        prefs(ctx).edit().putLong("id", id).putString("mode", mode.name).putLong("start", now).putLong("end", end).putStringSet("apps", clean).remove("coolStart").apply()
        endAlarm(ctx, end)
        ongoing(ctx, end, clean.size)
        io.github.luffy016.roottoreal.TodayWidget.update(ctx) // SWIGO turns focused
    }

    /** Iron mode: the cooling-off clock for an emergency exit. */
    fun coolStart(ctx: Context): Long = prefs(ctx).getLong("coolStart", 0)
    fun beginCooldown(ctx: Context) = prefs(ctx).edit().putLong("coolStart", System.currentTimeMillis()).apply()
    fun cancelCooldown(ctx: Context) = prefs(ctx).edit().remove("coolStart").apply()

    /** Ends the active session. Completed only when the planned end was reached; early ends earn no XP. */
    suspend fun finish(ctx: Context, reason: String? = null) {
        val a = active(ctx) ?: return
        val now = System.currentTimeMillis()
        val completed = now >= a.endAt
        if (!completed && reason == null) return
        val minutes = ((a.endAt - a.startAt) / 60_000).toInt()
        val e = prefs(ctx).edit().remove("id").remove("coolStart")
        if (completed) e.putLong("won", a.id).putInt("wonMin", minutes) // the focus screen celebrates it once
        e.apply()
        val repo = (ctx.applicationContext as RtrApp).repo
        repo.endFocus(a.id, minOf(now, a.endAt), if (completed) "completed" else reason!!, minutes, completed)
        io.github.luffy016.roottoreal.TodayWidget.update(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.cancel(NOTIF_ONGOING)
        if (completed && nm.areNotificationsEnabled()) nm.notify(NOTIF_DONE, Notification.Builder(ctx, Reminders.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("$minutes min locked in")
            .setContentText("Session complete. Tap for your recap.").setAutoCancel(true)
            .setContentIntent(openApp(ctx)).build())
        ctx.getSystemService(AlarmManager::class.java).cancel(endIntent(ctx))
    }

    private const val NOTIF_ONGOING = 10
    private const val NOTIF_DONE = 11
    /** Opens the focus screen (the running timer, or the win). Code 4: code 0 is the reminders' plain "open app". */
    private fun openApp(ctx: Context) = PendingIntent.getActivity(ctx, 4, Intent(ctx, MainActivity::class.java).putExtra("focus", true)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), // delivered to a running app too, like the widget's intents
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun endIntent(ctx: Context) = PendingIntent.getBroadcast(ctx, 3, Intent(ctx, FocusEndReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** The end alarm only posts "complete"; blocking itself stops exactly at endAt in the service (08 §4.2). */
    fun endAlarm(ctx: Context, end: Long) =
        ctx.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC_WAKEUP, end, 60_000L, endIntent(ctx))

    private fun ongoing(ctx: Context, end: Long, apps: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        nm.notify(NOTIF_ONGOING, Notification.Builder(ctx, Reminders.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("F*CK//DISTRACTIONS · locked in")
            .setContentText(if (apps == 1) "1 app blocked" else "$apps apps blocked").setUsesChronometer(true).setChronometerCountDown(true).setWhen(end)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(openApp(ctx)).build())
    }

    /** After reboot: re-arm the end alarm if a session is still running. */
    fun restore(ctx: Context) { active(ctx)?.let { if (it.running()) { endAlarm(ctx, it.endAt); ongoing(ctx, it.endAt, it.apps.size) } } }
}

class FocusEndReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch { try { Focus.finish(ctx) } finally { done.finish() } }
    }
}
