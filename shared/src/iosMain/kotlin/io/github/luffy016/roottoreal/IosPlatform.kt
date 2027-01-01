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
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.create
import platform.UIKit.popoverPresentationController
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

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
     * The reminder ladder (hooks.Nudges) as dated one-shot notifications for the next week, planned from today's
     * snapshot as if you don't come back; every refresh replans. iOS can't run app code when they fire. Nothing
     * leaves the phone.
     */
    override fun scheduleReminders() {
        val c = UNUserNotificationCenter.currentNotificationCenter()
        c.delegate = NudgeActions
        c.setNotificationCategories(setOf(UNNotificationCategory.categoryWithIdentifier("nudge", listOf(
            UNNotificationAction.actionWithIdentifier("start5", "Start 5 min", UNNotificationActionOptionForeground),
            UNNotificationAction.actionWithIdentifier("snooze", "Remind me at 9 pm", UNNotificationActionOptionNone),
        ), emptyList<String>(), UNNotificationCategoryOptionNone)))
        val today = today()
        c.removePendingNotificationRequestsWithIdentifiers(listOf("mission", "guard") +
            (-1..8).flatMap { i -> listOf("mission", "evening", "last").map { k -> "n-${today.plusDays(i)}-$k" } } + "wrapped")
        val now = kotlin.time.Clock.System.now()
        io.github.luffy016.roottoreal.hooks.Hooks.snapshot()?.let { snap ->
            val base = kotlinx.datetime.LocalDate.parse(snap.date)
            for (i in 0..6) {
                val day = base.plusDays(i)
                val away = if (i == 0) snap.away else if (snap.done) i - 1 else snap.away + i
                val s = if (i == 0) snap else snap.copy(date = day.toString(), done = false, away = away, stake = if (away <= 1) snap.stake else 0,
                    next = null, floor = snap.floor?.plus(i), boss = false, left = 0)
                ReminderPrefs.plan(s, day).forEach { n ->
                    if (instant(day, n.minute) > now) c.addNotificationRequest(at("n-$day-${n.kind}", day, n.minute, n.title, n.body, "nudge"), null)
                }
            }
            // The 1st of the month: last month's Wrapped is ready.
            val first = kotlinx.datetime.LocalDate(today.year, today.month, 1).plus(1, kotlinx.datetime.DateTimeUnit.MONTH)
            c.addNotificationRequest(at("wrapped", first, 10 * 60, "Your month, wrapped", "Quests, floors, your best day and longest streak. Open the Log tab.", null), null)
        }
        // Application reminders are dated, so each of the next 60 days gets its own 09:00 notification (iOS keeps the soonest 64).
        c.removePendingNotificationRequestsWithIdentifiers((0..60).map { "apply-${today.plusDays(it)}" })
        if (ReminderPrefs.applyReminders()) (0..60).forEach { i ->
            val day = today.plusDays(i)
            io.github.luffy016.roottoreal.apply.applyDigest(day)?.let { (title, body) -> c.addNotificationRequest(at("apply-$day", day, 9 * 60, title, body, null), null) }
        }
    }

    private fun instant(day: kotlinx.datetime.LocalDate, minutes: Int) =
        kotlinx.datetime.LocalDateTime(day, kotlinx.datetime.LocalTime(minutes / 60, minutes % 60)).toInstant(kotlinx.datetime.TimeZone.currentSystemDefault())

    private fun at(id: String, day: kotlinx.datetime.LocalDate, minutes: Int, title: String, body: String, category: String?): UNNotificationRequest {
        val content = UNMutableNotificationContent().apply { setTitle(title); setBody(body); setSound(UNNotificationSound.defaultSound); category?.let { setCategoryIdentifier(it) } }
        val comps = NSDateComponents().apply { year = day.year.toLong(); month = day.month.ordinal.toLong() + 1; this.day = day.day.toLong(); hour = (minutes / 60).toLong(); minute = (minutes % 60).toLong() }
        return UNNotificationRequest.requestWithIdentifier(id, content, UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(comps, repeats = false))
    }

    override fun share(text: String) = present(listOf(text))

    /** The share sheet with the picture and the text; the user picks where it goes. */
    @OptIn(ExperimentalForeignApi::class)
    override suspend fun shareImage(image: androidx.compose.ui.graphics.ImageBitmap, text: String): String? {
        val png = org.jetbrains.skia.Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)?.bytes ?: return "Couldn't make the picture."
        val data = png.usePinned { platform.Foundation.NSData.create(bytes = it.addressOf(0), length = png.size.toULong()) }
        val picture = platform.UIKit.UIImage.imageWithData(data) ?: return "Couldn't make the picture."
        present(listOf(picture, text))
        return null
    }

    private fun present(items: List<Any>) {
        val vc = platform.UIKit.UIApplication.sharedApplication.keyWindow?.rootViewController ?: return
        val sheet = platform.UIKit.UIActivityViewController(items, null)
        sheet.popoverPresentationController?.sourceView = vc.view // iPad shows it as a popover and needs an anchor
        vc.presentViewController(sheet, animated = true, completion = null)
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

/** Requests from notification buttons into the app. */
private val iosLaunch = Launch()

/** "Start 5 min" opens the sprint; "Remind me at 9 pm" moves tonight's reminder. */
private object NudgeActions : platform.darwin.NSObject(), platform.UserNotifications.UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(center: UNUserNotificationCenter, didReceiveNotificationResponse: platform.UserNotifications.UNNotificationResponse,
        withCompletionHandler: () -> Unit) {
        when (didReceiveNotificationResponse.actionIdentifier) {
            "start5" -> iosLaunch.sprint.value = true
            "snooze" -> ReminderPrefs.snooze(today().toString())
        }
        withCompletionHandler()
    }
}

/** Called from Swift (iosApp/ContentView.swift): the whole app as one view controller. */
@OptIn(ExperimentalForeignApi::class)
fun MainViewController(): UIViewController {
    val r = repo
    UNUserNotificationCenter.currentNotificationCenter().delegate = NudgeActions
    return ComposeUIViewController { App(remember { AppViewModel(r) }, iosLaunch) }
}

