package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.Env

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.mascot
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_curious

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Castle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.AppViewModel
import io.github.luffy016.roottoreal.TodayUi
import io.github.luffy016.roottoreal.data.Active
import io.github.luffy016.roottoreal.data.DayRecordEntity
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.Phase
import kotlin.random.Random

/**
 * A castle's place in the world, derived from real progress only. [code] is how the world remembers it between visits.
 * Uncharted lies beyond the next region; Discovered is the next one; Mastered = conquered with every floor cleared.
 */
enum class CastleState(val code: Char) {
    MASTERED('M'), CONQUERED('C'), LOST('X'), CURRENT('P'), DISCOVERED('D'), UNCHARTED('U');
    val conquered get() = this == MASTERED || this == CONQUERED
    val ahead get() = this == DISCOVERED || this == UNCHARTED
}

/** One stage of the journey as a castle; its gate days are the boss fights. [bossInDays]: next uncleared gate of the current castle. */
data class Castle(val phase: Phase, val gates: List<Int>, val cleared: Int, val state: CastleState, val bossInDays: Long? = null) {
    val total get() = phase.toDay - phase.fromDay + 1
    val bossApproaching get() = state == CastleState.CURRENT && bossInDays != null && bossInDays in 0..3
}

/** What changed since the map was last seen (pure, tested): newly conquered, mastered or discovered castles. */
fun worldChanges(memory: String, now: List<CastleState>): List<Pair<Int, CastleState>> =
    if (memory.isEmpty()) emptyList() else now.mapIndexedNotNull { i, s ->
        val o = memory.getOrNull(i) ?: return@mapIndexedNotNull null
        when {
            s == CastleState.MASTERED && o != 'M' -> i to s
            s == CastleState.CONQUERED && o != 'C' && o != 'M' -> i to s
            (s == CastleState.DISCOVERED || s == CastleState.CURRENT) && o == 'U' -> i to s
            else -> null
        }
    }

/** Journey day the learner is on: 0 before the start, durationDays + 1 once the journey is over. */
fun currentDay(ui: TodayUi): Int = when (val s = ui.mission.status) {
    is DayStatus.Journey -> s.day
    is DayStatus.Maintenance -> ui.active.roadmap.roadmap!!.durationDays + 1
    DayStatus.NotStarted -> 0
    DayStatus.Paused -> 0 // shortcut: pauses have no UI yet; give Paused its own day if they get one
}

fun castles(a: Active, current: Int, records: List<DayRecordEntity>): List<Castle> {
    val n = a.roadmap.roadmap!!.durationDays
    val won = setOf("COMPLETE", "REST", "BEFORE_ENROLLMENT")
    val cleared = records.filter { it.result in won }.mapNotNull { it.day }.toSet()
    val phases = a.roadmap.phases.ifEmpty { listOf(Phase("journey", "The journey", 1, n)) }
    val here = phases.indexOfFirst { current in it.fromDay..it.toDay }.let { if (it >= 0) it else if (current > n) phases.size else -1 }
    val today = a.today()
    return phases.mapIndexed { i, p ->
        val range = p.fromDay..p.toDay
        val gates = range.filter(a.schedule::isGate)
        val state = when {
            current in range -> CastleState.CURRENT
            current > p.toDay -> when {
                !gates.all { it in cleared } -> CastleState.LOST
                range.all { it in cleared } -> CastleState.MASTERED
                else -> CastleState.CONQUERED
            }
            i == here + 1 -> CastleState.DISCOVERED
            else -> CastleState.UNCHARTED
        }
        val boss = if (state == CastleState.CURRENT) gates.firstOrNull { it >= current && it !in cleared } else null
        Castle(p, gates, range.count { it in cleared }, state,
            boss?.let { io.github.luffy016.rtr.daysBetween(today, a.schedule.dateOf(it, a.plan)) })
    }
}

private const val ROW = 200f   // dp between castles
private const val TOP = 70f    // dp above the first castle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldMap(vm: AppViewModel, ui: TodayUi, modifier: Modifier) {
    // Wait for the real records: deriving castles from a half-loaded list would make the world "remember" a false state.
    val loaded by vm.repo.daysFlow(ui.active.enrollment.id).collectAsState(null)
    val records = loaded ?: return Box(modifier.fillMaxSize())
    val current = currentDay(ui)
    val list = castles(ui.active, current, records)
    val here = list.indexOfFirst { it.state == CastleState.CURRENT }.takeIf { it >= 0 }
        ?: if (current > 0) list.lastIndex else 0
    val conquered = list.count { it.state.conquered }
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    // The world remembers: compare with what the map looked like last time, celebrate what changed, once.
    val worldPrefs = store("ui")
    val nowCode = list.map { it.state.code }.joinToString("")
    val changes = remember(nowCode) { worldChanges(worldPrefs.getString("world", "").orEmpty(), list.map { it.state }) }
    var shownChanges by remember(nowCode) { mutableStateOf(changes) }
    LaunchedEffect(nowCode) {
        changes.firstOrNull()?.let { (i, s) ->
            val name = list[i].phase.title
            if (s.conquered) io.github.luffy016.roottoreal.widget.Swigo.event("castle:$i:${s.code}", "proud", io.github.luffy016.roottoreal.widget.Swigo.CASTLE_CONQUERED, 12, mapOf("castle" to name))
            else io.github.luffy016.roottoreal.widget.Swigo.event("region:$i", "curious", io.github.luffy016.roottoreal.widget.Swigo.REGION_FOUND, 6, mapOf("castle" to name))
            Env.platform.refreshWidget()
        }
        worldPrefs.edit().putString("world", nowCode).apply() // persisted before any animation: replays can't repeat it
    }

    // The hero travels from the castle it was last seen at to the current one.
    val prefs = store("ui")
    val travel = remember { Animatable(prefs.getInt("map_castle", here).toFloat()) }
    LaunchedEffect(here) {
        travel.animateTo(here.toFloat(), tween(1800, easing = FastOutSlowInEasing))
        prefs.edit().putInt("map_castle", here).apply()
    }
    // Read only in the draw layer (graphicsLayer), so the map isn't recomposed every frame.
    val bob = rememberInfiniteTransition(label = "bob").animateFloat(-6f, 6f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "b")
    val still = rememberReducedMotion()
    val today = ui.active.today()
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    // Wait for the first layout (maxValue > 0); scrolling earlier is clamped to 0 and the map opens at the entrance.
    LaunchedEffect(scroll.maxValue > 0) { if (scroll.maxValue > 0) with(density) { scroll.scrollTo(((TOP + ROW * here - 160f).coerceAtLeast(0f)).dp.roundToPx()) } }

    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("World map", style = MaterialTheme.typography.headlineSmall)
            Text("$conquered of ${list.size} castles conquered · tap a castle to see its floors", color = Muted, style = MaterialTheme.typography.bodySmall)
            // SWIGO announces what changed in the world since your last visit.
            androidx.compose.animation.AnimatedVisibility(shownChanges.isNotEmpty()) {
                shownChanges.firstOrNull()?.let { (i, s) ->
                    Tile(Modifier.fillMaxWidth().padding(top = 8.dp), accent = if (s.conquered) Gold else Border, radius = Radius.Medium, onClick = { shownChanges = emptyList() }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SwigoPortrait(if (s.conquered) Res.drawable.swigo_celebrating else Res.drawable.swigo_curious, 56.dp, float = false)
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(when (s) { CastleState.MASTERED -> "Mastered!"; CastleState.CONQUERED -> "Castle conquered!"; else -> "New region discovered" },
                                    style = MaterialTheme.typography.titleMedium, color = if (s.conquered) Gold else Ink)
                                Text(when (s) {
                                    CastleState.MASTERED -> "${list[i].phase.title}: every floor cleared. It shines forever now."
                                    CastleState.CONQUERED -> "${list[i].phase.title} is yours. Its banner stays up for good."
                                    else -> "${list[i].phase.title} comes out of the fog. Tap to keep going."
                                }, style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                        }
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(scroll)) {
            val w = maxWidth.value
            fun cx(i: Int) = w * if (i % 2 == 0) 0.3f else 0.7f
            fun cy(i: Int) = TOP + ROW * i
            val height = TOP + ROW * list.size
            Canvas(Modifier.fillMaxWidth().height(height.dp)) {
                val px = density.density
                // Scenery: faint stars, seeded so the map never reshuffles.
                val rnd = Random(42)
                repeat((height / 12).toInt()) {
                    drawCircle(Ink.copy(alpha = 0.04f + rnd.nextFloat() * 0.08f), radius = (0.6f + rnd.nextFloat() * 1.4f) * px,
                        center = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height))
                }
                for (i in 0 until list.lastIndex) {
                    val a = Offset(cx(i) * px, cy(i) * px); val b = Offset(cx(i + 1) * px, cy(i + 1) * px)
                    val midY = (a.y + b.y) / 2
                    val path = Path().apply { moveTo(a.x, a.y); cubicTo(a.x, midY, b.x, midY, b.x, b.y) }
                    val walked = i < here
                    val fog = list[i + 1].state == CastleState.UNCHARTED
                    // Walked road glows; the road into the fog fades out.
                    drawPath(path, when { walked -> Gold.copy(alpha = 0.85f); fog -> Border.copy(alpha = 0.35f); else -> Border }, style = Stroke(
                        width = (if (walked) 6f else 4f) * px, cap = StrokeCap.Round,
                        pathEffect = if (walked) null else PathEffect.dashPathEffect(floatArrayOf(10f * px, 12f * px)),
                    ))
                }
            }
            // Decoration between castles, on the side the path isn't.
            list.indices.forEach { i ->
                val icon = if (i % 3 == 0) Icons.Filled.Terrain else Icons.Filled.Forest
                Icon(icon, null, tint = Border, modifier = Modifier.offset((w - cx(i) - 18f).dp, (cy(i) + ROW / 2 - 18f).dp).size(36.dp))
            }
            list.forEachIndexed { i, c ->
                val final = i == list.lastIndex
                Box(Modifier.offset((cx(i) - 44f).dp, (cy(i) - 44f).dp).entrance(i)) { CastleNode(c, celebrate = changes.any { it.first == i }) { open = i } }
                Column(Modifier.offset((cx(i) - 85f).dp, (cy(i) + 50f).dp).width(170.dp)
                    .background(Background.copy(alpha = 0.85f), RoundedCornerShape(Radius.Small)).padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    // Where am I, and where am I going (the last castle).
                    if (c.state == CastleState.CURRENT || final) Text(if (c.state == CastleState.CURRENT) "You are here" else "Destination",
                        style = MaterialTheme.typography.labelLarge, color = if (c.state == CastleState.CURRENT) Background else Gold,
                        modifier = Modifier.padding(bottom = 2.dp).background(if (c.state == CastleState.CURRENT) Gold else Background, RoundedCornerShape(Radius.Small))
                            .padding(horizontal = 8.dp, vertical = 1.dp))
                    Text(if (c.state == CastleState.UNCHARTED) "Uncharted lands" else c.phase.title, style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center, maxLines = 2, color = if (c.state.ahead) Muted else Ink)
                    Text(when (c.state) {
                        CastleState.MASTERED -> "Mastered"
                        CastleState.CONQUERED -> "Conquered"
                        CastleState.CURRENT -> if (c.bossApproaching) "Boss approaching" else "${c.cleared} of ${c.total} floors"
                        CastleState.LOST -> "Gate fell"
                        CastleState.DISCOVERED -> "${c.total} floors ahead"
                        CastleState.UNCHARTED -> "Beyond the fog"
                    }, style = MaterialTheme.typography.labelMedium, color = if (c.bossApproaching) Crimson else stateColor(c.state))
                    // The boss of this stage, with a countdown on the current one.
                    val boss = c.gates.lastOrNull()
                    if (boss != null && (c.state == CastleState.CURRENT || c.state == CastleState.DISCOVERED)) {
                        val inDays = c.bossInDays
                        Text("Boss: floor $boss" + if (c.state == CastleState.CURRENT && inDays != null) when (inDays) { 0L -> ", today"; 1L -> ", tomorrow"; else -> ", in $inDays days" } else "",
                            style = MaterialTheme.typography.labelMedium, color = Crimson)
                    }
                }
            }
            // The mascot stands beside the castle it's at, flying along the road when it moves on.
            if (list.isNotEmpty()) {
                val t = travel.value.coerceIn(0f, list.lastIndex.toFloat())
                val i = t.toInt().coerceAtMost(maxOf(0, list.lastIndex - 1)); val f = t - i
                val (mx, my) = if (list.size == 1) cx(0) to cy(0) else bezier(cx(i), cy(i), cx(i + 1), cy(i + 1), f)
                Image(painterResource(Res.drawable.mascot), contentDescription = "You",
                    modifier = Modifier.offset((mx + if (i % 2 == 0) 34f else -110f).dp, (my - 86f).dp).size(76.dp)
                        .graphicsLayer { translationY = if (still) 0f else bob.value * this.density })
            }
        }
    }
    open?.let { i ->
        val c = list[i]
        ModalBottomSheet(onDismissRequest = { open = null }, containerColor = Card) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.Castle, null, tint = stateColor(c.state), modifier = Modifier.size(32.dp))
                    Column {
                        Text(c.phase.title, style = MaterialTheme.typography.titleLarge)
                        Text("${c.cleared} of ${c.total} floors cleared · ${when (c.gates.size) { 0 -> "no boss gate"; 1 -> "boss gate on floor ${c.gates[0]}"; else -> "${c.gates.size} boss gates" }}",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
                c.phase.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            }
            FloorList(vm, ui, c.phase.fromDay..c.phase.toDay, Modifier.padding(top = 8.dp))
        }
    }
}

private fun stateColor(s: CastleState) = when (s) {
    CastleState.MASTERED -> Gold
    CastleState.CONQUERED -> Emerald
    CastleState.CURRENT -> Gold
    CastleState.LOST -> Crimson
    CastleState.DISCOVERED, CastleState.UNCHARTED -> Muted
}

private fun bezier(ax: Float, ay: Float, bx: Float, by: Float, t: Float): Pair<Float, Float> {
    val my = (ay + by) / 2; val u = 1 - t
    val x = u * u * u * ax + 3 * u * u * t * ax + 3 * u * t * t * bx + t * t * t * bx
    val y = u * u * u * ay + 3 * u * u * t * my + 3 * u * t * t * my + t * t * t * by
    return x to y
}

/** A castle: its look is its history. Conquered ones stay lit for good; uncharted ones sit in fog. */
@Composable
private fun CastleNode(c: Castle, celebrate: Boolean, onClick: () -> Unit) {
    val color = if (c.bossApproaching) Crimson else stateColor(c.state)
    val pulseAnim = rememberInfiniteTransition(label = "pulse").animateFloat(0.25f, 0.7f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "p")
    val still = rememberReducedMotion()
    val pulse by remember { derivedStateOf { if (still) 0.5f else pulseAnim.value } } // read in draw only
    // One-time reveal for a castle that changed since the last visit: a pop and a ring that spreads out.
    val reveal = remember { Animatable(if (celebrate && !still) 0f else 1f) }
    LaunchedEffect(celebrate) { if (celebrate && !still) reveal.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    val fog = c.state == CastleState.UNCHARTED
    Box(Modifier.size(88.dp).clickable(onClick = onClick)
        .graphicsLayer { val r = reveal.value; val pop = if (r < 1f) 0.7f + 0.45f * kotlin.math.sin(r * kotlin.math.PI.toFloat()) + 0.3f * r else 1f; scaleX = pop; scaleY = pop; alpha = if (fog) 0.55f else 1f }
        .semantics { contentDescription = "${if (fog) "Uncharted castle" else c.phase.title}, ${c.state.name.lowercase()}" + if (c.bossApproaching) ", boss approaching" else "" },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(88.dp)) {
            val r = reveal.value
            if (r < 1f) drawCircle(color.copy(alpha = 0.5f * (1f - r)), radius = size.minDimension / 2 * (0.6f + r))
            if (c.state == CastleState.CURRENT) drawCircle(color.copy(alpha = pulse * 0.35f), radius = size.minDimension / 2)
            drawCircle(if (c.state.conquered) DoneSurface else Card, radius = size.minDimension / 2 - 6.dp.toPx())
            val stroke = 5.dp.toPx(); val inset = 6.dp.toPx()
            val arcSize = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(Border.copy(alpha = if (fog) 0.4f else 1f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            val sweep = if (c.state.conquered) 360f else 360f * c.cleared / c.total
            if (sweep > 0) drawArc(color, -90f, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Icon(Icons.Filled.Castle, null, tint = when { fog -> Muted.copy(alpha = 0.35f); c.state == CastleState.DISCOVERED -> Muted; else -> color }, modifier = Modifier.size(40.dp))
        when (c.state) {
            CastleState.MASTERED -> Icon(Icons.Filled.WorkspacePremium, null, tint = Gold, modifier = Modifier.align(Alignment.TopEnd).size(26.dp)
                .background(Background, CircleShape).padding(3.dp))
            CastleState.CONQUERED -> Icon(Icons.Filled.Flag, null, tint = Emerald, modifier = Modifier.align(Alignment.TopEnd).size(26.dp)
                .background(Background, CircleShape).padding(3.dp))
            CastleState.DISCOVERED -> Icon(Icons.Filled.Lock, null, tint = Muted, modifier = Modifier.align(Alignment.BottomEnd).size(24.dp)
                .background(Background, CircleShape).border(1.dp, Border, CircleShape).padding(4.dp))
            CastleState.UNCHARTED -> Text("?", style = MaterialTheme.typography.titleMedium, color = Muted, modifier = Modifier.align(Alignment.BottomEnd)
                .size(24.dp).background(Background, CircleShape), textAlign = TextAlign.Center)
            else -> {}
        }
    }
}
