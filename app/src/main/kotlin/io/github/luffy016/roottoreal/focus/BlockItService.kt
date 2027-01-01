package io.github.luffy016.roottoreal.focus

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import io.github.luffy016.roottoreal.MainActivity
import io.github.luffy016.roottoreal.RtrApp
import io.github.luffy016.roottoreal.hooks.snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * BLOCK//IT enforcement (08-block-it §4.2). It reads which app is in front from the window list (not from whichever
 * package sent the event, so a notification popping up or the shade opening can't lift the cover), and, in Instagram
 * and YouTube only, whether the Reels or Shorts player is on screen, by view id. No text is read, nothing is stored.
 * The block screen is an accessibility overlay drawn by this service, so no background activity launch is needed.
 * Outside focus sessions, "Earn your scroll" (if on) covers the chosen apps until today's first quest is done,
 * and the Reels and Shorts blocks (if on) send the user back out of those players.
 * Never over the lock screen or system UI: the cover steps aside for them and comes back when they close.
 */
class BlockItService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var overlay: LinearLayout? = null
    private val lastLogged = HashMap<String, Long>()
    private val bypassed = HashSet<String>() // Normal mode: allowed after the deliberate hold, for this session only
    private var bypassSession = 0L
    private val earnOpen = HashMap<String, Long>() // "Open anyway" on the earn screen: that app is left alone until this time
    private var front = ""
    @Volatile private var earnChecking = false
    private val main = Handler(Looper.getMainLooper())
    private var feedCheckQueued = false
    private var lastBack = 0L
    private var backs = 0
    private var lastToast = 0L
    // Kept as a field: SharedPreferences holds its listeners weakly.
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> listen() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Focus.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
        listen()
    }

    /** Content and scroll events only while a Reels or Shorts block is on; otherwise just app switches. */
    private fun listen() {
        val info = serviceInfo ?: return
        val base = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED
        val want = if (Focus.blockedFeeds(this).isEmpty()) base
            else base or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_VIEW_SCROLLED
        if (info.eventTypes != want) { info.eventTypes = want; serviceInfo = info }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                val pkg = event.packageName?.toString() ?: return
                if (Focus.blockedFeeds(this).any { pkg in it.packages }) checkFeedSoon()
            }
            else -> windowChanged(event.packageName?.toString())
        }
    }

    private fun locked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun windowChanged(eventPkg: String?) {
        // The lock screen's emergency button must stay reachable, so no cover there.
        if (locked()) { hide(); return }
        val ws = runCatching { windows }.getOrNull().orEmpty()
        // The shade, the power menu and emergency screens are big system windows: while one is up, it wins.
        val m = resources.displayMetrics
        val r = Rect()
        if (ws.any { it.type == AccessibilityWindowInfo.TYPE_SYSTEM && run { it.getBoundsInScreen(r); r.height() > m.heightPixels / 2 && r.width() > m.widthPixels / 2 } }) { hide(); return }
        val active = ws.firstOrNull { it.isActive }
        val pkg: String
        if (active == null) pkg = eventPkg?.takeIf { it != packageName } ?: return // no window list: go by the event, as before
        else {
            // The cover can hold focus itself. Then the app under it decides, so Home or Recents still lift the cover.
            val app = if (active.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) active
                else ws.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.maxByOrNull { it.layer } ?: return
            if (app.type != AccessibilityWindowInfo.TYPE_APPLICATION) { hide(); return } // shade, power menu, volume: system UI wins
            pkg = app.root?.packageName?.toString() ?: return
            if (pkg == packageName) { hide(); return }
        }
        front = pkg
        if (Focus.blockedFeeds(this).any { pkg in it.packages }) checkFeedSoon()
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
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.parseColor("#FF0B0D10")); setPadding(64, 64, 64, 64)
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

    private fun checkFeedSoon() {
        if (feedCheckQueued) return
        feedCheckQueued = true
        main.postDelayed({ feedCheckQueued = false; checkFeed() }, 250)
    }

    /** Reels or Shorts on screen: Back out of the player (Home if it doesn't let go); the rest of the app keeps working. */
    private fun checkFeed() {
        if (locked()) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        val feed = Focus.blockedFeeds(this).firstOrNull { pkg in it.packages } ?: return
        if (!playing(feed, root, pkg)) return
        val now = System.currentTimeMillis()
        if (now - lastBack < 1000) { checkFeedSoon(); return } // let the last Back land, then look again
        backs = if (now - lastBack < 5000) backs + 1 else 1
        lastBack = now
        performGlobalAction(if (backs > 3) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        android.util.Log.i("BlockIt", "${feed.name} player on screen in $pkg: ${if (backs > 3) "home" else "back"} #$backs")
        if (now - lastToast > 4000) {
            lastToast = now
            Toast.makeText(this, "${feed.label} are blocked. SWIGO sent you back.", Toast.LENGTH_SHORT).show()
        }
        main.postDelayed({ checkFeed() }, 1100)
    }

    /** A big, visible player on screen. Hidden copies stay in the tree (the Reels tab under a reel opened from Explore). */
    private fun playing(feed: Feed, root: AccessibilityNodeInfo, pkg: String): Boolean {
        val screen = resources.displayMetrics.heightPixels
        val r = Rect()
        return feed.ids.any { id ->
            root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").any { n ->
                n.getBoundsInScreen(r)
                n.isVisibleToUser && r.height() >= screen / 2 && r.bottom > 0 && r.top < screen && !inHomeFeed(n, pkg)
            }
        }
    }

    /**
     * Instagram's newer Home plays reels in its "For you" tab; Back there would close Instagram, messages and all.
     * shortcut: reels inside Home aren't blocked; cover that tab if Instagram makes it the default.
     */
    private fun inHomeFeed(n: AccessibilityNodeInfo, pkg: String): Boolean {
        var p = n.parent
        repeat(8) {
            if (p == null) return false
            if (p!!.viewIdResourceName == "$pkg:id/merged_feed_view_pager") return true
            p = p!!.parent
        }
        return false
    }

    /** Earn your scroll: a chosen app, no quest done today, no recent "Open anyway". Nothing is logged. */
    private fun earnGate(pkg: String) {
        if (!Focus.earn(this) || pkg !in Focus.chosenApps(this) || (earnOpen[pkg] ?: 0) > System.currentTimeMillis()) { hide(); return }
        if (overlay != null || earnChecking) return
        earnChecking = true // window events come in bursts: one database check at a time
        scope.launch {
            try {
                val repo = (application as RtrApp).repo
                val s = repo.active()?.let { repo.snapshot(it) } ?: return@launch
                if (s.done || s.floor == null) return@launch // earned, or no quests today (rest day, paused, journey done)
                withContext(Dispatchers.Main) { if (front == pkg && overlay == null) showEarn(pkg, s.left, Focus.earnStrict(this@BlockItService)) }
            } finally { earnChecking = false }
        }
    }

    private fun showEarn(pkg: String, left: Int, strict: Boolean) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.parseColor("#FF0B0D10")); setPadding(64, 64, 64, 64)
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
        // Not disabled while counting: a disabled button's grey text is unreadable on some themes, so taps are ignored instead.
        if (!strict) box.addView(Button(this).apply {
            var left = 10
            fun tick() {
                if (this@BlockItService.overlay !== box) return // a bare `overlay` here is the button's own View.getOverlay()
                text = if (left > 0) "Open anyway in $left s" else "Open anyway"
                if (left-- > 0) postDelayed(::tick, 1000)
            }
            post(::tick) // runs once the cover is on screen; called now, overlay isn't this box yet and the countdown never starts
            setOnClickListener { if (left < 0) { earnOpen[pkg] = System.currentTimeMillis() + 15 * 60_000; hide() } }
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
    override fun onDestroy() {
        Focus.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        main.removeCallbacksAndMessages(null)
        hide(); super.onDestroy()
    }
}
