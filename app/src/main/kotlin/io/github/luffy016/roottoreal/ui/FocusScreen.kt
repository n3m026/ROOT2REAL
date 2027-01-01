package io.github.luffy016.roottoreal.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.luffy016.roottoreal.RtrApp
import io.github.luffy016.roottoreal.focus.Focus
import io.github.luffy016.roottoreal.focus.FocusMode
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_angry
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_curious
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_proud
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A mode is picked for what it costs to cheat, so the card says exactly that. */
private class ModeInfo(val name: String, val tag: String, val text: String)
private val MODES = mapOf(
    FocusMode.NORMAL to ModeInfo("Normal", "hold to sneak in", "Blocked apps get a wall. Holding 5 s gets you past it, and that's logged."),
    FocusMode.STRICT to ModeInfo("Strict", "no way in", "No way past the wall. Quit early and the session earns nothing."),
    FocusMode.IRON to ModeInfo("Iron", "no way out", "No way past the wall. Quitting takes a 3-minute cool-off and a typed phrase."),
)
private fun modeColor(m: FocusMode) = when (m) { FocusMode.NORMAL -> Emerald; FocusMode.STRICT -> Amber; FocusMode.IRON -> Crimson }
private const val IRON_PHRASE = "I choose to stop"

private class Won(val minutes: Int, val blocked: Int)

@Composable
fun FocusScreen(modifier: Modifier, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(Focus.serviceEnabled(ctx)) }
    var active by remember { mutableStateOf(Focus.active(ctx)) }
    var won by remember { mutableStateOf<Won?>(null) }
    val scope = rememberCoroutineScope()
    // Finalizes a session whose end passed (here, or earlier by the end alarm), then celebrates it once.
    val settle: () -> Unit = {
        scope.launch {
            Focus.finish(ctx); active = Focus.active(ctx)
            Focus.takeWon(ctx)?.let { (id, min) -> won = Won(min, (ctx.applicationContext as? RtrApp)?.repo?.blockCount(id)?.first() ?: 0) }
        }
    }
    LifecycleResumeEffect(Unit) {
        enabled = Focus.serviceEnabled(ctx)
        settle()
        onPauseOrDispose { }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Wordmark(Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close") }
        }
        val a = active
        when {
            a != null && a.running() -> Running(a.mode, a.startAt, a.endAt, a.id, enabled, settle) { scope.launch { Focus.finish(ctx, it); active = Focus.active(ctx) } }
            !enabled -> Setup()
            else -> Configure { minutes, mode, apps -> scope.launch { Focus.start(ctx, minutes, mode, apps); active = Focus.active(ctx) } }
        }
    }
    won?.let { w ->
        MomentScreen("Locked in", Res.drawable.swigo_celebrating, { won = null }, accent = Emerald,
            shareText = "${w.minutes} min locked in, ${blockedText(w.blocked).lowercase()} F*CK//DISTRACTIONS #ROOTTOREAL") { pop ->
            Text("${w.minutes} min", style = Numeral.copy(fontSize = 56.sp, lineHeight = 64.sp), color = Ink,
                modifier = Modifier.padding(top = 12.dp).graphicsLayer { scaleX = pop(); scaleY = pop() })
            Text(blockedText(w.blocked), style = MaterialTheme.typography.titleMedium, color = Gold, textAlign = TextAlign.Center)
            Text("SWIGO saw every minute of it.", style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun blockedText(n: Int) = when (n) { 0 -> "Nothing got through."; 1 -> "1 distraction blocked."; else -> "$n distractions blocked." }

/** The name, loud: the censor asterisk is its one spark of colour; the slashes match ROOT//TO//REAL. */
@Composable
private fun Wordmark(modifier: Modifier) = Text(buildAnnotatedString {
    append("F"); withStyle(SpanStyle(color = Ember)) { append("*") }; append("CK")
    withStyle(SpanStyle(color = Muted)) { append("//") }; append("DISTRACTIONS")
}, style = DataStyle.copy(fontSize = 17.sp), color = Ink, maxLines = 1, modifier = modifier)

/** Separate, prominent disclosure before the system toggle (08 §7). */
@Composable
private fun Setup() {
    val ctx = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SwigoPortrait(Res.drawable.swigo_curious, 96.dp, Modifier.align(Alignment.CenterHorizontally))
        Text("F*CK//DISTRACTIONS needs Accessibility access", style = MaterialTheme.typography.titleLarge)
        Text("F*CK//DISTRACTIONS uses Android's Accessibility service to cover the apps you chose (during a focus session, or with Earn your scroll on) and to send you back out of Reels and Shorts if you block them.")
        Text("Android lets it see what's on your screen. It only uses that to tell which app is in front and, in Instagram and YouTube, whether the Reels or Shorts player is open. It reads no text, keeps nothing, and only presses Back or Home for you. Nothing leaves your phone: this app has no internet access.")
        Text("You can turn it off any time in Settings → Accessibility.")
        Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, Modifier.fillMaxWidth()) { Text("I agree, open settings") }
        Text("If the switch is greyed out (\"Restricted setting\"), open App info, tap ⋮ and choose \"Allow restricted settings\", then try again.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
        }, Modifier.fillMaxWidth()) { Text("Open App info") }
    }
}

@Composable
private fun Configure(onStart: (Int, FocusMode, Set<String>) -> Unit) {
    val ctx = LocalContext.current
    // Reading every app's name takes a second or more on a full phone: done off the main thread, so the screen opens at once.
    val apps by produceState<List<Pair<String, String>>?>(null) { value = withContext(Dispatchers.IO) { Focus.pickableApps(ctx) } }
    var chosen by remember { mutableStateOf(Focus.chosenApps(ctx)) }
    LaunchedEffect(apps) { apps?.let { a -> chosen = chosen.intersect(a.map { it.first }.toSet()) } } // drops apps uninstalled since
    var minutes by remember { mutableIntStateOf(50) }
    var mode by remember { mutableStateOf(FocusMode.NORMAL) }
    var picking by remember { mutableStateOf(chosen.isEmpty()) }
    // Ticks once a second for the turn-off countdowns; a tap refreshes it at once.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val refresh = { now = System.currentTimeMillis() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { Scoreboard() }
        item {
            Section("Always on")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                GuardCard("Block Reels", "DMs and posts still work.", "feed.reels", now, refresh, Modifier.weight(1f).fillMaxHeight())
                GuardCard("Block Shorts", "Search and videos still work.", "feed.shorts", now, refresh, Modifier.weight(1f).fillMaxHeight())
            }
            GuardCard("Earn your scroll", "Your apps below wait each day until one quest is done.", "earn", now, refresh, Modifier.fillMaxWidth().padding(top = 10.dp))
            if (Focus.earn(ctx)) GuardCard("Strict", "No \"Open anyway\" on the earn screen.", "earnStrict", now, refresh, Modifier.fillMaxWidth().padding(top = 10.dp))
            Text("Turning any of these off takes 3 minutes. TikTok is all short videos: block the whole app below.",
                style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
        }
        item {
            Section("Lock in")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(25, 50, 90, 120).forEach { m -> Pill("$m min", minutes == m, Modifier.weight(1f)) { minutes = m } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusMode.entries.forEach { m -> ModeCard(m, mode == m, Modifier.weight(1f).fillMaxHeight()) { mode = m } }
            }
            Text(MODES.getValue(mode).text, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
            Ignite(minutes, chosen.size, Modifier.padding(top = 14.dp)) { Focus.setChosenApps(ctx, chosen); onStart(minutes, mode, chosen) }
        }
        item {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(ContinuousShape(Radius.Small)).clickable { picking = !picking }.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Apps to block", style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f))
                Text(if (chosen.isEmpty()) "none yet" else "${chosen.size} chosen", style = MaterialTheme.typography.labelLarge, color = if (chosen.isEmpty()) Amber else Gold)
                Icon(if (picking) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = if (picking) "Hide apps" else "Show apps", tint = Muted)
            }
            Text("Phone, messages, settings and keyboards can't be blocked.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(horizontal = 4.dp))
        }
        val list = apps
        if (picking && list == null) item { Text("Loading your apps…", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(4.dp)) }
        if (picking && list != null) items(list, key = { it.first }) { (pkg, label) ->
            AppRow(pkg, label, pkg in chosen) { chosen = if (pkg in chosen) chosen - pkg else chosen + pkg; Focus.setChosenApps(ctx, chosen) }
        }
    }
}

@Composable
private fun Section(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))

/** Every distraction stopped, counted for good: the number only goes up. */
@Composable
private fun Scoreboard() {
    val ctx = LocalContext.current
    var total by remember { mutableIntStateOf(Focus.dodgesTotal(ctx)) }
    var today by remember { mutableIntStateOf(Focus.dodgesToday(ctx)) }
    // Back from a dodge: the number counts up to the new total.
    LifecycleResumeEffect(Unit) {
        total = Focus.dodgesTotal(ctx); today = Focus.dodgesToday(ctx)
        onPauseOrDispose { }
    }
    val focused by produceState(0) {
        val repo = (ctx.applicationContext as? RtrApp)?.repo ?: return@produceState
        repo.focusMinutesOn(repo.logicalToday()).collect { value = it }
    }
    Tile(Modifier.fillMaxWidth(), glow = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SwigoPortrait(if (today > 0) Res.drawable.swigo_proud else Res.drawable.swigo_angry, 88.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                CountingText(total, Numeral.copy(fontSize = 44.sp, lineHeight = 52.sp), Gold)
                Text(if (total == 1) "distraction dodged" else "distractions dodged", style = MaterialTheme.typography.labelLarge, color = Muted)
                Text(when {
                    total == 0 -> "Block Reels or lock in below. Every stop counts."
                    focused > 0 -> "$today today, $focused min locked in"
                    else -> "$today today"
                }, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** A protection: on at once, off only after a 3-minute wait that a second tap cancels. */
@Composable
private fun GuardCard(title: String, sub: String, key: String, now: Long, onChange: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val offAt = Focus.offAt(ctx, key)
    val on = Focus.guard(ctx, key) && offAt == null
    val left = offAt?.let { maxOf(0L, (it - now) / 1000) }
    val shape = ContinuousShape(Radius.Medium)
    val source = remember { MutableInteractionSource() }
    Column(modifier.pressable(null, source).clip(shape)
        .background(if (on) Brush.verticalGradient(listOf(Emerald.copy(alpha = 0.16f), Card)) else SolidColor(Card))
        .border(1.dp, when { left != null -> Amber; on -> Emerald; else -> Border }, shape)
        .toggleable(on, source, ripple(), role = Role.Switch) { Focus.setGuard(ctx, key, it); onChange() }
        .padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Switch(checked = on, onCheckedChange = null)
        }
        Text(if (left != null) "Off in %d:%02d. Tap to keep it.".format(left / 60, left % 60) else sub,
            style = MaterialTheme.typography.bodySmall, color = if (left != null) Amber else Muted, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = ContinuousShape(Radius.Small)
    val source = remember { MutableInteractionSource() }
    Box(modifier.heightIn(min = 48.dp).pressable(null, source).clip(shape).background(if (selected) Gold else Card)
        .border(1.dp, if (selected) Gold else Border, shape).selectable(selected, source, ripple(), role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) Looks.look.onHighlight else Ink, maxLines = 1)
    }
}

@Composable
private fun ModeCard(m: FocusMode, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val info = MODES.getValue(m)
    val c = modeColor(m)
    val shape = ContinuousShape(Radius.Medium)
    val source = remember { MutableInteractionSource() }
    Column(modifier.pressable(null, source).clip(shape)
        .background(if (selected) Brush.verticalGradient(listOf(c.copy(alpha = 0.22f), Card)) else SolidColor(Card))
        .border(if (selected) 2.dp else 1.dp, if (selected) c else Border, shape)
        .selectable(selected, source, ripple(), role = Role.RadioButton, onClick = onClick).padding(12.dp)) {
        Text(info.name, style = MaterialTheme.typography.titleSmall, color = if (selected) c else Ink)
        Text(info.tag, style = MaterialTheme.typography.labelMedium, color = Muted)
    }
}

/** The one big button. It lights up once there's something to block. */
@Composable
private fun Ignite(minutes: Int, apps: Int, modifier: Modifier, onClick: () -> Unit) {
    val ready = apps > 0
    val haptics = LocalHapticFeedback.current
    val shape = ContinuousShape(Radius.Large)
    val source = remember { MutableInteractionSource() }
    val ink = if (ready) Looks.look.onHighlight else Muted
    Column(modifier.fillMaxWidth().heightIn(min = 64.dp).pressable(null, source).clip(shape)
        .background(if (ready) Brush.horizontalGradient(listOf(Ember, Gold)) else SolidColor(CardRaised))
        .clickable(source, ripple(), enabled = ready) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }
        .padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(if (ready) "Lock in for $minutes min" else "Pick the apps to block below", color = ink,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        if (ready) Text(if (apps == 1) "1 app goes dark" else "$apps apps go dark", style = MaterialTheme.typography.labelMedium, color = ink)
    }
}

@Composable
private fun AppRow(pkg: String, label: String, checked: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, pkg) { // off the main thread too, so scrolling the list doesn't stutter
        value = withContext(Dispatchers.IO) { runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    }
    Row(Modifier.fillMaxWidth().clip(ContinuousShape(Radius.Small)).toggleable(checked, role = Role.Checkbox) { onToggle() }.padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val bmp = icon
        if (bmp != null) Image(bmp, contentDescription = null, modifier = Modifier.size(36.dp)) else Spacer(Modifier.size(36.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
        Checkbox(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Running(mode: FocusMode, startAt: Long, endAt: Long, id: Long, enforced: Boolean, onZero: () -> Unit, onEnd: (String) -> Unit) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (now < endAt) { delay(1000); now = System.currentTimeMillis() }; onZero() }
    val blocked by remember(id) { (ctx.applicationContext as? RtrApp)?.repo?.blockCount(id) ?: flowOf(0) }.collectAsState(0)
    val left = maxOf(0, endAt - now) / 1000
    val still = rememberReducedMotion()
    val done = ((now - startAt).toFloat() / maxOf(1L, endAt - startAt)).coerceIn(0f, 1f)
    val sweep by animateFloatAsState(done, if (still) snap() else tween(1000, easing = LinearEasing), label = "ring")
    var confirm by remember { mutableStateOf(false) }
    var phrase by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The ring fills as the session is won; its glowing head is where you are.
        Box(Modifier.padding(top = 8.dp).size(272.dp), contentAlignment = Alignment.Center) {
            val ring = Gold; val track = Border
            Canvas(Modifier.fillMaxSize()) {
                val w = 12.dp.toPx(); val inset = w * 1.2f
                val tl = Offset(inset, inset); val s = Size(size.width - 2 * inset, size.height - 2 * inset)
                drawArc(track, 0f, 360f, false, tl, s, style = Stroke(w))
                drawArc(ring.copy(alpha = 0.25f), -90f, 360f * sweep, false, tl, s, style = Stroke(w * 2.2f, cap = StrokeCap.Round))
                drawArc(ring, -90f, 360f * sweep, false, tl, s, style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SwigoPortrait(Res.drawable.swigo_focused, 88.dp)
                Text("%d:%02d".format(left / 60, left % 60), style = Numeral.copy(fontSize = 44.sp, lineHeight = 52.sp), color = Ink)
                Text("${MODES.getValue(mode).name} mode", style = MaterialTheme.typography.labelLarge, color = modeColor(mode))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PopText("$blocked", Numeral.copy(fontSize = 32.sp, lineHeight = 40.sp), Gold)
            Text(if (blocked == 1) "distraction blocked" else "distractions blocked", style = MaterialTheme.typography.titleSmall, color = Ink,
                modifier = Modifier.padding(start = 8.dp))
        }
        Text(if (blocked == 0) "Nothing has got through. Keep it that way." else "Every block is a win. Stay till zero.",
            style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
        if (!enforced) Text("Blocking is OFF: the Accessibility service was turned off. This session isn't enforced.", color = MaterialTheme.colorScheme.error)
        when (mode) {
            FocusMode.NORMAL, FocusMode.STRICT -> if (!confirm) TextButton(onClick = { confirm = true }) { Text("End early", color = Muted) }
                else Quit(onKeep = { confirm = false }) { onEnd("ended_early") }
            FocusMode.IRON -> {
                val cool = Focus.coolStart(ctx)
                if (cool == 0L) TextButton(onClick = { Focus.beginCooldown(ctx); now = System.currentTimeMillis() }) { Text("Emergency exit", color = Muted) }
                else Tile(Modifier.fillMaxWidth(), accent = Crimson, radius = Radius.Medium) {
                    val wait = maxOf(0, cool + Focus.IRON_COOLDOWN_MS - now) / 1000
                    if (wait > 0) Text("Cooling off: %d:%02d. Blocked apps stay blocked; the phone works normally.".format(wait / 60, wait % 60), color = Ink)
                    else {
                        OutlinedTextField(phrase, { phrase = it }, label = { Text("Type: $IRON_PHRASE") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = { onEnd("emergency_exit") }, enabled = phrase.trim() == IRON_PHRASE) { Text("Stop session") }
                    }
                    Button(onClick = { Focus.cancelCooldown(ctx); now = System.currentTimeMillis() }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Label("Keep focusing") }
                }
            }
        }
    }
}

/** The quit moment: what's lost is said plainly, and staying is the big button. */
@Composable
private fun Quit(onKeep: () -> Unit, onQuit: () -> Unit) = Tile(Modifier.fillMaxWidth(), accent = Crimson, radius = Radius.Medium) {
    Text("Quit now? Early ends earn no focus XP, and your blocked apps open again.", style = MaterialTheme.typography.bodyMedium, color = Ink)
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = onKeep, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Background)) { Label("Keep going") }
        TextButton(onClick = onQuit) { Label("Quit", Crimson) }
    }
}
