package io.github.luffy016.roottoreal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.luffy016.roottoreal.ui.Looks
import java.lang.ref.WeakReference

/** Android entry point: the shared App, plus the widget's and notifications' intents. */
class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels { viewModelFactory { initializer { AppViewModel((application as RtrApp).repo) } } }
    private val launch = Launch()

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: android.content.Intent) {
        if (intent.getBooleanExtra("focus", false)) launch.focus.value = true
        intent.getStringExtra("quest")?.let { launch.quest.value = it }
        if (intent.getBooleanExtra("report", false)) launch.report.value = true
        if (intent.getBooleanExtra("apply", false)) launch.apply.value = true
        if (intent.getBooleanExtra("board", false)) launch.vision.value = true
        if (intent.getBooleanExtra("wrapped", false)) launch.wrapped.value = true
        if (intent.getBooleanExtra("sprint", false)) {
            launch.sprint.value = true
            // An action button doesn't dismiss its notification by itself.
            getSystemService(android.app.NotificationManager::class.java).cancel(1)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only on a fresh start: a recreated activity (rotation, dark mode) keeps the old intent and would reopen focus mode.
        if (savedInstanceState == null) read(intent)
        Looks.load()
        setContent {
            // System-bar icons follow the look: light icons on dark looks, dark icons on Daylight.
            val dark = Looks.look.dark
            LaunchedEffect(dark) {
                val t = android.graphics.Color.TRANSPARENT
                if (dark) enableEdgeToEdge(SystemBarStyle.dark(t), SystemBarStyle.dark(t)) else enableEdgeToEdge(SystemBarStyle.light(t, t), SystemBarStyle.light(t, t))
            }
            App(vm, launch)
        }
    }

    override fun onResume() { super.onResume(); AndroidPlatform.activity = WeakReference(this) }
}
