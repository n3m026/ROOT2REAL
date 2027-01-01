package io.github.luffy016.roottoreal

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import io.github.luffy016.roottoreal.data.Repo
import java.lang.ref.WeakReference

/** Android: SharedPreferences, the SWIGO widget, AlarmManager reminders and F*CK//DISTRACTIONS app blocking. */
class AndroidPlatform(private val ctx: Context) : Platform {
    override val kind = Platform.Kind.Android
    override val dataDir: String get() = ctx.filesDir.path
    override val databasePath: String get() = ctx.getDatabasePath("rtr.db").path
    override fun store(name: String): Store = PrefsStore(ctx.getSharedPreferences(name, Context.MODE_PRIVATE))

    override val previewDays get() = BuildConfig.PREVIEW_DAYS
    override suspend fun seed(repo: Repo) = PreviewSeed.run(ctx, repo)

    override val hasWidget = true
    override fun refreshWidget() { TodayWidget.refresh(ctx); BoardWidget.refresh(ctx); HeatWidget.refresh(ctx) }
    override fun pinWidget(widget: Platform.Widget) {
        val mgr = ctx.getSystemService(AppWidgetManager::class.java)
        val cls = when (widget) { Platform.Widget.Swigo -> TodayWidget::class.java; Platform.Widget.Board -> BoardWidget::class.java; Platform.Widget.Days -> HeatWidget::class.java }
        if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(ComponentName(ctx, cls), null, null)
    }

    override fun scheduleReminders() = Reminders.schedule(ctx)
    override fun share(text: String) {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
        ctx.startActivity(android.content.Intent.createChooser(send, "Share").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    /** The picture goes to the share sheet through a FileProvider; the user picks the app, nothing is posted by us. */
    override suspend fun shareImage(image: androidx.compose.ui.graphics.ImageBitmap, text: String): String? {
        val file = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("rtr-share.png")
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val bmp = image.asAndroidBitmap().let { if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it }
            file.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".share", file)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png")
            .putExtra(android.content.Intent.EXTRA_STREAM, uri).putExtra(android.content.Intent.EXTRA_TEXT, text)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        ctx.startActivity(android.content.Intent.createChooser(send, "Share").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        return null
    }
    override fun requestNotificationPermission() {
        val a = activity?.get() ?: return
        if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }
    override suspend fun previewNotifications() = Reminders.preview(ctx)
    override fun saveBackup(json: String): String { Reminders.saveBackup(ctx, json); return backupPlace }
    override val backupPlace = "Downloads/ROOT2ROUTE"

    override val reducedMotion get() = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    override val canBlockApps = true
    @Composable override fun FocusScreen(modifier: Modifier, onClose: () -> Unit) = io.github.luffy016.roottoreal.ui.FocusScreen(modifier, onClose)
    override val hasScreenTime = true
    @Composable override fun ScreenTimeCard(modifier: Modifier, onOpen: () -> Unit) = io.github.luffy016.roottoreal.ui.ScreenTimeCard(modifier, onOpen)
    @Composable override fun ScreenTimeScreen(modifier: Modifier, onClose: () -> Unit) = io.github.luffy016.roottoreal.ui.ScreenTimeScreen(modifier, onClose)

    companion object {
        /** The visible activity, for permission prompts. */
        var activity: WeakReference<Activity>? = null
    }
}

/** The app's SharedPreferences behind the shared Store interface: same files, same keys as before the port. */
private class PrefsStore(private val p: SharedPreferences) : Store {
    override fun getString(key: String, def: String?) = p.getString(key, def)
    override fun getInt(key: String, def: Int) = p.getInt(key, def)
    override fun getLong(key: String, def: Long) = p.getLong(key, def)
    override fun getFloat(key: String, def: Float) = p.getFloat(key, def)
    override fun getBoolean(key: String, def: Boolean) = p.getBoolean(key, def)
    override fun getStringSet(key: String, def: Set<String>?): Set<String>? = p.getStringSet(key, def)
    override fun contains(key: String) = p.contains(key)
    override fun edit(): Store.Editor = object : Store.Editor {
        val e = p.edit()
        override fun putString(key: String, value: String?) = also { e.putString(key, value) }
        override fun putInt(key: String, value: Int) = also { e.putInt(key, value) }
        override fun putLong(key: String, value: Long) = also { e.putLong(key, value) }
        override fun putFloat(key: String, value: Float) = also { e.putFloat(key, value) }
        override fun putBoolean(key: String, value: Boolean) = also { e.putBoolean(key, value) }
        override fun putStringSet(key: String, value: Set<String>?) = also { e.putStringSet(key, value) }
        override fun remove(key: String) = also { e.remove(key) }
        override fun apply() = e.apply()
    }
}
