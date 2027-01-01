package io.github.luffy016.roottoreal.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.luffy016.roottoreal.RtrApp
import io.github.luffy016.roottoreal.focus.Focus
import io.github.luffy016.roottoreal.focus.FocusMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private val MODE_TEXT = mapOf(
    FocusMode.NORMAL to "Blocked apps show a block screen. Holding 5 s opens one anyway (logged).",
    FocusMode.STRICT to "No way past the block screen. Ending early means no focus XP.",
    FocusMode.IRON to "No way past the block screen. Ending early needs a 3-minute cooling-off and a typed phrase.",
)
private const val IRON_PHRASE = "I choose to stop"

@Composable
fun FocusScreen(modifier: Modifier, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(Focus.serviceEnabled(ctx)) }
    var active by remember { mutableStateOf(Focus.active(ctx)) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        enabled = Focus.serviceEnabled(ctx)
        scope.launch { Focus.finish(ctx); active = Focus.active(ctx) } // finalizes a session whose end passed
        onPauseOrDispose { }
    }
    Column(modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("BLOCK//IT", style = DataStyle, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close") }
        }
        val a = active
        when {
            a != null && a.running() -> Running(a.mode, a.endAt, a.id, enabled) { scope.launch { Focus.finish(ctx, it); active = Focus.active(ctx) } }
            !enabled -> Setup()
            else -> Configure { minutes, mode, apps -> scope.launch { Focus.start(ctx, minutes, mode, apps); active = Focus.active(ctx) } }
        }
    }
}

/** Separate, prominent disclosure before the system toggle (08 §7). */
@Composable
private fun Setup() {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("BLOCK//IT needs Accessibility access", style = MaterialTheme.typography.titleLarge)
        Text("BLOCK//IT uses Android's Accessibility service to cover the apps you chose (during a focus session, or with Earn your scroll on) and to send you back out of Reels and Shorts if you block them.")
        Text("Android lets it see what's on your screen. It only uses that to tell which app is in front and, in Instagram and YouTube, whether the Reels or Shorts player is open. It reads no text, keeps nothing, and only presses Back or Home for you. Nothing leaves your phone: this app has no internet access.")
        Text("You can turn it off any time in Settings → Accessibility.")
        Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, Modifier.fillMaxWidth()) { Text("I agree, open settings") }
        Text("If the switch is greyed out (\"Restricted setting\"), open App info, tap ⋮ and choose \"Allow restricted settings\", then try again.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        }, Modifier.fillMaxWidth()) { Text("Open App info") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Configure(onStart: (Int, FocusMode, Set<String>) -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { Focus.pickableApps(ctx) }
    var chosen by remember { mutableStateOf(Focus.chosenApps(ctx).intersect(apps.map { it.first }.toSet())) }
    var minutes by remember { mutableStateOf(50) }
    var mode by remember { mutableStateOf(FocusMode.NORMAL) }
    // Ticks once a second for the turn-off countdowns; a tap refreshes it at once.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val refresh = { now = System.currentTimeMillis() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Text("Always on", style = MaterialTheme.typography.labelLarge)
            GuardRow("Block Reels", "Instagram keeps working: messages, posts and stories. Open Reels and SWIGO sends you back.", "feed.reels", now, refresh)
            GuardRow("Block Shorts", "YouTube keeps working: search and normal videos. Open Shorts and SWIGO sends you back.", "feed.shorts", now, refresh)
            GuardRow("Earn your scroll", "Every day, the apps below ask for a quest first. One quest unlocks them for the day.", "earn", now, refresh)
            if (Focus.earn(ctx)) GuardRow("Strict", "No \"Open anyway\" on the earn screen.", "earnStrict", now, refresh)
            Text("Turning any of these off takes 3 minutes. TikTok is all short videos: block the whole app below.", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Duration", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(25, 50, 90, 120).forEach { m -> FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") }) }
            }
            Text("Mode", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusMode.entries.forEach { m -> FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) }) }
            }
            Text(MODE_TEXT.getValue(mode), style = MaterialTheme.typography.bodySmall)
            Button(onClick = { Focus.setChosenApps(ctx, chosen); onStart(minutes, mode, chosen) }, enabled = chosen.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text("Start · block ${chosen.size} app(s) for $minutes min") }
            Text("Apps to block (phone, messages, settings and keyboards can't be blocked)", style = MaterialTheme.typography.labelLarge)
        }
        items(apps, key = { it.first }) { (pkg, label) ->
            Row(Modifier.fillMaxWidth().toggleable(pkg in chosen, role = Role.Checkbox) { chosen = if (pkg in chosen) chosen - pkg else chosen + pkg; Focus.setChosenApps(ctx, chosen) },
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = pkg in chosen, onCheckedChange = null)
                Text(label)
            }
            HorizontalDivider()
        }
    }
}

/** A protection switch: on at once, off only after a 3-minute wait that a second tap cancels. */
@Composable
private fun GuardRow(title: String, sub: String, key: String, now: Long, onChange: () -> Unit) {
    val ctx = LocalContext.current
    val offAt = Focus.offAt(ctx, key)
    val on = Focus.guard(ctx, key) && offAt == null
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { Focus.setGuard(ctx, key, it); onChange() }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            val left = offAt?.let { maxOf(0L, (it - now) / 1000) }
            Text(if (left != null) "Turns off in %d:%02d. Tap to keep it on.".format(left / 60, left % 60) else sub, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun Running(mode: FocusMode, endAt: Long, id: Long, enforced: Boolean, onEnd: (String) -> Unit) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val blocked by remember(id) { (ctx.applicationContext as? RtrApp)?.repo?.blockCount(id) ?: flowOf(0) }.collectAsState(0)
    val left = maxOf(0, endAt - now) / 1000
    var confirm by remember { mutableStateOf(false) }
    var phrase by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("%d:%02d".format(left / 60, left % 60), style = DataStyle.copy(fontSize = DataStyle.fontSize * 3))
        Text("${mode.name.lowercase()} mode · $blocked blocked attempt(s)")
        if (!enforced) Text("Blocking is OFF: the Accessibility service was turned off. This session isn't enforced.", color = MaterialTheme.colorScheme.error)
        when (mode) {
            FocusMode.NORMAL -> TextButton(onClick = { onEnd("ended_early") }) { Text("End session") }
            FocusMode.STRICT -> if (!confirm) TextButton(onClick = { confirm = true }) { Text("End early…") } else Row {
                Text("End now? No focus XP for this session.", Modifier.weight(1f))
                TextButton(onClick = { onEnd("ended_early") }) { Text("End") }
            }
            FocusMode.IRON -> {
                val cool = Focus.coolStart(ctx)
                if (cool == 0L) TextButton(onClick = { Focus.beginCooldown(ctx); now = System.currentTimeMillis() }) { Text("Emergency exit…") }
                else {
                    val wait = maxOf(0, cool + Focus.IRON_COOLDOWN_MS - now) / 1000
                    if (wait > 0) Text("Cooling off: %d:%02d. Blocked apps stay blocked; the phone works normally.".format(wait / 60, wait % 60))
                    else {
                        OutlinedTextField(phrase, { phrase = it }, label = { Text("Type: $IRON_PHRASE") }, singleLine = true)
                        TextButton(onClick = { onEnd("emergency_exit") }, enabled = phrase.trim() == IRON_PHRASE) { Text("Stop session") }
                    }
                    TextButton(onClick = { Focus.cancelCooldown(ctx); now = System.currentTimeMillis() }) { Text("Keep focusing") }
                }
            }
        }
    }
}
