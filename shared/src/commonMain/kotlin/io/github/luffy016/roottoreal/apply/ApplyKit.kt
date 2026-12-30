package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.lerp
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.reachedMilestone
import io.github.luffy016.roottoreal.ui.ContinuousShape
import io.github.luffy016.roottoreal.ui.Looks
import io.github.luffy016.roottoreal.ui.focusRing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.apply.Codes
import io.github.luffy016.apply.Event
import io.github.luffy016.apply.EventState
import io.github.luffy016.apply.EventType
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.apply.events
import io.github.luffy016.apply.remindersOn
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_curious
import io.github.luffy016.roottoreal.ui.Amber
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Ink
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.SwigoPortrait
import io.github.luffy016.roottoreal.ui.Tile
import io.github.luffy016.roottoreal.ui.friendlyDate
import io.github.luffy016.rtr.today
import kotlinx.datetime.LocalDate

// Small pieces shared by the tracker's screens.

/** Bumped when a milestone is reached; the tracker shows a confetti burst. */
internal object Celebrate { var burst by mutableIntStateOf(0) }

/** Every change from the tracker's screens goes through here: saved at once (optimistic), confetti on a milestone. */
internal fun edit(f: (Tracker) -> Tracker) {
    val before = TrackerStore.load()
    TrackerStore.update(f)
    val after = TrackerStore.load()
    if (before != null && after != null && reachedMilestone(before, after)) Celebrate.burst++
}

/** Removals and bulk changes: applied at once, with an Undo toast instead of an "are you sure?" dialog. */
/** A message with Undo that isn't a tracker change: (message, on Undo, when it can no longer be undone). */
internal val LocalToast = staticCompositionLocalOf<(String, () -> Unit, () -> Unit) -> Unit> { { _, _, expire -> expire() } }
internal val LocalUndo = staticCompositionLocalOf<(String, (Tracker) -> Tracker) -> Unit> { { _, f -> edit(f) } }

@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
internal val LocalAnim = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** "Hochschule Bonn-Rhein-Sieg (H-BRS)" -> "H-BRS", "TU Chemnitz" -> "TUC", "JMU Würzburg" -> "JMU", "Technische Hochschule Musterberg" -> "THM". */
internal fun initials(name: String): String {
    Regex("""\(([^)]{2,7})\)""").find(name)?.let { return it.groupValues[1] }
    val words = name.split(' ', '-').filter { it.isNotBlank() && it.lowercase() !in setOf("of", "the", "and", "for", "für", "de", "der", "an", "am", "in") }
    val first = words.firstOrNull() ?: return "?"
    if (first.length >= 3 && first.all { it.isUpperCase() }) return first.take(5)
    return words.joinToString("") { w -> if (w.length in 2..4 && w.all { it.isUpperCase() }) w else w.first().uppercase() }.take(4)
}

/** A steady colour per university, so its badge looks the same everywhere. */
internal fun uniColor(id: String): Color = customColor(io.github.luffy016.apply.CustomEvent.COLORS[(id.hashCode() and 0x7fffffff) % 6])

/** The university's initials on its colour: the offline stand-in for a logo. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun UniBadge(name: String, id: String, size: Dp = 48.dp) {
    val c = uniColor(id)
    val shape = ContinuousShape(Radius.Small)
    val shared = LocalShared.current; val anim = LocalAnim.current
    // The badge flies from the list row to the page header (and back): the same university, visibly.
    val travel = if (shared != null && anim != null) with(shared) { Modifier.sharedElement(rememberSharedContentState("badge-$id"), anim) } else Modifier
    Box(travel.size(size).clip(shape).background(c.copy(alpha = 0.18f)).border(1.dp, c.copy(alpha = 0.5f), shape),
        contentAlignment = Alignment.Center) {
        Text(initials(name), color = c, fontWeight = FontWeight.Bold, maxLines = 1,
            style = if (size >= 64.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.labelLarge)
    }
}

/** A progress ring with its percentage inside. */
@Composable
internal fun Ring(fraction: Float, size: Dp = 96.dp, color: Color = Gold, label: String = "${(fraction * 100).toInt()}%") {
    Box(Modifier.size(size).semantics { contentDescription = "$label complete" }, contentAlignment = Alignment.Center) {
        val track = Border
        Canvas(Modifier.size(size)) {
            val w = size.toPx() * 0.11f
            val box = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(label, style = if (size >= 90.dp) io.github.luffy016.roottoreal.ui.Numeral.copy(fontSize = 24.sp, lineHeight = 32.sp) else MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** A ring split into parts (done, started, not started). */
@Composable
internal fun Donut(parts: List<Pair<Int, Color>>, size: Dp = 120.dp, center: String) {
    val total = parts.sumOf { it.first }.coerceAtLeast(1)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        val track = Border
        Canvas(Modifier.size(size)) {
            val w = size.toPx() * 0.12f
            val box = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            var start = -90f
            parts.forEach { (n, c) ->
                val sweep = 360f * n / total
                if (n > 0) drawArc(c, start, sweep, false, Offset(w / 2, w / 2), box, style = Stroke(w))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("overall", style = MaterialTheme.typography.labelSmall, color = Muted)
        }
    }
}

/** A thin bar for "x of y". */
@Composable
internal fun Bar(done: Int, total: Int, color: Color = if (total > 0 && done == total) Emerald else Gold, modifier: Modifier = Modifier.fillMaxWidth()) {
    Box(modifier.height(8.dp).clip(RoundedCornerShape(3.dp)).background(Border)) {
        if (total > 0 && done > 0) Box(Modifier.fillMaxWidth(done / total.toFloat()).height(8.dp).clip(RoundedCornerShape(3.dp)).background(color))
    }
}

/** A round tick: fills and draws its check when done. 48dp to tap, 24dp to see. */
@Composable
internal fun TickCircle(done: Boolean, what: String, onToggle: () -> Unit) {
    val p by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "tick")
    val source = remember { MutableInteractionSource() }
    val ink = Looks.look.onHighlight; val hue = Gold; val muted = Muted
    Box(Modifier.size(48.dp).clip(CircleShape).focusRing(source, CircleShape).clickable(source, ripple(bounded = false, radius = 24.dp), onClick = onToggle)
        .semantics { role = Role.Checkbox; contentDescription = what; stateDescription = if (done) "done" else "not done" },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val r = size.minDimension / 2
            drawCircle(hue.copy(alpha = p), r)
            drawCircle(lerp(muted, hue, p), r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            if (p > 0.01f) {
                val path = Path().apply { moveTo(size.width * 0.28f, size.height * 0.52f); lineTo(size.width * 0.44f, size.height * 0.68f); lineTo(size.width * 0.74f, size.height * 0.36f) }
                val m = PathMeasure().apply { setPath(path, false) }
                val part = Path(); m.getSegment(0f, m.length * p.coerceIn(0f, 1f), part, true)
                drawPath(part, ink, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}

/** Urgency in words, not just a number: the exact count sits next to it. */

@Composable
internal fun DayBadge(d: Int) {
    val c = when { d <= 3 -> Crimson; d <= 14 -> Amber; else -> Gold }
    // The colour says how urgent; the words say when.
    Text(when { d < 0 -> "Overdue"; d == 0 -> "Today"; d == 1 -> "Tomorrow"; else -> "$d days" }, style = MaterialTheme.typography.labelMedium, color = c, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.background(c.copy(alpha = 0.14f), ContinuousShape(Radius.Small)).padding(horizontal = 8.dp, vertical = 4.dp))
}

/** A status chip that opens a menu of the allowed values. */
@Composable
internal fun StatusPicker(current: String, options: List<String>, color: (String) -> Color = ::statusColor, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        val source = remember { MutableInteractionSource() }
        Box(Modifier.clip(ContinuousShape(Radius.Small)).focusRing(source, ContinuousShape(Radius.Small)).clickable(source, ripple()) { open = true }
            .semantics { contentDescription = "Status: ${label(current)}. Change" }) {
            // The new status swaps in, so the change is seen, not just applied.
            AnimatedContent(current, transitionSpec = { (fadeIn(tween(180)) + scaleIn(initialScale = 0.9f)) togetherWith fadeOut(tween(120)) }, label = "status") { Chip(label(it) + " ▾", color(it)) }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(label(o)) }, onClick = { open = false; if (o != current) onPick(o) }) }
        }
    }
}

@Composable
internal fun Chip(text: String, color: Color) = Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1,
    modifier = Modifier.background(color.copy(alpha = 0.14f), ContinuousShape(Radius.Small)).padding(horizontal = 8.dp, vertical = 8.dp))

/** A section heading inside a page. */
@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = modifier.padding(top = 8.dp))

/** "NOT_STARTED" -> "Not started", "VPD_RECEIVED" -> "VPD received". */
internal fun label(code: String) = if (code == "NA" || code == "NOT_APPLICABLE") "Not needed"
    else code.split('_').mapIndexed { i, w -> if (w in ACRONYMS) w else if (i == 0) w.lowercase().replaceFirstChar { it.uppercase() } else w.lowercase() }.joinToString(" ")
private val ACRONYMS = setOf("VPD", "APS", "MOI", "CV", "LOR", "OD", "IELTS")

/** Dates in the tracker span years: show the year unless it's this one. */
internal fun day(d: LocalDate): String = if (d.year == today().year) friendlyDate(d) else "${friendlyDate(d)}, ${d.year}"

internal fun statusColor(s: String) = when (s) {
    in Codes.COMPLETE -> Emerald; "IN_PROGRESS", "DRAFTING" -> Amber; "MISSING" -> Crimson; else -> Muted
}
internal fun appColor(s: String) = when (s) {
    "ADMITTED" -> Emerald; "REJECTED", "ACTION_NEEDED" -> Crimson; "SUBMITTED", "INTERVIEW_TEST" -> Gold; "SKIPPED" -> Muted; else -> Amber
}
internal fun stateColor(s: EventState) = when (s) { EventState.OVERDUE_MISSED -> Crimson; EventState.ACTIVE_NAG -> Amber; EventState.UPCOMING -> Muted; EventState.DONE -> Emerald }

internal fun eventLine(e: Event, today: LocalDate): String {
    val d = daysBetween(today, e.date)
    val whenText = when { d == 0 -> "today"; d > 0 -> "in $d ${if (d == 1) "day" else "days"}"; else -> "${-d} days ago" }
    val what = if (e.type == EventType.CUSTOM) day(e.date) else "${e.type.label} ${day(e.date)}"
    return "$what, $whenText" + when { e.state != EventState.OVERDUE_MISSED -> ""; e.type == EventType.CUSTOM -> " · tick it when done"; else -> " · update the status" }
}

/** The Quests tile: what's next in the applications, one tap from the tracker. */
@Composable
fun NextApplicationTile(modifier: Modifier, onOpen: () -> Unit) {
    val t = TrackerStore.tracker.collectAsState().value ?: return
    val today = today()
    val next = t.events(today).firstOrNull { it.state != EventState.DONE && it.state != EventState.UPCOMING }
        ?: t.events(today).firstOrNull { it.state != EventState.DONE } ?: return
    val d = daysBetween(today, next.date)
    val (ready, total) = next.uni?.let { t.readiness(it.id) } ?: (0 to 0)
    Tile(modifier.fillMaxWidth(), radius = Radius.Medium, accent = if (d <= 3) Crimson else if (next.type == EventType.HARD_DEADLINE && d <= 14) Amber else null, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SwigoPortrait(Res.drawable.swigo_curious, 44.dp, float = false)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(next.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text((if (d < 0) "overdue, update it" else if (d == 0) "today" else if (d == 1) "tomorrow" else "in $d days") +
                    if (total > 0) " · $ready/$total docs" else "", style = MaterialTheme.typography.bodySmall, color = if (d <= 3) Crimson else Muted)
            }
        }
    }
}

/** One notification's worth: the title and lines for [day], or null when there's nothing to say. */
fun applyDigest(day: LocalDate): Pair<String, String>? {
    val r = TrackerStore.load()?.remindersOn(day).orEmpty()
    if (r.isEmpty()) return null
    val title = if (r.size == 1) r.first().text.substringBefore(":") + ": reminder" else "${r.size} application reminders"
    return title to r.sortedByDescending { it.urgent }.joinToString("\n") { "• " + it.text }
}
