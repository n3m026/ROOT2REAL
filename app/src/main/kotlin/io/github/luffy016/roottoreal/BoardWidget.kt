package io.github.luffy016.roottoreal

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.graphics.Typeface
import io.github.luffy016.roottoreal.vision.BoardCard
import io.github.luffy016.roottoreal.vision.boardCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The vision board on the home screen: the first dream's photo edge to edge, the dream in big letters, the days
 * to go and the why. A tap opens the vision board. Plain RemoteViews, like SWIGO's widget (TodayWidget.kt).
 */
class BoardWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch { try { update(ctx) } finally { done.finish() } }
    }

    companion object {
        fun refresh(ctx: Context) { CoroutineScope(Dispatchers.Default).launch { update(ctx) } }

        suspend fun update(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, BoardWidget::class.java))
            if (ids.isEmpty()) return
            mgr.updateAppWidget(ids, views(ctx, boardCard()))
        }

        /** [c] null: the board is empty, and the widget asks for a first dream. */
        private fun views(ctx: Context, c: BoardCard?) = RemoteViews(ctx.packageName, R.layout.board_widget).apply {
            c?.photo?.let(::decode)?.let { setImageViewBitmap(R.id.photo, it) }
            val title = c?.title ?: "Add a dream"
            val days = io.github.luffy016.roottoreal.vision.countdown(c?.days)
            val why = c?.why.orEmpty()
            listOf(R.id.place_text, R.id.days_text).forEach { setViewVisibility(it, View.GONE) }
            setImageViewBitmap(R.id.place, hud(ctx, title.uppercase(), 24f, 0xFFFFFFFF.toInt())); setViewVisibility(R.id.place, View.VISIBLE)
            if (days != null) { setImageViewBitmap(R.id.days, hud(ctx, days, 14f, 0xFFFFD58A.toInt())); setViewVisibility(R.id.days, View.VISIBLE) }
            setTextViewText(R.id.why, "“$why”"); setViewVisibility(R.id.why, if (why.isBlank()) View.GONE else View.VISIBLE)
            setContentDescription(R.id.root, listOfNotNull("Vision board: $title", days?.lowercase()).joinToString(", "))
            setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, 500,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("board", true),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        /** A line in the board's bold display font, as a picture: launchers don't load an app's fonts in its widgets. */
        private fun hud(ctx: Context, text: String, sp: Float, color: Int): Bitmap {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(ctx.resources.getFont(R.font.oxanium), Typeface.BOLD); textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, ctx.resources.displayMetrics)
                this.color = color; letterSpacing = 0.06f; setShadowLayer(textSize / 5, 0f, 0f, 0x99000000.toInt())
            }
            val fm = paint.fontMetrics
            val pad = paint.textSize / 4
            return Bitmap.createBitmap((paint.measureText(text) + 2 * pad).toInt().coerceAtLeast(1), (fm.descent - fm.ascent + 2 * pad).toInt(), Bitmap.Config.ARGB_8888)
                .also { Canvas(it).drawText(text, pad, pad - fm.ascent, paint) }
        }

        /** At most 800 px wide: a widget's pictures are sent to the launcher, which refuses big ones. */
        private fun decode(bytes: ByteArray): Bitmap? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var s = 1
            while (o.outWidth / (s * 2) >= 800) s *= 2
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
        }
    }
}
