package io.github.luffy016.roottoreal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.nowMs
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_proud
import kotlinx.coroutines.delay
import io.github.luffy016.roottoreal.hooks.keepDay

/**
 * Focus session where other apps can't be blocked (desktop, iOS without Screen Time): a timer and SWIGO watching.
 * Android shows F*CK//DISTRACTIONS instead.
 */
@Composable
fun PlainFocusScreen(modifier: Modifier, onClose: () -> Unit) {
    var minutes by remember { mutableStateOf(50) }
    var endsAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(nowMs()) }
    LaunchedEffect(endsAt) { while (endsAt > 0 && now < endsAt) { delay(500); now = nowMs() } }
    val running = endsAt > 0 && now < endsAt
    val done = endsAt > 0 && now >= endsAt
    // A finished session of 10+ minutes keeps the day for the streak (the minimum day).
    val repo = io.github.luffy016.roottoreal.LocalRepo.current
    LaunchedEffect(done) { if (done && minutes >= 10) repo.active()?.let { repo.keepDay(it) } }
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        SwigoPortrait(if (done) Res.drawable.swigo_proud else Res.drawable.swigo_focused, 140.dp)
        when {
            done -> Text("Session done. Sugoi, Boss!", style = MaterialTheme.typography.headlineSmall)
            running -> {
                val left = ((endsAt - now) / 1000).coerceAtLeast(0)
                Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.displaySmall, color = Gold)
                Text("Close everything else. I'm watching!", color = Muted)
            }
            else -> {
                Text("Focus session", style = MaterialTheme.typography.headlineSmall)
                Text("Put your phone away and close other windows. One block, then a break.", color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(25, 50, 90).forEach { m -> FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") }) }
                }
                Button(onClick = { now = nowMs(); endsAt = now + minutes * 60_000L }) { Text("Start") }
            }
        }
        OutlinedButton(onClick = onClose) { Label(if (running) "Stop" else "Close") }
    }
}
