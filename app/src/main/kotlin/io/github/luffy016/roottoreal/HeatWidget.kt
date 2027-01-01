package io.github.luffy016.roottoreal

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import io.github.luffy016.roottoreal.hooks.Hooks
import io.github.luffy016.roottoreal.hooks.heatLevels
import io.github.luffy016.roottoreal.hooks.xpByDay
import io.github.luffy016.roottoreal.ui.Looks
import io.github.luffy016.rtr.plusDays
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus

/**
 * The last 26 weeks on the home screen, one square a day, brighter = more done (same levels as the Log tab).
 * The grid is drawn as one picture; a tap opens the Log tab. Plain RemoteViews, like the other widgets.
 */
class HeatWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch { try { update(ctx) } finally { done.finish() } }
    }

    companion object {
        private const val WEEKS = 26

        fun refresh(ctx: Context) { CoroutineScope(Dispatchers.Default).launch { update(ctx) } }

        suspend fun update(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, HeatWidget::class.java))
            if (ids.isEmpty()) return
            mgr.updateAppWidget(ids, views(ctx))
        }

        /** The widget's views; also used by the preview build's widget gallery. */
        internal suspend fun views(ctx: Context): RemoteViews {
            Looks.load()
            val repo = (ctx.applicationContext as RtrApp).repo
            val today = repo.logicalToday()
            val levels = heatLevels(xpByDay(repo.xpFlow().first()), Hooks.state.value.kept)
            val start = today.minus(today.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY).minus((WEEKS - 1) * 7, DateTimeUnit.DAY)
            val active = levels.count { it.value > 0 && it.key >= start && it.key <= today }
            val l = Looks.look
            return RemoteViews(ctx.packageName, R.layout.heat_widget).apply {
                setTextViewText(R.id.title, if (active == 1) "1 active day in 6 months" else "$active active days in 6 months")
                if (android.os.Build.VERSION.SDK_INT >= 31) { // the widget wears the app's look, as TodayWidget does
                    setTextColor(R.id.title, l.ink.toArgb())
                    setColorStateList(R.id.root, "setBackgroundTintList", android.content.res.ColorStateList.valueOf(l.card.copy(alpha = 0.94f).toArgb()))
                }
                setImageViewBitmap(R.id.grid, grid(levels, start, today))
                setContentDescription(R.id.grid, "$active active days in the last 6 months")
                setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, 600,
                    Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("report", true),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
        }

        /** Monday on top, oldest week on the left; today's square is outlined. */
        private fun grid(levels: Map<LocalDate, Int>, start: LocalDate, today: LocalDate): Bitmap {
            val cell = 24f; val gap = 5f
            val bmp = Bitmap.createBitmap((WEEKS * (cell + gap) - gap).toInt(), (7 * (cell + gap) - gap).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val l = Looks.look
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = l.ink.toArgb() }
            val shades = listOf(l.border, l.highlight.copy(alpha = 0.3f), l.highlight.copy(alpha = 0.55f), l.highlight.copy(alpha = 0.8f), l.highlight)
            for (w in 0 until WEEKS) for (d in 0 until 7) {
                val date = start.plusDays(w * 7 + d)
                if (date > today) continue
                val r = RectF(w * (cell + gap), d * (cell + gap), w * (cell + gap) + cell, d * (cell + gap) + cell)
                fill.color = shades[(levels[date] ?: 0).coerceIn(0, 4)].toArgb()
                c.drawRoundRect(r, 5f, 5f, fill)
                if (date == today) c.drawRoundRect(r, 5f, 5f, ring)
            }
            return bmp
        }
    }
}
