package io.github.luffy016.roottoreal.focus

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import io.github.luffy016.roottoreal.MainActivity
import io.github.luffy016.roottoreal.R
import io.github.luffy016.roottoreal.RtrApp
import io.github.luffy016.roottoreal.hooks.snapshot
import io.github.luffy016.roottoreal.ui.Looks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * F*CK//DISTRACTIONS enforcement (08-block-it §4.2). It reads which app is in front from the window list (not from whichever
 * package sent the event, so a notification popping up or the shade opening can't lift the cover), and, in Instagram
 * and YouTube only, whether the Reels or Shorts player is on screen, by view id. No text is read, nothing is stored.
 * The block screen is an accessibility overlay drawn by this service, so no background activity launch is needed.
 * Outside focus sessions, "Earn your scroll" (if on) covers the chosen apps until today's first quest is done,
 * and the Reels and Shorts blocks (if on) send the user back out of those players.
 * Never over the lock screen or system UI: the cover steps aside for them and comes back when they close.
 * Every cover and back-out counts as a dodge (Focus.dodge), shown on the cover and on the focus screen.
 */
/** Cover headlines, rotated by the day's dodge count so the wall doesn't go stale. */
private val NOPES = listOf("Nope.", "Not now.", "Nice try.", "Back to it.", "Denied.")

class BlockItService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var overlay: View? = null
    private val lastLogged = HashMap<String, Long>()
    private val lastDodge = HashMap<String, Long>()
    private var attempt: String? = null // the blocked app whose current visit was already counted as a dodge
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
        Looks.load() // the covers wear the app's look, even when the app itself hasn't been opened since boot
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
        if (pkg != attempt) attempt = null // left the blocked app: coming back is a new attempt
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
        val minutes = ((f.endAt - System.currentTimeMillis()) / 60_000) + 1
        val n = coverDodge(pkg)
        val l = Looks.look
        val box = cover(R.drawable.swigo_angry, NOPES[n % NOPES.size], "${appLabel(pkg)} is locked for $minutes more min.", "Dodge #$n today")
        box.addView(homeButton(l.done.toArgb(), l.bg.toArgb()))
        box.addView(phoneButton())
        if (f.mode == FocusMode.NORMAL) box.addView(button("Hold 5 s to open anyway", null, l.muted.toArgb(), outline = false) {}.apply {
            val idle = text
            var downAt = 0L
            val tick = object : Runnable {
                override fun run() {
                    val s = 5 - (System.currentTimeMillis() - downAt) / 1000
                    text = if (s > 0) "Keep holding… $s" else "Let go to open"
                    if (s > 0) postDelayed(this, 200)
                }
            }
            setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { downAt = System.currentTimeMillis(); post(tick) }
                    MotionEvent.ACTION_CANCEL -> { removeCallbacks(tick); text = idle }
                    MotionEvent.ACTION_UP -> {
                        removeCallbacks(tick); text = idle
                        if (System.currentTimeMillis() - downAt >= 5_000) {
                            bypassed += pkg; hide()
                            scope.launch { (application as RtrApp).repo.logBlock(f.id, pkg, "bypassed") }
                        }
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
        val n = feedDodge(pkg)
        if (now - lastToast > 4000) {
            lastToast = now
            Toast.makeText(this, "Nope. ${feed.label} are blocked. Dodge #$n today.", Toast.LENGTH_SHORT).show()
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
        coverDodge(pkg)
        val l = Looks.look
        val box = cover(R.drawable.swigo_curious, "Earn your scroll.", "One quest opens ${appLabel(pkg)} for the rest of today.",
            if (left == 1) "1 quest left" else "$left quests left")
        box.addView(button("Start 5 min", l.highlight.toArgb(), l.onHighlight.toArgb()) {
            hide()
            startActivity(Intent(this, MainActivity::class.java).putExtra("sprint", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        })
        box.addView(homeButton(null, l.ink.toArgb()))
        box.addView(phoneButton())
        // Not disabled while counting: a disabled button's grey text is unreadable on some themes, so taps are ignored instead.
        if (!strict) box.addView(button("", null, l.muted.toArgb(), outline = false) {}.apply {
            var left = 10
            fun tick() {
                if (!isAttachedToWindow) return // the cover is gone
                text = if (left > 0) "Open anyway in $left s" else "Open anyway"
                if (left-- > 0) postDelayed(::tick, 1000)
            }
            post(::tick) // runs once the cover is on screen
            setOnClickListener { if (left < 0) { earnOpen[pkg] = System.currentTimeMillis() + 15 * 60_000; hide() } }
        })
        addOverlay(box)
    }

    /** Covers: one dodge per visit, so the shade or a notification over the cover doesn't count twice. Returns today's count. */
    private fun coverDodge(pkg: String): Int = if (attempt == pkg) Focus.dodgesToday(this) else { attempt = pkg; Focus.dodge(this) }

    /** Reels and Shorts: one try fires many events while the app stays in front, so each app counts once per 30 s. */
    private fun feedDodge(pkg: String): Int {
        val now = System.currentTimeMillis()
        if (now - (lastDodge[pkg] ?: 0) < 30_000) return Focus.dodgesToday(this)
        lastDodge[pkg] = now
        return Focus.dodge(this)
    }

    private fun appLabel(pkg: String) =
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** The wall: the app's look, the name, SWIGO popping in, a headline and a badge. The caller adds the buttons. */
    private fun cover(pose: Int, headline: String, sub: String, badge: String): LinearLayout {
        val l = Looks.look
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(28), dp(36), dp(28), dp(36)) }
        box.addView(text(SpannableString("F*CK//DISTRACTIONS").apply {
            setSpan(ForegroundColorSpan(l.flame.toArgb()), 1, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(l.muted.toArgb()), 4, 6, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }, 14f, l.ink.toArgb()).apply { typeface = Typeface.MONOSPACE })
        box.addView(ImageView(this).apply {
            setImageResource(pose)
            layoutParams = LinearLayout.LayoutParams(dp(136), dp(136)).apply { topMargin = dp(16) }
            // Pops in with a little overshoot; "Remove animations" in Android settings makes it instant.
            // Scale only: an alpha fade-in left SWIGO invisible on this overlay window (seen on the emulator).
            scaleX = 0.6f; scaleY = 0.6f
            post { animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.2f)).start() }
        })
        box.addView(text(headline, 34f, l.ink.toArgb(), top = 8).apply { typeface = Typeface.DEFAULT_BOLD })
        box.addView(text(sub, 16f, l.muted.toArgb(), top = 4))
        box.addView(text(badge, 14f, l.highlight.toArgb(), top = 14).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply { cornerRadius = dp(99).toFloat(); setColor(l.raised.toArgb()); setStroke(dp(1), l.highlight.toArgb()) }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(14); bottomMargin = dp(12) }
        })
        return box
    }

    private fun text(s: CharSequence, size: Float, color: Int, top: Int = 0) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    }

    /** A rounded button: filled ([fill]), outlined, or bare text for the quiet ways past the wall. */
    private fun button(label: String, fill: Int?, ink: Int, outline: Boolean = fill == null, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 16f; setTextColor(ink); minHeight = dp(52); minimumHeight = dp(52); stateListAnimator = null
        val r = dp(16).toFloat()
        val shape = GradientDrawable().apply { cornerRadius = r; setColor(fill ?: Color.TRANSPARENT); if (outline) setStroke(dp(1), Looks.look.border.toArgb()) }
        background = RippleDrawable(ColorStateList.valueOf((ink and 0x00FFFFFF) or 0x33000000), shape, GradientDrawable().apply { cornerRadius = r; setColor(Color.WHITE) })
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
        setOnClickListener { onClick() }
    }

    /** The way out, paid in coins a few times a day (Focus.goneHome). */
    private fun homeButton(fill: Int?, ink: Int) = button(if (Focus.outPays(this)) "Go home   +${Focus.OUT_COINS} coins" else "Go home", fill, ink) {
        hide(); performGlobalAction(GLOBAL_ACTION_HOME)
        if (Focus.goneHome(this)) Toast.makeText(this, "+${Focus.OUT_COINS} coins. Good dodge.", Toast.LENGTH_SHORT).show()
    }

    // The phone is never blocked: emergencies always stay one tap away (08 §5).
    private fun phoneButton() = button("Phone", null, Looks.look.ink.toArgb()) {
        hide(); startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Scrolls when it doesn't fit (big fonts, landscape), so Phone is always reachable. */
    private fun addOverlay(box: LinearLayout) {
        val root = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(Looks.look.bg.toArgb()); addView(box) }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT,
        )
        getSystemService(WindowManager::class.java).addView(root, params)
        overlay = root
        root.post { root.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS) }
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
