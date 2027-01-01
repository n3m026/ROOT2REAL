@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.Env

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_proud

import io.github.luffy016.rtr.plusDays
import io.github.luffy016.rtr.minusDays
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Castle
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.TodayUi
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.streakRecords
import io.github.luffy016.rtr.DayRecord
import io.github.luffy016.rtr.DayResult
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.Xp
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.delay

/** Everything achievements are judged on, derived from stored records (nothing extra is saved). */
data class GameStats(
    val xp: Int, val tasksDone: Int, val fullDays: Int, val bestStreak: Int, val correct: Int, val perfectDays: Int,
    val focusDone: Int, val focusMinutes: Int, val ironDone: Int, val comebacks: Int, val castles: Int, val castleTotal: Int,
    val rematchesWon: Int,
) { val level get() = Xp.level(xp) }

/** null until every record stream has loaded, so nothing fires on half-loaded data. */
@Composable
fun rememberGameStats(repo: Repo, ui: TodayUi): GameStats? {
    val e = ui.active.enrollment.id
    val xp by repo.xpFlow().collectAsState(null)
    val days by repo.daysFlow(e).collectAsState(null)
    val attempts by repo.attemptsFlow(e).collectAsState(null)
    val progress by repo.progressFlow(e).collectAsState(null)
    val focus by repo.focusFlow().collectAsState(null)
    val d = days ?: return null; val x = xp ?: return null; val at = attempts ?: return null; val p = progress ?: return null; val f = focus ?: return null
    return remember(x, d, at, p, f, ui) {
        val recs = ui.active.streakRecords(d, ui.mission.items.any { it.done })
        val ordered = d.sortedBy { it.logicalDate }
        val retryEnds = ui.active.plan.repeats.map { it.end.toString() }.toSet()
        val done = f.filter { it.endReason == "completed" }
        val cs = castles(ui.active, currentDay(ui), d)
        GameStats(
            xp = x.sumOf { it.amount },
            tasksDone = p.count { it.state == "COMPLETED" },
            fullDays = d.count { it.result == "COMPLETE" },
            bestStreak = Streaks.longest(recs, ui.active.settings.streak.freezes),
            correct = at.count { it.correct },
            perfectDays = at.groupBy { it.logicalDate }.count { (_, l) -> l.size >= 10 && l.all { it.correct } },
            focusDone = done.size,
            focusMinutes = done.sumOf { it.plannedMin },
            ironDone = done.count { it.mode == "IRON" },
            comebacks = ordered.zipWithNext().count { (a, b) -> a.result == "MISSED" && b.result == "COMPLETE" },
            castles = cs.count { it.state.conquered },
            castleTotal = cs.size,
            rematchesWon = d.count { it.logicalDate in retryEnds && it.result == "COMPLETE" },
        )
    }
}

class Achievement(val id: String, val title: String, val desc: String, val icon: ImageVector, val target: (GameStats) -> Int, val value: (GameStats) -> Int) {
    fun unlocked(s: GameStats) = value(s) >= target(s)
}

private fun a(id: String, title: String, desc: String, icon: ImageVector, target: Int, value: (GameStats) -> Int) = Achievement(id, title, desc, icon, { target }, value)

val ACHIEVEMENTS = listOf(
    a("first-quest", "First Quest", "Complete your first quest.", Icons.Filled.Flag, 1) { it.tasksDone },
    a("quests-50", "Questing", "Complete 50 quests.", Icons.Filled.TaskAlt, 50) { it.tasksDone },
    a("quests-250", "Quest Machine", "Complete 250 quests.", Icons.Filled.TaskAlt, 250) { it.tasksDone },
    a("floor-1", "Floor Cleared", "Finish every quest on a floor.", Icons.Filled.Stairs, 1) { it.fullDays },
    a("streak-3", "Kindling", "Keep a 3-day streak.", Icons.Filled.LocalFireDepartment, 3) { it.bestStreak },
    a("streak-7", "On Fire", "Keep a 7-day streak.", Icons.Filled.LocalFireDepartment, 7) { it.bestStreak },
    a("streak-30", "Inferno", "Keep a 30-day streak.", Icons.Filled.LocalFireDepartment, 30) { it.bestStreak },
    a("streak-100", "Eternal Flame", "Keep a 100-day streak.", Icons.Filled.LocalFireDepartment, 100) { it.bestStreak },
    a("level-5", "Rising", "Reach level 5.", Icons.Filled.MilitaryTech, 5) { it.level },
    a("level-10", "Seasoned", "Reach level 10.", Icons.Filled.MilitaryTech, 10) { it.level },
    a("level-20", "Champion", "Reach level 20.", Icons.Filled.MilitaryTech, 20) { it.level },
    a("xp-10k", "Treasure Hoard", "Earn 10,000 XP.", Icons.Filled.Diamond, 10_000) { it.xp },
    a("castle-1", "Conqueror", "Conquer your first castle.", Icons.Filled.Castle, 1) { it.castles },
    Achievement("castle-half", "Warlord", "Conquer half the castles.", Icons.Filled.Castle, { maxOf(1, it.castleTotal / 2) }) { it.castles },
    Achievement("castle-all", "Legend of the Realm", "Conquer every castle.", Icons.Filled.EmojiEvents, { maxOf(1, it.castleTotal) }) { it.castles },
    a("recall-100", "Sharp Mind", "Answer 100 practice questions right.", Icons.Filled.Psychology, 100) { it.correct },
    a("recall-1000", "Living Library", "Answer 1,000 practice questions right.", Icons.Filled.Psychology, 1000) { it.correct },
    a("perfect", "Flawless", "Get every practice question right in a day (10 or more).", Icons.Filled.Verified, 1) { it.perfectDays },
    a("focus-1", "Gates Sealed", "Finish a focus session.", Icons.Filled.Shield, 1) { it.focusDone },
    a("focus-600", "Deep Diver", "Focus for 10 hours in total.", Icons.Filled.Shield, 600) { it.focusMinutes },
    a("iron", "Iron Will", "Finish a focus session in Iron mode.", Icons.Filled.Lock, 1) { it.ironDone },
    a("comeback", "Comeback", "Clear a floor right after missing one.", Icons.Filled.Autorenew, 1) { it.comebacks },
    a("rematch", "Second Wind", "Win a boss gate rematch.", Icons.Filled.Bolt, 1) { it.rematchesWon },
)

@Composable
private fun Badge(a: Achievement, s: GameStats, size: Int = 64) {
    val on = a.unlocked(s)
    Box(Modifier.size(size.dp).background(if (on) Brush.radialGradient(listOf(Gold.copy(alpha = 0.35f), Card)) else Brush.linearGradient(listOf(Card, Card)), CircleShape)
        .border(2.dp, if (on) Gold else Border, CircleShape), contentAlignment = Alignment.Center) {
        Icon(a.icon, null, tint = if (on) Gold else Muted.copy(alpha = 0.6f), modifier = Modifier.size((size * 0.5f).dp))
    }
}

/** All achievements: unlocked ones glow, locked ones show how close you are. */
@Composable
fun TrophyHall(s: GameStats, modifier: Modifier, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var shown by remember { mutableStateOf<Achievement?>(null) }
    val got = ACHIEVEMENTS.count { it.unlocked(s) }
    LazyVerticalGrid(GridCells.Adaptive(minSize = 104.dp), modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Trophy hall", style = MaterialTheme.typography.headlineSmall)
                    Text("$got of ${ACHIEVEMENTS.size} achievements unlocked", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                TextButton(onClick = onClose) { Label("Close") }
            }
        }
        items(ACHIEVEMENTS, key = { it.id }) { a ->
            val on = a.unlocked(s)
            Column(Modifier.clickable { shown = a }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Badge(a, s)
                Text(a.title, style = MaterialTheme.typography.labelLarge, color = if (on) Ink else Muted, textAlign = TextAlign.Center,
                    maxLines = 2, modifier = Modifier.padding(top = 8.dp))
                if (!on) LinearProgressIndicator(progress = { a.value(s).toFloat() / a.target(s) }, Modifier.padding(top = 4.dp).size(56.dp, 4.dp),
                    color = Gold, trackColor = Border, drawStopIndicator = {})
            }
        }
    }
    shown?.let { a ->
        AlertDialog(onDismissRequest = { shown = null }, icon = { Badge(a, s, 80) },
            title = { Text(a.title, textAlign = TextAlign.Center) },
            text = { Text("${a.desc}\n\n" + if (a.unlocked(s)) "Unlocked." else "Progress: ${minOf(a.value(s), a.target(s))} of ${a.target(s)}", textAlign = TextAlign.Center) },
            confirmButton = { TextButton(onClick = { shown = null }) { Text("OK") } })
    }
}

/** Compact row for the Hero screen, opening the trophy hall. */
@Composable
fun TrophyRow(s: GameStats, onOpen: () -> Unit) {
    val got = ACHIEVEMENTS.filter { it.unlocked(s) }
    Card(Modifier.fillMaxWidth().padding(top = 16.dp).clickable(onClick = onOpen), shape = ContinuousShape(Radius.Medium), border = BorderStroke(1.dp, Border)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Trophy hall", style = MaterialTheme.typography.titleSmall, color = Gold)
                Text("${got.size} of ${ACHIEVEMENTS.size} unlocked", style = MaterialTheme.typography.titleMedium)
            }
            got.takeLast(3).forEach { Box(Modifier.padding(start = 8.dp)) { Badge(it, s, 40) } }
        }
    }
}

/**
 * Game moments shown over any tab: the level-up screen and achievement banners.
 * The first run only records what is already earned, so old progress doesn't flood you with pop-ups.
 */
@Composable
fun GameOverlays(repo: Repo, ui: TodayUi) {
    val s = rememberGameStats(repo, ui) ?: return
    val titles = ui.active.settings.scoring.levelTitles
    val prefs = store("ui")
    val haptics = LocalHapticFeedback.current

    var seenLevel by remember { mutableStateOf(prefs.getInt("level", 0)) }
    LaunchedEffect(s.level) { if (seenLevel == 0) { seenLevel = s.level; prefs.edit().putInt("level", s.level).apply() } }
    if (seenLevel in 1 until s.level) LevelUpScreen(s.level, rankFor(s.level, titles), rankFor(s.level, titles) != rankFor(seenLevel, titles)) {
        seenLevel = s.level; prefs.edit().putInt("level", s.level).apply()
    }

    // A boss gate cleared today gets its own moment, once per gate day.
    val m = ui.mission
    val req = m.items.filter { it.task.priority == "required" }
    val gateDay = (m.status as? io.github.luffy016.rtr.DayStatus.Journey)?.day
    var gateSeen by remember { mutableStateOf(prefs.getString("gateSeen", "")) }
    if (m.dayType == "assessment" && gateDay != null && req.isNotEmpty() && req.all { it.done } && gateSeen != m.date.toString()) {
        val phases = ui.active.roadmap.phases
        val stage = phases.firstOrNull { gateDay in it.fromDay..it.toDay }
        GateMoment(stage?.title ?: "Floor $gateDay", gateDay, stage?.let { st -> phases.firstOrNull { it.fromDay == st.toDay + 1 }?.title }) {
            gateSeen = m.date.toString(); prefs.edit().putString("gateSeen", gateSeen).apply()
        }
    }

    // Floor cleared (non-gate days): the encounter-defeated sequence, once per floor. Progress is already saved
    // by the tick that cleared it; this is presentation only, so interrupting it never loses or repeats anything.
    val floor = (m.status as? io.github.luffy016.rtr.DayStatus.Journey)?.day
    var floorSeen by remember { mutableStateOf(prefs.getString("floorSeen", "")) }
    val floorCleared = floor != null && m.dayType != "assessment" && req.isNotEmpty() && req.all { it.done }
    var floorReady by remember { mutableStateOf(false) }
    LaunchedEffect(floorCleared, m.date) {
        floorReady = false
        if (floorCleared && floorSeen != m.date.toString()) {
            io.github.luffy016.roottoreal.widget.Swigo.event("floor:${m.date}", "celebrating", io.github.luffy016.roottoreal.widget.Swigo.FLOOR_CLEARED, 4, mapOf("floor" to "$floor"))
            Env.platform.refreshWidget()
            delay(900) // let the quest's own completion animation finish first
            floorReady = true
        }
    }
    if (floorReady && floorCleared && floorSeen != m.date.toString()) {
        val xpToday by repo.xpFlow().collectAsState(emptyList())
        val earned = xpToday.filter { it.logicalDate == m.date.toString() }.sumOf { it.amount }
        val next by androidx.compose.runtime.produceState<String?>(null, m.date) {
            val t = repo.mission(ui.active, m.date.plusDays(1))
            val d = (t.status as? io.github.luffy016.rtr.DayStatus.Journey)?.day
            value = when {
                d == null -> null
                t.dayType == "assessment" -> "Next: floor $d is a boss gate"
                else -> "Next: floor $d, " + (t.items.firstOrNull()?.task?.title ?: "a new floor")
            }
        }
        // SWIGO's story moves on with cleared floors: a new chapter, or how far the next one is (the cliffhanger).
        val closed by repo.daysFlow(ui.active.enrollment.id).collectAsState(emptyList())
        val duration = ui.active.roadmap.roadmap!!.durationDays
        val cleared = closed.count { it.result == "COMPLETE" && it.logicalDate != m.date.toString() } + 1
        val unlocked = io.github.luffy016.roottoreal.hooks.Story.unlocked(cleared, duration)
        val seenChapters = io.github.luffy016.roottoreal.hooks.Hooks.state.collectAsState().value.chapters
        val story = when {
            unlocked > seenChapters -> "New chapter of SWIGO's story: \"${io.github.luffy016.roottoreal.hooks.Story.CHAPTERS[unlocked - 1].first}\" (Hero tab)"
            unlocked < io.github.luffy016.roottoreal.hooks.Story.CHAPTERS.size -> (io.github.luffy016.roottoreal.hooks.Story.unlockAt(unlocked, duration) - cleared).let { k ->
                "Next chapter of SWIGO's story in $k cleared floor${if (k == 1) "" else "s"}" }
            else -> null
        }
        FloorMoment(floor!!, earned, ui.active.settings.scoring.dayCompleteBonus, next, story) {
            floorSeen = m.date.toString(); prefs.edit().putString("floorSeen", floorSeen).apply()
            io.github.luffy016.roottoreal.hooks.Hooks.update { it.copy(chapters = maxOf(it.chapters, unlocked)) }
        }
    }

    // Streak milestones (7, 30, 100, 365 days): once each, on the day reached, after any floor or gate moment.
    val hooks by io.github.luffy016.roottoreal.hooks.Hooks.state.collectAsState()
    val dayRows by repo.daysFlow(ui.active.enrollment.id).collectAsState(null)
    val activeToday = m.items.any { it.done } || m.date.toString() in hooks.kept
    val streak = dayRows?.let { io.github.luffy016.rtr.Streaks.current(ui.active.streakRecords(it, activeToday), ui.active.settings.streak.freezes) } ?: 0
    val milestone = "$streak:${m.date}"
    val busy = (floorReady && floorCleared && floorSeen != m.date.toString()) || (m.dayType == "assessment" && req.isNotEmpty() && req.all { it.done } && gateSeen != m.date.toString())
    if (activeToday && streak in setOf(7, 30, 100, 365) && milestone !in hooks.moments && !busy)
        StreakMoment(streak, milestone = true) { io.github.luffy016.roottoreal.hooks.Hooks.update { it.copy(moments = it.moments + milestone) } }

    val unlocked = ACHIEVEMENTS.filter { it.unlocked(s) }.map { it.id }.toSet()
    var seen by remember { mutableStateOf(prefs.getStringSet("ach", null)?.toSet()) }
    LaunchedEffect(unlocked) { if (seen == null) { seen = unlocked; prefs.edit().putStringSet("ach", unlocked).apply() } }
    val next = seen?.let { known -> ACHIEVEMENTS.firstOrNull { it.id in unlocked && it.id !in known } }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(next?.id) {
        if (next == null) return@LaunchedEffect
        visible = true; haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        // The world remembers trophies too: SWIGO reacts on the widget and the Expedition Log records the date.
        prefs.edit().putString("achDate:${next.id}", ui.active.today().toString()).apply()
        io.github.luffy016.roottoreal.widget.Swigo.event("ach:${next.id}", "celebrating", io.github.luffy016.roottoreal.widget.Swigo.ACHIEVEMENT, 3, mapOf("title" to next.title))
        delay(3200); visible = false; delay(400)
        seen = seen.orEmpty() + next.id; prefs.edit().putStringSet("ach", seen).apply()
    }
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(visible && next != null, enter = slideInVertically { -it * 2 }, exit = slideOutVertically { -it * 2 } + fadeOut()) {
            next?.let { a ->
                Card(shape = ContinuousShape(Radius.Large), border = BorderStroke(1.dp, Gold), colors = CardDefaults.cardColors(containerColor = CardRaised)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        SwigoPortrait(Res.drawable.swigo_proud, 48.dp, float = false)
                        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text("Achievement unlocked", style = MaterialTheme.typography.labelLarge, color = Gold)
                            Text(a.title, style = MaterialTheme.typography.titleMedium)
                            Text(a.desc, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Badge(a, s, 44)
                    }
                }
            }
        }
    }
}

/**
 * Floor cleared: the mid-sized moment (quest float < floor < gate/level). SWIGO celebrates, the XP you really earned
 * today counts up, and the next floor comes into view. One tap continues.
 */
@Composable
fun FloorMoment(floor: Int, earnedToday: Int, dayBonus: Int, next: String?, story: String?, onDone: () -> Unit) =
    MomentScreen("Floor $floor cleared", Res.drawable.swigo_celebrating, onDone, accent = Emerald, button = "Onward") { pop ->
        Text("\"YATTA! Another one down!\"", style = MaterialTheme.typography.titleMedium, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        Box(Modifier.padding(top = 16.dp).graphicsLayer { scaleX = pop(); scaleY = pop() }) {
            CountingText(earnedToday, MaterialTheme.typography.displaySmall, Gold, format = { "+${grouped(it)} XP today" })
        }
        Text("+$dayBonus XP floor bonus lands when the day closes", style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center)
        next?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp)) }
        story?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Gold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp)) }
    }
