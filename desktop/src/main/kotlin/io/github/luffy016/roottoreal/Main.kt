package io.github.luffy016.roottoreal

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.mascot
import io.github.luffy016.roottoreal.ui.Looks
import org.jetbrains.compose.resources.painterResource

/** Desktop entry point: one phone-shaped window with the same app as on Android and iOS. */
fun main() {
    Env.install(DesktopPlatform())
    val repo = Repo(desktopDatabase())
    Looks.load()
    application {
        val vm = remember { AppViewModel(repo) }
        LaunchedEffect(Unit) { DesktopReminders.run(repo) }
        Window(
            onCloseRequest = ::exitApplication,
            title = "ROOT//TO//REAL",
            icon = painterResource(Res.drawable.mascot),
            state = rememberWindowState(width = 460.dp, height = 900.dp),
        ) { App(vm) }
    }
}
