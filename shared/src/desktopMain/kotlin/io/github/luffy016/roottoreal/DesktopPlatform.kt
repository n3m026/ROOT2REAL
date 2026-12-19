package io.github.luffy016.roottoreal

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.RtrDb
import io.github.luffy016.roottoreal.ui.PlainFocusScreen
import io.github.luffy016.rtr.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import java.io.File

/** The per-user data folder each OS expects; nothing is stored anywhere else (no cloud, no network). */
fun desktopDataDir(): File {
    val os = System.getProperty("os.name").lowercase()
    val home = System.getProperty("user.home")
    return when {
        "win" in os -> File(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", "ROOT2REAL")
        "mac" in os -> File(home, "Library/Application Support/ROOT2REAL")
        else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", "root2real")
    }.apply { mkdirs() }
}

/** The app database in the data folder, with SQLite bundled (same file format as on the phone). */
fun desktopDatabase(): RtrDb = Room.databaseBuilder<RtrDb>(name = File(desktopDataDir(), "rtr.db").path)
    .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()

/** Windows, macOS and Linux: files in the user's data folder, tray notifications while the app runs. */
class DesktopPlatform : Platform {
    override val kind = Platform.Kind.Desktop
    override val dataDir: String = desktopDataDir().path
    override val databasePath: String get() = File(dataDir, "rtr.db").path

    override fun store(name: String): Store {
        val f = File(File(dataDir, "settings").apply { mkdirs() }, "$name.json")
        return MapStore(JsonMap.decode(f.takeIf { it.exists() }?.readText())) { f.writeText(JsonMap.encode(it)) }
    }

    override val backupPlace = "Documents/ROOT2REAL"
    override fun saveBackup(json: String): String {
        val dir = File(System.getProperty("user.home"), "Documents/ROOT2REAL").apply { mkdirs() }
        File(dir, "rtr-backup-${today()}.json").writeText(json)
        dir.listFiles { f -> f.name.startsWith("rtr-backup-") }.orEmpty().sortedByDescending { it.name }.drop(4).forEach { it.delete() }
        ReminderPrefs.markBackup(today().toString())
        return backupPlace
    }

    override suspend fun previewNotifications(): Boolean =
        Tray.show("Ohayo! Today's floor is open", "This is how SWIGO reminds you while ROOT//TO//REAL is running.")

    /** No share sheet on desktop: the text goes to the clipboard, ready to paste into any app. */
    override fun share(text: String) = java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(text), null)

    @Composable override fun FocusScreen(modifier: Modifier, onClose: () -> Unit) = PlainFocusScreen(modifier, onClose)
}

/** A tray icon for SWIGO's reminders. */
object Tray {
    private val icon: TrayIcon? by lazy {
        if (!SystemTray.isSupported()) return@lazy null
        val image = Tray::class.java.getResource("/tray.png")?.let { Toolkit.getDefaultToolkit().getImage(it) } ?: return@lazy null
        TrayIcon(image, "ROOT//TO//REAL").apply { isImageAutoSize = true; runCatching { SystemTray.getSystemTray().add(this) } }
    }
    fun show(title: String, text: String): Boolean {
        val i = icon ?: return false
        i.displayMessage(title, text, TrayIcon.MessageType.INFO); return true
    }
}

/**
 * Reminders while the app is open (a desktop app has no alarm service when closed): the morning mission at the
 * user's time and the 20:30 streak guard, each at most once per day.
 */
object DesktopReminders {
    suspend fun run(repo: Repo) {
        while (true) {
            runCatching { check(repo) }
            kotlinx.coroutines.delay(60_000)
        }
    }

    private suspend fun check(repo: Repo) {
        val now0 = java.time.LocalTime.now(); val p0 = store("reminders"); val day0 = today().toString()
        if (ReminderPrefs.applyReminders() && now0.hour >= 9 && p0.getString("applyPosted", null) != day0)
            io.github.luffy016.roottoreal.apply.applyDigest(today())?.let { (title, body) -> p0.edit().putString("applyPosted", day0).apply(); Tray.show(title, body) }
        val a = repo.active() ?: return
        val now = java.time.LocalTime.now(); val minutes = now.hour * 60 + now.minute
        val day = a.today().toString()
        val p = store("reminders")
        val m = repo.mission(a)
        val open = m.items.filter { !it.done && it.task.priority == "required" }
        if (ReminderPrefs.enabled() && minutes >= ReminderPrefs.minutes() && p.getString("posted", null) != day && open.isNotEmpty()) {
            p.edit().putString("posted", day).apply()
            Tray.show("Ohayo! Today's floor is open", open.joinToString("\n") { "• ${it.task.title}" })
        }
        if (ReminderPrefs.streakGuard() && minutes >= 20 * 60 + 30 && p.getString("guard", null) != day && m.items.none { it.done } && open.isNotEmpty()) {
            p.edit().putString("guard", day).apply()
            Tray.show("Your streak ends at midnight", "One quest is all it takes: ${open.first().task.title}")
        }
    }
}
