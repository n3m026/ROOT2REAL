package io.github.luffy016.roottoreal

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Everything that differs between Android, iOS and desktop. Each app entry point installs one (Env.install)
 * before showing the UI. All data stays on the device: there is no network code anywhere in the app.
 */
interface Platform {
    enum class Kind { Android, Ios, Desktop }
    val kind: Kind

    /** Private folder for roadmap copies and safety backups. */
    val dataDir: String
    /** The database file, for safety copies before risky operations. */
    val databasePath: String
    /** A small key-value store (on Android these are the app's SharedPreferences, so existing data carries over). */
    fun store(name: String): Store

    /** Development builds whose clock runs ahead; 0 everywhere else. */
    val previewDays: Int get() = 0
    /** Development builds: fill a fresh install with sample history. */
    suspend fun seed(repo: io.github.luffy016.roottoreal.data.Repo) {}

    /** Home-screen widget (Android only for now). */
    val hasWidget: Boolean get() = false
    fun refreshWidget() {}
    /** The home-screen widgets: SWIGO, the vision board, and your days (the 12-month heatmap). */
    enum class Widget { Swigo, Board, Days }
    /** Ask the launcher to add [widget] to the home screen. */
    fun pinWidget(widget: Widget = Widget.Swigo) {}
    /** Where automatic and "back up now" backups go, in words ("Downloads/ROOT2ROUTE"). */
    val backupPlace: String
    /** Re-arm reminders after their settings or the day start changed. */
    fun scheduleReminders() {}
    /** The system share sheet (WhatsApp, email, …) with [text] ready to send; the user sends it, the app never does. */
    fun share(text: String) {}
    /**
     * The share sheet with a picture (streak, cleared boss, week, Wrapped) and [text]; the user picks where it goes.
     * Returns a note to show when there is no share sheet (desktop saves the file instead).
     */
    suspend fun shareImage(image: androidx.compose.ui.graphics.ImageBitmap, text: String): String? { share(text); return null }
    /** Ask the OS for permission to show notifications, if it needs asking. */
    fun requestNotificationPermission() {}
    /** Shows one of each SWIGO notification now; false if notifications are off or unsupported. */
    suspend fun previewNotifications(): Boolean = false
    /** Writes an automatic backup where the user can find it; returns where it went. */
    fun saveBackup(json: String): String
    /** Light or dark system bars to match the chosen look. */
    fun onLookChanged(dark: Boolean) {}
    /** The OS "remove animations" setting. */
    val reducedMotion: Boolean get() = false
    /** Whether F*CK//DISTRACTIONS can block other apps on this platform. */
    val canBlockApps: Boolean get() = false
    /** The focus screen: F*CK//DISTRACTIONS on Android, a plain focus timer elsewhere. */
    @Composable fun FocusScreen(modifier: Modifier, onClose: () -> Unit)
    /** Screen time from the OS's own usage numbers, read on the device (Android: Usage access). Nothing elsewhere yet. */
    val hasScreenTime: Boolean get() = false
    @Composable fun ScreenTimeCard(modifier: Modifier, onOpen: () -> Unit) {}
    @Composable fun ScreenTimeScreen(modifier: Modifier, onClose: () -> Unit) {}
}

/** Milliseconds since 1970, on every platform. */
fun nowMs(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

/** The installed platform, reachable from anywhere (one process, one platform). */
object Env {
    lateinit var platform: Platform
        private set
    fun install(p: Platform) { platform = p }
}

private val stores = HashMap<String, Store>()
/** A named key-value store ("ui", "swigo", "reminders", …). */
fun store(name: String): Store = stores.getOrPut(name) { Env.platform.store(name) }

/** SharedPreferences-shaped, so existing call sites read the same on every platform. */
interface Store {
    fun getString(key: String, def: String?): String?
    fun getInt(key: String, def: Int): Int
    fun getLong(key: String, def: Long): Long
    fun getFloat(key: String, def: Float): Float
    fun getBoolean(key: String, def: Boolean): Boolean
    fun getStringSet(key: String, def: Set<String>?): Set<String>?
    fun contains(key: String): Boolean
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun putStringSet(key: String, value: Set<String>?): Editor
        fun remove(key: String): Editor
        fun apply()
    }
}

/**
 * A Store kept in memory and saved as one JSON object by [save] (desktop and iOS use it with a file or user defaults).
 */
open class MapStore(initial: Map<String, Any?>, private val save: (Map<String, Any?>) -> Unit) : Store {
    private val map = HashMap(initial)
    override fun getString(key: String, def: String?) = map[key] as? String ?: def
    override fun getInt(key: String, def: Int) = (map[key] as? Number)?.toInt() ?: def
    override fun getLong(key: String, def: Long) = (map[key] as? Number)?.toLong() ?: def
    override fun getFloat(key: String, def: Float) = (map[key] as? Number)?.toFloat() ?: def
    override fun getBoolean(key: String, def: Boolean) = map[key] as? Boolean ?: def
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, def: Set<String>?) = (map[key] as? Collection<String>)?.toSet() ?: def
    override fun contains(key: String) = key in map
    override fun edit(): Store.Editor = object : Store.Editor {
        val changes = HashMap<String, Any?>(); val removed = HashSet<String>()
        override fun putString(key: String, value: String?) = also { changes[key] = value }
        override fun putInt(key: String, value: Int) = also { changes[key] = value }
        override fun putLong(key: String, value: Long) = also { changes[key] = value }
        override fun putFloat(key: String, value: Float) = also { changes[key] = value }
        override fun putBoolean(key: String, value: Boolean) = also { changes[key] = value }
        override fun putStringSet(key: String, value: Set<String>?) = also { changes[key] = value?.toList() }
        override fun remove(key: String) = also { removed += key }
        override fun apply() {
            removed.forEach { map.remove(it) }
            changes.forEach { (k, v) -> if (v == null) map.remove(k) else map[k] = v }
            save(HashMap(map))
        }
    }
}
