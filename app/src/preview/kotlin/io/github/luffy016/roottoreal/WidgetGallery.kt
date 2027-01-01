package io.github.luffy016.roottoreal

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Preview build only: inflates every widget layout at typical home-screen sizes, so the widget can be reviewed
 * without placing it. Start with: adb shell am start -n io.github.luffy016.roottoreal.preview/io.github.luffy016.roottoreal.WidgetGallery
 */
class WidgetGallery : Activity() {
    private val sizes = mapOf("2x2" to (170 to 170), "4x2" to (340 to 170), "4x3" to (340 to 280), "4x4" to (340 to 450), "heat 4x2" to (340 to 170))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 120, 24, 120); setBackgroundColor(Color.parseColor("#2B3A55")) }
        setContentView(ScrollView(this).apply { addView(column) })
        val dp = resources.displayMetrics.density
        CoroutineScope(Dispatchers.Main).launch {
            withContext(Dispatchers.IO) { TodayWidget.previews(this@WidgetGallery) + ("heat 4x2" to HeatWidget.views(this@WidgetGallery)) }.forEach { (name, rv) ->
                column.addView(TextView(this@WidgetGallery).apply { text = name; setTextColor(Color.WHITE); setPadding(0, 32, 0, 8) })
                val (w, h) = sizes.getValue(name)
                val box = FrameLayout(this@WidgetGallery)
                column.addView(box, LinearLayout.LayoutParams((w * dp).toInt(), (h * dp).toInt()))
                box.addView(rv.apply(this@WidgetGallery, box))
            }
        }
    }
}
