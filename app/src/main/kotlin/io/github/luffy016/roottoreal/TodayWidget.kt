package io.github.luffy016.roottoreal

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import androidx.compose.ui.graphics.toArgb
import io.github.luffy016.roottoreal.ui.Looks
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.graphics.Typeface
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import io.github.luffy016.roottoreal.data.streakRecords
import io.github.luffy016.roottoreal.widget.Clips
import io.github.luffy016.roottoreal.widget.Swigo
import io.github.luffy016.roottoreal.widget.WidgetData
import io.github.luffy016.roottoreal.widget.WidgetLoader
import io.github.luffy016.roottoreal.widget.tickable
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.TaskState
import io.github.luffy016.rtr.Xp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * SWIGO home-screen widget (widget/ANDROID_HANDOFF.md): 2x2, 4x2, 4x3 and 4x4 layouts from one provider.
 * Kept under the old class name so a widget already on the home screen keeps working.
 *
 * Plain RemoteViews, not Glance: Glance runs every update as a WorkManager job, and OEM battery managers
 * (OnePlus "Hans") froze and delayed those, so taps reacted seconds late. Here a tap is a broadcast handled
 * at once and the update is a direct AppWidgetManager call.
 * SWIGO itself is a 16-frame ViewFlipper loop the launcher plays (Clips.kt); frames are drawable resources, not bitmaps.
 */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = async { render(ctx) }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) = async { render(ctx) }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOUCH -> async { react(ctx, Swigo.touch(intent.getStringExtra(EXTRA_ZONE) ?: "head")) }
            ACTION_TOGGLE -> async { react(ctx, toggle(ctx, intent.getStringExtra(EXTRA_KEY))) }
            else -> super.onReceive(ctx, intent)
        }
    }

    private fun async(block: suspend () -> Unit) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch { try { block() } finally { done.finish() } }
    }

    companion object {
        private const val ACTION_TOUCH = "io.github.luffy016.roottoreal.widget.TOUCH"
        private const val ACTION_TOGGLE = "io.github.luffy016.roottoreal.widget.TOGGLE"
        private const val EXTRA_ZONE = "zone"
        private const val EXTRA_KEY = "key"

        fun refresh(ctx: Context) { CoroutineScope(Dispatchers.Default).launch { update(ctx) } }
        suspend fun update(ctx: Context) = render(ctx)

        private fun ids(ctx: Context) = AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, TodayWidget::class.java))

        /** The automatic mood changes with the clock (6 pm, 9 pm, 11 pm, 5 am); one inexact alarm per change, no polling. */
        private fun scheduleMoodChange(ctx: Context, at: Long?) {
            val ids = ids(ctx)
            val pi = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, TodayWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val am = ctx.getSystemService(AlarmManager::class.java)
            if (at == null || ids.isEmpty()) am.cancel(pi) else am.set(AlarmManager.RTC, at, pi)
        }

        private suspend fun render(ctx: Context) {
            val ids = ids(ctx); if (ids.isEmpty()) return
            Looks.load()
            val d = WidgetLoader.load(ctx)
            scheduleMoodChange(ctx, d.nextMoodChange)
            val mgr = AppWidgetManager.getInstance(ctx)
            if (Build.VERSION.SDK_INT >= 31) {
                // The launcher picks the biggest layout that fits each widget's size.
                val views = RemoteViews(mapOf(SizeF(110f, 110f) to small(ctx, d), SizeF(250f, 110f) to medium(ctx, d),
                    SizeF(250f, 250f) to tall(ctx, d), SizeF(250f, 380f) to large(ctx, d)))
                mgr.updateAppWidget(ids, views)
            } else ids.forEach { id ->
                val o = mgr.getAppWidgetOptions(id)
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH); val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                mgr.updateAppWidget(id, when { w >= 250 && h >= 380 -> large(ctx, d); w >= 250 && h >= 250 -> tall(ctx, d); w >= 250 -> medium(ctx, d); else -> small(ctx, d) })
            }
        }

        /** All four layouts for the preview build's widget gallery (visual QA without touching the home screen). */
        internal suspend fun previews(ctx: Context): List<Pair<String, RemoteViews>> = WidgetLoader.load(ctx).let { d ->
            listOf("2x2" to small(ctx, d), "4x2" to medium(ctx, d), "4x3" to tall(ctx, d), "4x4" to large(ctx, d))
        }

        // ---- intents ----
        private fun open(ctx: Context, code: Int, extras: Intent.() -> Unit = {}) = PendingIntent.getActivity(ctx, code,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply(extras),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun broadcast(ctx: Context, code: Int, action: String, extras: Intent.() -> Unit) = PendingIntent.getBroadcast(ctx, code,
            Intent(ctx, TodayWidget::class.java).setAction(action).apply(extras), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        // ---- shared parts ----
        private fun base(ctx: Context, layout: Int, d: WidgetData): RemoteViews = RemoteViews(ctx.packageName, layout).apply {
            setOnClickPendingIntent(R.id.root, open(ctx, 0))
            setTextViewText(R.id.bubble, d.bubble)
            // SWIGO: the clip plus its three touch zones.
            val swigo = Clips.views(ctx, d.clip, "SWIGO, ${d.mood.label}")
            listOf(R.id.z_head to "head", R.id.z_pendant to "pendant", R.id.z_tail to "tail").forEachIndexed { i, (id, zone) ->
                swigo.setOnClickPendingIntent(id, broadcast(ctx, 100 + i, ACTION_TOUCH) { putExtra(EXTRA_ZONE, zone) })
            }
            removeAllViews(R.id.swigo_slot); addView(R.id.swigo_slot, swigo)
            paint(ctx)
        }

        /** Android 12+ can tint widget views without losing their rounded shapes, so the widget wears the app's look. */
        private val themed get() = Build.VERSION.SDK_INT >= 31
        private fun ink(ctx: Context) = if (themed) look().ink.toArgb() else ctx.getColor(R.color.swigo_ink)
        private fun muted(ctx: Context) = if (themed) look().muted.toArgb() else ctx.getColor(R.color.swigo_muted)
        private fun boss(ctx: Context) = if (themed) look().boss.toArgb() else ctx.getColor(R.color.swigo_crimson)

        /** The app's look, or the widget skin bought in the shop (background, ink, accent). */
        private fun look(): io.github.luffy016.roottoreal.ui.Look = Looks.look.let { l ->
            val skin = io.github.luffy016.roottoreal.hooks.skinColors(io.github.luffy016.roottoreal.hooks.Hooks.state.value.skin)
            if (skin.size < 3) l else l.copy(bg = skin[0], card = skin[0], raised = skin[1].copy(alpha = 0.08f), border = skin[1].copy(alpha = 0.16f),
                ink = skin[1], muted = skin[1].copy(alpha = 0.66f), highlight = skin[2], onHighlight = skin[0])
        }

        private fun RemoteViews.paint(ctx: Context) {
            if (!themed) return // older Android keeps SWIGO's own colours (light/dark from the system)
            val l = look()
            fun csl(c: androidx.compose.ui.graphics.Color) = ColorStateList.valueOf(c.toArgb())
            fun tint(id: Int, c: androidx.compose.ui.graphics.Color) = setColorStateList(id, "setBackgroundTintList", csl(c))
            // Views missing from a layout are skipped by RemoteViews, so one painter serves all four sizes.
            tint(R.id.root, l.card.copy(alpha = 0.94f))
            tint(R.id.bubble, l.ink); setTextColor(R.id.bubble, l.bg.toArgb()); setInt(R.id.tail, "setColorFilter", l.ink.toArgb())
            listOf(R.id.day, R.id.count, R.id.xp, R.id.countdown).forEach { setTextColor(it, l.ink.toArgb()) }
            listOf(R.id.l_day, R.id.pct, R.id.l_xp, R.id.l_journey, R.id.l_missions, R.id.next, R.id.milestone).forEach { setTextColor(it, l.muted.toArgb()) }
            listOf(R.id.level, R.id.streak_lit).forEach { tint(it, l.highlight.copy(alpha = 0.16f)); setTextColor(it, l.highlight.toArgb()) }
            tint(R.id.streak_dim, l.raised); setTextColor(R.id.streak_dim, l.muted.toArgb())
            listOf(R.id.day_bar, R.id.xp_bar).forEach {
                setColorStateList(it, "setProgressTintList", csl(l.highlight)); setColorStateList(it, "setProgressBackgroundTintList", csl(l.border))
            }
            listOf(R.id.m0, R.id.m1, R.id.m2, R.id.m3, R.id.m4).forEach { tint(it, l.raised) }
            listOf(R.id.m0_check, R.id.m1_check, R.id.m2_check, R.id.m3_check, R.id.m4_check).forEach { setInt(it, "setColorFilter", l.highlight.toArgb()) }
            listOf(R.id.a_session, R.id.a_complete).forEach { tint(it, l.highlight); setTextColor(it, l.onHighlight.toArgb()) }
        }

        /** Grey until today's first quest is done, as in the app; after 8 pm an hourglass shows the streak is running out. */
        private fun RemoteViews.streak(text: String, d: WidgetData, ends: Boolean = false) {
            val lit = d.streakLit
            setTextViewText(R.id.streak_lit, text); setTextViewText(R.id.streak_dim, if (d.streakEnds == null) text else "\u2009" + text + if (ends) " · ${d.streakEnds}" else "")
            setTextViewCompoundDrawablesRelative(R.id.streak_dim, if (d.streakEnds == null) 0 else R.drawable.swigo_hourglass, 0, 0, 0)
            setViewVisibility(R.id.streak_lit, if (lit) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.streak_dim, if (lit) View.GONE else View.VISIBLE)
        }

        private fun RemoteViews.header(d: WidgetData) {
            // Where you are in the world: day and castle.
            setTextViewText(R.id.day, d.dayLabel + (d.stage?.let { "  ·  $it" } ?: "")); setTextViewText(R.id.level, "LV ${d.level}")
            streak("${d.streak} day streak", d, ends = true)
        }

        private val ROWS = listOf(
            Triple(R.id.m0, R.id.m0_box, R.id.m0_check) to R.id.m0_title, Triple(R.id.m1, R.id.m1_box, R.id.m1_check) to R.id.m1_title,
            Triple(R.id.m2, R.id.m2_box, R.id.m2_check) to R.id.m2_title, Triple(R.id.m3, R.id.m3_box, R.id.m3_check) to R.id.m3_title,
            Triple(R.id.m4, R.id.m4_box, R.id.m4_check) to R.id.m4_title,
        )

        /** Box ticks or unticks the quest; the title opens it in the app. */
        private fun RemoteViews.missions(ctx: Context, d: WidgetData, rows: Int) {
            // Gate days: the list is the boss.
            setTextViewText(R.id.l_missions, if (d.boss) "Boss gate " else "Missions ")
            setTextColor(R.id.l_missions, if (d.boss) boss(ctx) else muted(ctx))
            val next = d.missions.firstOrNull { !it.done }?.key
            ROWS.take(rows).forEachIndexed { i, (ids, title) ->
                val (row, box, check) = ids
                val m = d.missions.getOrNull(i)
                setViewVisibility(row, if (m == null) View.GONE else View.VISIBLE)
                if (m == null) return@forEachIndexed
                setImageViewResource(check, if (m.done) R.drawable.swigo_box_on else R.drawable.swigo_box_off)
                // Done: struck through. Next to do: bold, so the next encounter stands out.
                setTextViewText(title, SpannableString(m.title).apply {
                    if (m.done) setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (m.key == next) setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                })
                setTextColor(title, if (m.done) muted(ctx) else ink(ctx))
                setContentDescription(box, (if (m.done) "Untick " else "Tick ") + m.title)
                val openQuest = open(ctx, 300 + i) { putExtra("quest", m.key) }
                setOnClickPendingIntent(box, if (m.toggleable) broadcast(ctx, 200 + i, ACTION_TOGGLE) { putExtra(EXTRA_KEY, m.key) } else openQuest)
                setOnClickPendingIntent(title, openQuest)
            }
        }

        // ---- layouts ----
        private fun small(ctx: Context, d: WidgetData) = base(ctx, R.layout.swigo_small, d).apply { streak("${d.streak}", d) }

        private fun medium(ctx: Context, d: WidgetData) = base(ctx, R.layout.swigo_medium, d).apply {
            setTextViewText(R.id.day, d.dayLabel); setTextViewText(R.id.pct, d.dayPctLabel)
            setProgressBar(R.id.day_bar, 100, d.dayPct, false)
            setTextViewText(R.id.count, "${d.done} / ${d.count}"); setTextViewText(R.id.xp, io.github.luffy016.roottoreal.ui.grouped(d.xp))
            streak("${d.streak}", d)
            setTextViewText(R.id.next, "NEXT: ${d.next}")
        }

        private fun tall(ctx: Context, d: WidgetData) = base(ctx, R.layout.swigo_tall, d).apply {
            header(d)
            setTextViewText(R.id.count, "${d.done} / ${d.count}"); setTextViewText(R.id.pct, d.dayPctLabel)
            setProgressBar(R.id.day_bar, 100, d.dayPct, false)
            missions(ctx, d, 3)
        }

        private fun large(ctx: Context, d: WidgetData) = base(ctx, R.layout.swigo_large, d).apply {
            header(d)
            setTextViewText(R.id.pct, d.dayPctLabel)
            setProgressBar(R.id.day_bar, 100, d.dayPct, false)
            setTextViewText(R.id.count, "${d.done} / ${d.count}"); setTextViewText(R.id.xp, "${io.github.luffy016.roottoreal.ui.grouped(d.levelXp)} / ${io.github.luffy016.roottoreal.ui.grouped(d.levelSpan)}")
            setProgressBar(R.id.xp_bar, maxOf(1, d.levelSpan), d.levelXp, false)
            missions(ctx, d, 5)
            setTextViewText(R.id.milestone, d.milestone.orEmpty())
            setViewVisibility(R.id.countdown_row, if (d.milestone == null) View.GONE else View.VISIBLE)
            setTextViewText(R.id.countdown, d.milestoneIn.orEmpty())
            setOnClickPendingIntent(R.id.a_session, open(ctx, 401) { putExtra("focus", true) })
            setOnClickPendingIntent(R.id.a_complete, broadcast(ctx, 400, ACTION_TOGGLE) {})
        }

        /** Shows the reaction now and reverts after [ms]; if the process dies first, the next update ignores the expired reaction. */
        private suspend fun react(ctx: Context, ms: Long) {
            render(ctx)
            delay(ms)
            render(ctx)
        }

        /**
         * Ticks a quest with its normal XP (celebration; the first tick of the day announces the saved streak),
         * or unticks a done one (XP taken back). Without a key: ticks the next quest that can be ticked by hand.
         */
        private suspend fun toggle(ctx: Context, key: String?): Long {
            val repo = (ctx.applicationContext as RtrApp).repo
            // shortcut: not under the app's write mutex; Room transactions keep each write whole and the app re-reads on resume.
            repo.catchUp(repo.active() ?: return 0)
            val a = repo.active()!!
            val items = repo.mission(a).items
            val checked = repo.checked(a.enrollment.id)
            val item = if (key != null) items.firstOrNull { it.instanceKey == key } else items.firstOrNull { tickable(it, checked[it.instanceKey].orEmpty()) }
            val firstToday = items.none { it.done }
            return when {
                item == null && items.none { !it.done && it.state != TaskState.SKIPPED } -> {
                    Swigo.setTemp("celebrate", Swigo.ALL_DONE, Swigo.CELEBRATE_MS); Swigo.CELEBRATE_MS
                }
                item != null && item.done -> {
                    repo.setState(a, item, TaskState.AVAILABLE)
                    Swigo.setTemp("undo", Swigo.UNDO, 2000); 2000L
                }
                item == null || !tickable(item, checked[item.instanceKey].orEmpty()) -> {
                    Swigo.setTemp("curious", Swigo.OPEN_APP, 1800); 1800L
                }
                else -> {
                    repo.setState(a, item, TaskState.COMPLETED)
                    if (firstToday) {
                        val streak = Streaks.current(a.streakRecords(repo.daysFlow(a.enrollment.id).first(), true), a.settings.streak.freezes)
                        Swigo.setTemp("celebrate", Swigo.STREAK, 3200, mapOf("s" to "$streak")); 3200L
                    } else {
                        Swigo.setTemp("celebrate", Swigo.QUEST_DONE, Swigo.CELEBRATE_MS, mapOf("xp" to "+${Xp.forTask(item.task, a.settings.scoring)} XP"))
                        Swigo.CELEBRATE_MS
                    }
                }
            }
        }
    }
}
