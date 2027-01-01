package io.github.luffy016.roottoreal.focus

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.luffy016.roottoreal.MainActivity
import io.github.luffy016.roottoreal.RtrApp
import io.github.luffy016.roottoreal.hooks.snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * BLOCK//IT enforcement (08-block-it §4.2). Receives window-state events only, with window content
 * retrieval off: it learns which package came to the front and nothing else.
 * The block screen is an accessibility overlay drawn by this service, so no background activity launch is needed.
 * Outside focus sessions, "Earn your scroll" (if on) covers the chosen apps until today's first quest is done.
 */
class BlockItService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var overlay: LinearLayout? = null
    private val lastLogged = HashMap<String, Long>()
    private val bypassed = HashSet<String>() // Normal mode: allowed after the deliberate hold, for this session only
    private var bypassSession = 0L
    private val earnOpen = HashMap<String, Long>() // "Open anyway" on the earn screen: that app is left alone until this time
    private var front = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        front = pkg
        val f = Focus.active(this)
        // Enforcement ends exactly at endAt even if the end alarm is late (08 §4.2).
        if (f == null || !f.running() ) { earnGate(pkg); return }
        if (f.id != bypassSession) { bypassed.clear(); bypassSession = f.id }
        if (pkg !in f.apps || pkg in bypassed) { hide(); return }
        show(f, pkg)
        val now = System.currentTimeMillis()
        if (now - (lastLogged[pkg] ?: 0) > 30_000) { // one log per app per 30 s
            lastLogged[pkg] = now
            scope.launch { (application as RtrApp).repo.logBlock(f.id, pkg, "blocked") }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show(f: ActiveFocus, pkg: String) {
        if (overlay != null) return
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        val minutes = ((f.endAt - System.currentTimeMillis()) / 60_000) + 1
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.parseColor("#F20B0D10")); setPadding(64, 64, 64, 64)
        }
        fun text(s: String, size: Float, color: String) = TextView(this).apply { text = s; textSize = size; setTextColor(Color.parseColor(color)); gravity = Gravity.CENTER; setPadding(0, 12, 0, 12) }
        box.addView(text("BLOCK//IT", 14f, "#3DDC84"))
        box.addView(text("$label is blocked", 24f, "#E6E8EB"))
        box.addView(text("$minutes min of focus left", 16f, "#9AA3AD"))
        box.addView(Button(this).apply { text = "Go home"; setOnClickListener { hide(); performGlobalAction(GLOBAL_ACTION_HOME) } })
        // The phone is never blocked: emergencies always stay one tap away (08 §5).
        box.addView(Button(this).apply {
            text = "Phone"
            setOnClickListener { hide(); startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        if (f.mode == FocusMode.NORMAL) box.addView(Button(this).apply {
            text = "Hold 5 s to open anyway"
            var downAt = 0L
            setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> downAt = System.currentTimeMillis()
                    MotionEvent.ACTION_UP -> if (System.currentTimeMillis() - downAt >= 5_000) {
                        bypassed += pkg; hide()
                        scope.launch { (application as RtrApp).repo.logBlock(f.id, pkg, "bypassed") }
                    }
                }
                true
            }
        })
        addOverlay(box)
    }

    /** Earn your scroll: a chosen app, no quest done today, no recent "Open anyway". Nothing is logged. */
    private fun earnGate(pkg: String) {
        if (!Focus.earn(this) || pkg !in Focus.chosenApps(this) || (earnOpen[pkg] ?: 0) > System.currentTimeMillis()) { hide(); return }
        if (overlay != null) return
        scope.launch {
            val repo = (application as RtrApp).repo
            val s = repo.active()?.let { repo.snapshot(it) } ?: return@launch
            if (s.done || s.floor == null) return@launch // earned, or no quests today (rest day, paused, journey done)
            withContext(Dispatchers.Main) { if (front == pkg && overlay == null) showEarn(pkg, s.left, Focus.earnStrict(this@BlockItService)) }
        }
    }

    private fun showEarn(pkg: String, left: Int, strict: Boolean) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.parseColor("#F20B0D10")); setPadding(64, 64, 64, 64)
        }
        fun text(s: String, size: Float, color: String) = TextView(this).apply { text = s; textSize = size; setTextColor(Color.parseColor(color)); gravity = Gravity.CENTER; setPadding(0, 12, 0, 12) }
        box.addView(text("EARN YOUR SCROLL", 14f, "#3DDC84"))
        box.addView(text(if (left == 1) "1 quest left. 5 minutes first?" else "$left quests left. 5 minutes first?", 24f, "#E6E8EB"))
        box.addView(text("SWIGO unlocks this app for today after your first quest.", 16f, "#9AA3AD"))
        box.addView(Button(this).apply {
            text = "Start 5 min"
            setOnClickListener {
                hide()
                startActivity(Intent(this@BlockItService, MainActivity::class.java).putExtra("sprint", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            }
        })
        box.addView(Button(this).apply { text = "Go home"; setOnClickListener { hide(); performGlobalAction(GLOBAL_ACTION_HOME) } })
        // The phone is never blocked: emergencies always stay one tap away (08 §5).
        box.addView(Button(this).apply {
            text = "Phone"
            setOnClickListener { hide(); startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        if (!strict) box.addView(Button(this).apply {
            isEnabled = false
            var wait = 10
            fun tick() {
                if (overlay !== box) return
                if (wait == 0) { text = "Open anyway"; isEnabled = true; return }
                text = "Open anyway in ${wait--} s"
                postDelayed(::tick, 1000)
            }
            tick()
            setOnClickListener { earnOpen[pkg] = System.currentTimeMillis() + 15 * 60_000; hide() }
        })
        addOverlay(box)
    }

    private fun addOverlay(box: LinearLayout) {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT,
        )
        getSystemService(WindowManager::class.java).addView(box, params)
        overlay = box
    }

    private fun hide() {
        overlay?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        overlay = null
    }

    override fun onInterrupt() = hide()
    override fun onDestroy() { hide(); super.onDestroy() }
}
