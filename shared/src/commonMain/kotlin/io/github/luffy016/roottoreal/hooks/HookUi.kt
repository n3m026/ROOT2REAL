package io.github.luffy016.roottoreal.hooks

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.luffy016.roottoreal.data.Active
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.SimClock
import io.github.luffy016.roottoreal.nowMs
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_comeback
import io.github.luffy016.roottoreal.res.swigo_disappointed
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_happy
import io.github.luffy016.roottoreal.res.swigo_proud
import io.github.luffy016.roottoreal.res.swigo_sleepy
import io.github.luffy016.roottoreal.ui.Amber
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.CardRaised
import io.github.luffy016.roottoreal.ui.ContinuousShape
import io.github.luffy016.roottoreal.ui.Ember
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Ink
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.SwigoPortrait
import io.github.luffy016.roottoreal.ui.Tile
import io.github.luffy016.rtr.MissionItem
import io.github.luffy016.rtr.plusDays
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.time.Duration

/** Time left in today's logical day (it ends at the plan's day start, 04:00 by default). */
fun Active.dayLeft(): Duration = LocalDateTime(today().plusDays(1), plan.dayStartsAt).toInstant(zone) - SimClock.now()

/** "3h 12m", "45m". */
fun Duration.short(): String = inWholeMinutes.coerceAtLeast(0).let { m -> if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }

private val WOOD = Color(0xFF7A4A2A)
private val EPIC = Color(0xFF6A46B8)
private val METAL = Color(0xFFE9B949)

/** A treasure chest, drawn: the lid swings open with a glow. The week chest is purple. */
@Composable
fun ChestIcon(open: Boolean, big: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val lift by animateFloatAsState(if (open) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 300f), label = "lid")
    Canvas(modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        if (lift > 0f) drawCircle(Brush.radialGradient(listOf(METAL.copy(alpha = 0.55f * lift), Color.Transparent), Offset(w / 2, h * 0.5f), w * 0.6f), w * 0.6f, Offset(w / 2, h * 0.5f))
        val body = if (big) EPIC else WOOD
        val cr = CornerRadius(w * 0.06f)
        drawRoundRect(body, Offset(w * 0.12f, h * 0.48f), Size(w * 0.76f, h * 0.42f), cr)
        drawRect(METAL, Offset(w * 0.12f, h * 0.48f), Size(w * 0.76f, h * 0.06f))
        listOf(0.24f, 0.7f).forEach { x -> drawRect(METAL, Offset(w * x, h * 0.48f), Size(w * 0.06f, h * 0.42f)) }
        rotate(-35f * lift, Offset(w * 0.12f, h * 0.48f)) {
            drawRoundRect(body, Offset(w * 0.12f, h * 0.26f), Size(w * 0.76f, h * 0.24f), CornerRadius(w * 0.12f))
            drawRect(METAL, Offset(w * 0.12f, h * 0.44f), Size(w * 0.76f, h * 0.05f))
        }
        drawCircle(METAL, w * 0.07f, Offset(w / 2, h * 0.6f))
    }
}

/**
 * The chest queue, one at a time over any screen: tap to open, see what's inside, tap again (or wait) to put it
 * away. Chests from widget ticks wait here until the app opens.
 */
@Composable
fun ChestOverlay(modifier: Modifier = Modifier) {
    val s by Hooks.state.collectAsState()
    val chest = s.chests.firstOrNull() ?: return
    var open by remember(s.chests.size, chest) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    fun putAway() = Hooks.update { it.copy(chests = it.chests.drop(1)) }
    LaunchedEffect(open) { if (open) { delay(6000); putAway() } }
    Box(modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Card(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "Put away" else "Open chest") {
            if (open) putAway() else { open = true; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
        }, shape = ContinuousShape(Radius.Large), border = BorderStroke(1.dp, if (chest.kind == "week") EPIC else METAL),
            colors = CardDefaults.cardColors(containerColor = CardRaised)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                ChestIcon(open, chest.kind == "week", 64.dp)
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(when (chest.kind) { "week" -> "Week chest!"; "bonus" -> "Bonus chest!"; else -> "Quest chest" },
                        style = MaterialTheme.typography.titleMedium, color = if (chest.kind == "week") Gold else Ink)
                    if (!open) Text("Tap to open" + if (s.chests.size > 1) " · ${s.chests.size - 1} more waiting" else "", style = MaterialTheme.typography.bodySmall, color = Muted)
                    else chest.rewards.forEach { r ->
                        Text(Rewards.words(r), style = MaterialTheme.typography.titleSmall, color = if (r.type == "item" || r.type == "double") Gold else Emerald)
                    }
                }
            }
        }
    }
}

/** Seven slots that fill with each active day; the seventh holds the big chest. A missed day empties them. */
@Composable
fun RewardsTile(repo: Repo, active: Active, missionKey: Any, streak: Int, activeToday: Boolean, onShop: () -> Unit, modifier: Modifier = Modifier) {
    val s by Hooks.state.collectAsState()
    val filled = if (activeToday && streak > 0) (streak - 1) % 7 + 1 else streak % 7
    val bonus by produceState<Pair<Rewards.Bonus, Int>?>(null, missionKey, s.kept.size) { value = repo.bonus(active) }
    var now by remember { mutableLongStateOf(nowMs()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = nowMs() } }
    Tile(modifier.fillMaxWidth(), radius = Radius.Medium) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Week chest", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Row(Modifier.clickable(role = Role.Button, onClickLabel = "Open the shop", onClick = onShop).padding(4.dp)
                .semantics(mergeDescendants = true) { contentDescription = "${s.coins} coins, ${s.freezes} streak freezes. Shop" },
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Toll, null, tint = METAL, modifier = Modifier.size(18.dp))
                Text("${s.coins}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 4.dp))
                if (s.freezes > 0) {
                    Icon(Icons.Filled.AcUnit, null, tint = Color(0xFF8FD0FF), modifier = Modifier.padding(start = 8.dp).size(16.dp))
                    Text("${s.freezes}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 2.dp))
                }
                Text("Shop", style = MaterialTheme.typography.labelLarge, color = Gold, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Row(Modifier.padding(top = 8.dp).semantics(mergeDescendants = true) { contentDescription = "$filled of 7 days toward the week chest" },
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(6) { i -> Box(Modifier.size(20.dp).background(if (i < filled) Ember else Border, CircleShape)) }
            ChestIcon(open = filled >= 7, big = true, size = 32.dp)
        }
        bonus?.let { (b, n) ->
            val done = n >= b.goal
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Bonus: ${b.title}", style = MaterialTheme.typography.bodySmall, color = if (done) Emerald else Ink, modifier = Modifier.weight(1f))
                Text(if (done) "done" else (if (b.goal > 1) "$n/${b.goal} · " else "") + "ends in ${active.dayLeft().short()}",
                    style = MaterialTheme.typography.labelMedium, color = if (done) Emerald else Muted)
            }
        }
        if (s.doubleUntil > now) Text("Double XP: ${((s.doubleUntil - now) / 60_000).coerceAtLeast(1)} more minutes", style = MaterialTheme.typography.labelLarge,
            color = Gold, modifier = Modifier.padding(top = 4.dp))
    }
}

/** The signed pledge, small: shown again when you slip. */
@Composable
fun PledgeQuote(p: Pledge, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().border(1.dp, Border, ContinuousShape(Radius.Small)).padding(8.dp)) {
        Text("\"${p.text}\"", style = MaterialTheme.typography.bodyMedium, color = Ink)
        Signature(p.strokes, Modifier.fillMaxWidth(0.5f).aspectRatio(3f).padding(top = 4.dp))
        Text("Signed " + (LocalDate.Formats.ISO.parseOrNull(p.date)?.let { "${io.github.luffy016.roottoreal.ui.shortDate(it)}, ${it.year}" } ?: p.date),
            style = MaterialTheme.typography.labelMedium, color = Muted)
    }
}

/**
 * SWIGO misses you. One missed day: he's waiting at the door and the streak can come back. Longer: it's getting dusty.
 * A week: he stopped the reminders. Then, on the next Monday or 1st, a fresh start. Always with a one-tap way back.
 */
@Composable
fun MissYouCard(away: Int, stake: Int, lastActive: LocalDate?, today: LocalDate, onSprint: () -> Unit, onRestart: () -> Unit, modifier: Modifier = Modifier) {
    val pledge = Hooks.state.collectAsState().value.pledge
    val offer = away > 7 && lastActive != null && today >= Nudges.offerDate(lastActive)
    var confirm by remember { mutableStateOf(false) }
    val dusty = away in 2..7 && !offer
    val pose = when { away == 1 -> Res.drawable.swigo_comeback; offer -> Res.drawable.swigo_happy; away >= 7 -> Res.drawable.swigo_sleepy; else -> Res.drawable.swigo_disappointed }
    val title = when { away == 1 -> "Comeback day"; offer -> "Fresh start"; away >= 7 -> "I stopped the reminders"; else -> "It's getting dusty in here" }
    val body = when {
        away == 1 && stake > 0 -> "One quest or 10 minutes of focus brings back your $stake-day streak."
        away == 1 -> "One quest starts a new streak. I waited at the door."
        offer -> when { today.day == 1 -> "New month, clean slate. "; today.dayOfWeek == kotlinx.datetime.DayOfWeek.MONDAY -> "New week, clean slate. "; else -> "Clean slate. " } +
            "Pick up where you left off, or start the plan again from today."
        away >= 7 -> "They weren't working, so I went quiet. I'm still here, and so is your plan."
        else -> "$away days away. 5 minutes is enough to start again."
    }
    Tile(modifier.fillMaxWidth(), accent = Amber.copy(alpha = 0.6f), radius = Radius.Medium) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SwigoPortrait(pose, 72.dp, float = false, dusty = dusty)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        pledge?.let { PledgeQuote(it, Modifier.padding(top = 8.dp)) }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onSprint) { Label("Start 5 min") }
            if (offer) TextButton(onClick = { confirm = true }) { Label("Start again today") }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Start the plan again today?") },
        text = { Text("Day 1 starts today. Your current run, its XP and its history are kept.") },
        confirmButton = { TextButton(onClick = { confirm = false; onRestart() }) { Label("Start again") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Label("Cancel") } },
    )
}

/** The default pledge: the plan's daily minutes until its last day. */
fun defaultPledge(a: Active): String {
    val end = a.schedule.dateOf(a.roadmap.roadmap!!.durationDays, a.plan)
    val month = end.month.name.lowercase().replaceFirstChar { it.uppercase() }
    return "I'll put in ${a.settings.profile.dailyMinutes ?: 60} minutes a day until $month ${end.day}, ${end.year}."
}

/** Day 1: make it a promise. Shown until signed or skipped. */
@Composable
fun PledgeCard(active: Active, modifier: Modifier = Modifier) {
    val s by Hooks.state.collectAsState()
    if (s.pledge != null || s.pledgeSkipped) return
    var signing by remember { mutableStateOf(false) }
    Tile(modifier.fillMaxWidth(), accent = Gold.copy(alpha = 0.6f), radius = Radius.Medium) {
        Text("Make it a promise", style = MaterialTheme.typography.titleMedium)
        Text("Sign a short pledge with your finger. If you slip, SWIGO shows it to you again.", style = MaterialTheme.typography.bodySmall, color = Muted)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { signing = true }) { Label("Sign my pledge") }
            TextButton(onClick = { Hooks.update { it.copy(pledgeSkipped = true) } }) { Label("Not now") }
        }
    }
    if (signing) PledgeDialog(defaultPledge(active), active.today()) { signing = false }
}

@Composable
fun PledgeDialog(initial: String, today: LocalDate, onClose: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val strokes = remember { mutableStateListOf<List<Float>>() }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(Modifier.fillMaxWidth().padding(16.dp), shape = ContinuousShape(Radius.Large), colors = CardDefaults.cardColors(containerColor = CardRaised)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("My pledge", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(text, { text = it.take(160) }, Modifier.fillMaxWidth(), label = { Text("In your own words") })
                Text("Sign below", style = MaterialTheme.typography.labelLarge, color = Muted)
                SignaturePad(strokes, Modifier.fillMaxWidth().aspectRatio(3f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(enabled = strokes.isNotEmpty() && text.isNotBlank(), onClick = {
                        Hooks.update { it.copy(pledge = Pledge(text.trim(), strokes.toList(), today.toString())) }; onClose()
                    }) { Label("Sign") }
                    TextButton(onClick = { strokes.clear() }) { Label("Clear") }
                    TextButton(onClick = onClose) { Label("Cancel") }
                }
            }
        }
    }
}

/** Finger signature; each stroke is saved as x,y pairs from 0 to 1, so it redraws at any size. */
@Composable
private fun SignaturePad(strokes: MutableList<List<Float>>, modifier: Modifier) {
    var size by remember { mutableStateOf(IntSize(1, 1)) }
    var current by remember { mutableStateOf(emptyList<Float>()) }
    fun norm(o: Offset) = listOf((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f))
    Box(modifier.border(1.dp, Border, ContinuousShape(Radius.Small)).onSizeChanged { size = it }
        .semantics { contentDescription = "Signature pad: draw your signature with a finger" }
        .pointerInput(Unit) {
            detectDragGestures(onDragStart = { current = norm(it) }, onDragEnd = { if (current.size >= 4) strokes += current; current = emptyList() },
                onDragCancel = { current = emptyList() }) { change, _ -> current = current + norm(change.position) }
        }) {
        Signature(strokes + listOf(current), Modifier.fillMaxSize())
    }
}

@Composable
fun Signature(strokes: List<List<Float>>, modifier: Modifier) {
    val ink = Ink
    Canvas(modifier) { strokes.forEach { drawStroke(it, ink) } }
}

private fun DrawScope.drawStroke(s: List<Float>, color: Color) {
    if (s.size < 4) return
    val p = Path().apply {
        moveTo(s[0] * size.width, s[1] * size.height)
        for (i in 2 until s.size - 1 step 2) lineTo(s[i] * size.width, s[i + 1] * size.height)
    }
    drawPath(p, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * "Start 5 min": a tiny first step on the next quest, from a notification, the missing-you card or F*CK//DISTRACTIONS.
 * Five minutes, then "+5" to keep going; ten minutes keep the day (the minimum day), so the streak is safe.
 */
@Composable
fun SprintScreen(quest: MissionItem?, modifier: Modifier, onKeep: () -> Unit, onQuestDone: () -> Unit, onClose: () -> Unit) {
    val startedAt = remember { nowMs() }
    var minutes by remember { mutableIntStateOf(5) }
    var now by remember { mutableLongStateOf(startedAt) }
    var kept by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(500); now = nowMs() } }
    val elapsed = ((now - startedAt) / 1000).toInt()
    val left = (minutes * 60 - elapsed).coerceAtLeast(0)
    LaunchedEffect(elapsed >= 600) { if (elapsed >= 600 && !kept) { kept = true; onKeep() } }
    val manual = quest != null && !quest.done && quest.task.completion.mode !in setOf("checklist", "recite")
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        SwigoPortrait(if (left == 0 || kept) Res.drawable.swigo_proud else Res.drawable.swigo_focused, 140.dp)
        Text(quest?.task?.title ?: "Today's floor", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.displaySmall, color = Gold,
            modifier = Modifier.semantics { contentDescription = "${left / 60} minutes ${left % 60} seconds left" })
        Text(when {
            kept -> "Day kept. Your streak is safe."
            left == 0 -> "Nice. 5 more minutes keeps the day?"
            else -> "Just 5 minutes. Start anywhere."
        }, color = if (kept) Emerald else Muted, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { minutes += 5 }) { Label("+5 min") }
            if (manual) Button(onClick = { onQuestDone(); onClose() }) { Label("Quest done") }
        }
        TextButton(onClick = onClose) { Label(if (left == 0 || kept) "Done" else "Stop") }
    }
}

/** After a quest: the next one opens by itself in 5 seconds, unless cancelled. Counts with delays, so it works with animations off. */
@Composable
fun AutoplayBar(title: String, onGo: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    var left by remember(title) { mutableIntStateOf(5) }
    LaunchedEffect(title) { while (left > 0) { delay(1000); left-- }; onGo() }
    Card(modifier.fillMaxWidth().heightIn(min = 56.dp), shape = ContinuousShape(Radius.Medium), border = BorderStroke(1.dp, Gold),
        colors = CardDefaults.cardColors(containerColor = CardRaised)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).border(2.dp, Gold, CircleShape), contentAlignment = Alignment.Center) {
                Text("$left", style = MaterialTheme.typography.titleMedium, color = Gold)
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text("Next quest", style = MaterialTheme.typography.labelMedium, color = Muted)
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            TextButton(onClick = onCancel) { Label("Cancel") }
        }
    }
}
