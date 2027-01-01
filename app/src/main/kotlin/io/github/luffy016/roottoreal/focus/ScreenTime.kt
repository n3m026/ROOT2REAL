package io.github.luffy016.roottoreal.focus

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One usage event, as much as screen time needs (UsageEvents.Event minus the Android class, so the counting is testable). */
class UseEvent(val type: Int, val pkg: String, val cls: String, val at: Long)

/** A stretch of time: foreground ms per app, unlocks, and whether Android had any record of it at all. */
class Use(val perApp: Map<String, Long>, val unlocks: Int, val seen: Boolean) {
    val total get() = perApp.values.sum()
}

/**
 * Screen time from Android's own usage records (Usage access), read on the phone; only day totals are kept.
 * The "before" line is the user's screen time before ROOT//TO//REAL; every day under it pays coins,
 * and the hours won back add up to milestones.
 */
object ScreenTime {
    // UsageEvents.Event types: ACTIVITY_RESUMED, ACTIVITY_PAUSED, SCREEN_NON_INTERACTIVE (API 28), KEYGUARD_HIDDEN (API 28).
    const val RESUMED = 1
    const val PAUSED = 2
    const val SCREEN_OFF = 16
    const val UNLOCKED = 18
    const val SHUTDOWN = 26
    const val STARTUP = 27

    /** A day under the old average pays this once. */
    const val UNDER_COINS = 5
    /** Each milestone of hours won back pays this once. */
    const val MILESTONE_COINS = 20
    /** Hours won back that earn a celebration. */
    val MILESTONES = listOf(1, 5, 10, 24, 50, 100, 250)

    /**
     * Foreground time per app in [from, to): an app counts while any of its activities is resumed, and the screen
     * going off ends everything. Events must be in time order; ones before [from] only open sessions.
     */
    fun fold(events: Sequence<UseEvent>, from: Long, to: Long, skip: Set<String>): Use {
        val open = HashMap<String, Pair<Long, MutableSet<String>>>()
        val total = HashMap<String, Long>()
        var unlocks = 0
        var seen = false
        fun close(pkg: String, t: Long) {
            val start = open.remove(pkg)?.first ?: return
            val a = maxOf(start, from); val b = minOf(t, to)
            if (b > a && pkg !in skip) total[pkg] = (total[pkg] ?: 0L) + (b - a)
        }
        for (e in events) {
            if (e.at >= to) break
            if (e.at >= from) seen = true
            when (e.type) {
                RESUMED -> open.getOrPut(e.pkg) { e.at to HashSet() }.second += e.cls
                PAUSED -> open[e.pkg]?.second?.let { classes -> classes -= e.cls; if (classes.isEmpty()) close(e.pkg, e.at) }
                SCREEN_OFF, SHUTDOWN -> open.keys.toList().forEach { close(it, e.at) }
                STARTUP -> open.clear() // the phone died without a screen-off: when is unknown, so that time isn't counted
                UNLOCKED -> if (e.at >= from) unlocks++
            }
        }
        open.keys.toList().forEach { close(it, to) }
        return Use(total, unlocks, seen)
    }

    fun granted(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
            else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT) ctx.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
            else mode == AppOpsManager.MODE_ALLOWED
    }

    /** Android's Usage access page: this app's own switch where the phone supports it, else the list. */
    fun openSettings(ctx: Context) {
        val list = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(Intent(list).setData(Uri.fromParts("package", ctx.packageName, null))) }
            .onFailure { runCatching { ctx.startActivity(list) } }
    }

    private val zone get() = ZoneId.systemDefault()
    private fun start(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("screen", Context.MODE_PRIVATE)

    /** Home screens, the system bars and this app (release and preview): time in them isn't screen time to win back. */
    private fun skip(ctx: Context): Set<String> {
        val me = ctx.packageName.removeSuffix(".preview").removeSuffix(".fresh")
        return ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }.toSet() + setOf(me, "$me.preview", "$me.fresh", "com.android.systemui", "android")
    }

    /** One day, live (today runs up to now). */
    fun day(ctx: Context, d: LocalDate, skip: Set<String> = skip(ctx)): Use {
        val from = start(d); val to = minOf(start(d.plusDays(1)), System.currentTimeMillis())
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val ev = usm.queryEvents(from - 3 * 3_600_000L, to) // a little earlier, to catch an app already open at midnight
        val e = UsageEvents.Event()
        val seq = sequence { while (ev.hasNextEvent()) { ev.getNextEvent(e); yield(UseEvent(e.eventType, e.packageName, e.className.orEmpty(), e.timeStamp)) } }
        return fold(seq, from, to, skip)
    }

    /** A finished day's total in ms, or null if Android kept no record. Kept once read: Android forgets details after about a week. */
    fun total(ctx: Context, d: LocalDate, skip: Set<String> = skip(ctx)): Long? {
        val p = prefs(ctx); val key = "d$d"
        if (p.contains(key)) return p.getLong(key, -1).takeIf { it >= 0 }
        val u = day(ctx, d, skip)
        val ms = if (u.seen) u.total else -1
        if (d < LocalDate.now()) p.edit().putLong(key, ms).apply()
        return ms.takeIf { it >= 0 }
    }

    /** The line to beat: average ms a day, what it's called, and the first day that counts against it. */
    class Baseline(val msPerDay: Long, val label: String, val from: LocalDate)

    /** Fixed the first time it can be worked out, so the line doesn't move as the user improves. */
    @Synchronized fun baseline(ctx: Context): Baseline? {
        val p = prefs(ctx)
        p.getString("baseFrom", null)?.let { return Baseline(p.getLong("baseMs", 0), p.getString("baseLabel", "").orEmpty(), LocalDate.parse(it)) }
        if (!granted(ctx)) return null
        val installed = ctx.packageManager.getPackageInfo(ctx.packageName, 0).firstInstallTime
        val installDay = Instant.ofEpochMilli(installed).atZone(zone).toLocalDate()
        val skip = skip(ctx)
        val before = (1..7L).mapNotNull { total(ctx, installDay.minusDays(it), skip) }
        val b = when {
            before.size >= 3 -> Baseline(before.average().toLong(), "Before ROOT//TO//REAL", installDay.plusDays(1))
            else -> monthly(ctx, installed, skip)?.let { Baseline(it, "Before ROOT//TO//REAL", installDay.plusDays(1)) }
                ?: (1..7L).mapNotNull { total(ctx, LocalDate.now().minusDays(it), skip) }.takeIf { it.isNotEmpty() }
                    ?.let { Baseline(it.average().toLong(), "The week before you turned this on", LocalDate.now()) }
        } ?: return null
        p.edit().putLong("baseMs", b.msPerDay).putString("baseLabel", b.label).putString("baseFrom", b.from.toString()).apply()
        return b
    }

    /** Average ms a day from Android's monthly totals (kept about six months) for months that ended before the install. */
    private fun monthly(ctx: Context, installed: Long, skip: Set<String>): Long? {
        val stats = ctx.getSystemService(UsageStatsManager::class.java)
            .queryUsageStats(UsageStatsManager.INTERVAL_MONTHLY, installed - 200L * 86_400_000, installed)
            .filter { it.lastTimeStamp <= installed && it.packageName !in skip }
        val perDay = stats.groupBy { it.firstTimeStamp }.values.mapNotNull { month ->
            val days = (month.maxOf { it.lastTimeStamp } - month.first().firstTimeStamp) / 86_400_000.0
            if (days < 7) null else month.sumOf { it.totalTimeInForeground } / days
        }
        return perDay.takeIf { it.isNotEmpty() }?.average()?.toLong()
    }

    /** Finished days since the line was set (the last 400 at most), oldest first: (day, ms). Days Android kept no record of are left out. */
    fun since(ctx: Context, b: Baseline): List<Pair<LocalDate, Long>> {
        val y = LocalDate.now().minusDays(1); val skip = skip(ctx)
        return generateSequence(maxOf(b.from, y.minusDays(399))) { it.plusDays(1) }.takeWhile { it <= y }
            .mapNotNull { d -> total(ctx, d, skip)?.let { d to it } }.toList()
    }

    /** Net time won back: the line minus each day, summed, so a bad day takes back what a good one gave. */
    fun wonBack(days: List<Pair<LocalDate, Long>>, line: Long) = days.sumOf { line - it.second }

    /** Days in a row under the line, counting back from the latest. */
    fun streak(days: List<Pair<LocalDate, Long>>, line: Long) = days.asReversed().takeWhile { it.second < line }.size

    /** Yesterday under the line pays [UNDER_COINS], once. Returns (minutes under, paid now) for yesterday, or null. */
    @Synchronized fun settle(ctx: Context, b: Baseline): Pair<Long, Boolean>? {
        val p = prefs(ctx); val y = LocalDate.now().minusDays(1)
        if (y < b.from) return null
        if (p.getString("paid", null) == y.toString()) return p.getLong("paidUnder", 0).takeIf { it > 0 }?.let { it to false }
        val ms = total(ctx, y) ?: return null
        val under = (b.msPerDay - ms) / 60_000
        p.edit().putString("paid", y.toString()).putLong("paidUnder", under).apply()
        if (under <= 0) return null
        io.github.luffy016.roottoreal.hooks.Hooks.update { it.copy(coins = it.coins + UNDER_COINS) }
        return under to true
    }

    /** The highest milestone not celebrated yet, if the hours won back passed it; taken once, and it pays [MILESTONE_COINS]. */
    @Synchronized fun takeMilestone(ctx: Context, wonBackMs: Long): Int? {
        val p = prefs(ctx); val hours = wonBackMs / 3_600_000
        val reached = MILESTONES.lastOrNull { hours >= it } ?: return null
        if (reached <= p.getInt("milestone", 0)) return null
        p.edit().putInt("milestone", reached).apply()
        io.github.luffy016.roottoreal.hooks.Hooks.update { it.copy(coins = it.coins + MILESTONE_COINS) }
        return reached
    }

    /** The last milestone celebrated (0 if none), for the progress bar. */
    fun lastMilestone(ctx: Context) = prefs(ctx).getInt("milestone", 0)
}
