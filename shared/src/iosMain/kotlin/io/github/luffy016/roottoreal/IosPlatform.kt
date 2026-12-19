package io.github.luffy016.roottoreal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.RtrDb
import io.github.luffy016.roottoreal.ui.Looks
import io.github.luffy016.roottoreal.ui.PlainFocusScreen
import io.github.luffy016.rtr.plusDays
import io.github.luffy016.rtr.today
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIViewController
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter

private fun dir(kind: ULong): String = (NSSearchPathForDirectoriesInDomains(kind, NSUserDomainMask, true).first() as String)

/** iPhone and iPad: the app's private Application Support folder, UserDefaults, and local scheduled notifications. */
class IosPlatform : Platform {
    override val kind = Platform.Kind.Ios
    override val dataDir: String = (dir(NSApplicationSupportDirectory) + "/ROOT2REAL").also { FileSystem.SYSTEM.createDirectories(it.toPath()) }
    override val databasePath: String get() = "$dataDir/rtr.db"

    override fun store(name: String): Store {
        val defaults = NSUserDefaults.standardUserDefaults
        val key = "rtr.$name"
        return MapStore(JsonMap.decode(defaults.stringForKey(key))) { defaults.setObject(JsonMap.encode(it), key) }
    }

    /** In the app's Documents folder, which the Files app shows ("On My iPhone > ROOT2REAL"). */
    override val backupPlace = "Files > On My iPhone > ROOT2REAL"
    override fun saveBackup(json: String): String {
        val dir = dir(NSDocumentDirectory).toPath()
        FileSystem.SYSTEM.write(dir / "rtr-backup-${today()}.json") { writeUtf8(json) }
        FileSystem.SYSTEM.list(dir).filter { it.name.startsWith("rtr-backup-") }.sortedByDescending { it.name }.drop(4).forEach { FileSystem.SYSTEM.delete(it) }
        ReminderPrefs.markBackup(today().toString())
        return backupPlace
    }

    override fun requestNotificationPermission() {
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
            UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge) { _, _ -> }
    }

    /**
     * Daily local notifications at the user's time and 20:30. Nothing leaves the phone.
     * shortcut: the texts are fixed (iOS doesn't run app code at notification time); add a background refresh task
     * to write today's quest names into them if that matters.
     */
    override fun scheduleReminders() {
        val c = UNUserNotificationCenter.currentNotificationCenter()
        c.removePendingNotificationRequestsWithIdentifiers(listOf("mission", "guard"))
        if (ReminderPrefs.enabled()) c.addNotificationRequest(daily("mission", ReminderPrefs.minutes(), "Ohayo! Today's floor is open", "Your quests are waiting, Boss."), null)
        if (ReminderPrefs.streakGuard()) c.addNotificationRequest(daily("guard", 20 * 60 + 30, "Keep your streak alive", "One quest is all it takes today."), null)
        // Application reminders are dated, so each of the next 60 days gets its own 09:00 notification (iOS allows 64 pending).
        val today = today()
        c.removePendingNotificationRequestsWithIdentifiers((0..60).map { "apply-${today.plusDays(it)}" })
        if (ReminderPrefs.applyReminders()) (0..60).forEach { i ->
            val day = today.plusDays(i)
            io.github.luffy016.roottoreal.apply.applyDigest(day)?.let { (title, body) ->
                val content = UNMutableNotificationContent().apply { setTitle(title); setBody(body); setSound(UNNotificationSound.defaultSound) }
                val at = NSDateComponents().apply { year = day.year.toLong(); month = day.month.ordinal.toLong() + 1; this.day = day.day.toLong(); hour = 9; minute = 0 }
                c.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("apply-$day", content, UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(at, repeats = false)), null)
            }
        }
    }

    override fun share(text: String) {
        val vc = platform.UIKit.UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
        vc.presentViewController(platform.UIKit.UIActivityViewController(listOf(text), null), animated = true, completion = null)
    }

    private fun daily(id: String, minutes: Int, title: String, body: String): UNNotificationRequest {
        val content = UNMutableNotificationContent().apply { setTitle(title); setBody(body); setSound(UNNotificationSound.defaultSound) }
        val at = NSDateComponents().apply { hour = (minutes / 60).toLong(); minute = (minutes % 60).toLong() }
        return UNNotificationRequest.requestWithIdentifier(id, content, UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(at, repeats = true))
    }

    override suspend fun previewNotifications(): Boolean {
        val content = UNMutableNotificationContent().apply { setTitle("Ohayo! Today's floor is open"); setBody("This is how SWIGO reminds you.") }
        val trigger = platform.UserNotifications.UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(2.0, repeats = false)
        UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(UNNotificationRequest.requestWithIdentifier("preview", content, trigger), null)
        return true
    }

    override val reducedMotion: Boolean get() = UIAccessibilityIsReduceMotionEnabled()
    @Composable override fun FocusScreen(modifier: Modifier, onClose: () -> Unit) = PlainFocusScreen(modifier, onClose)
}

private val repo: Repo by lazy {
    Env.install(IosPlatform())
    Looks.load()
    Repo(Room.databaseBuilder<RtrDb>(name = Env.platform.databasePath).setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build())
}

/** Called from Swift (iosApp/ContentView.swift): the whole app as one view controller. */
@OptIn(ExperimentalForeignApi::class)
fun MainViewController(): UIViewController {
    val r = repo
    return ComposeUIViewController { App(remember { AppViewModel(r) }) }
}

