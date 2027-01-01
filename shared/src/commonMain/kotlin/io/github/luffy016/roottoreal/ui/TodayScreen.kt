package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_pat
import io.github.luffy016.roottoreal.res.swigo_proud
import io.github.luffy016.roottoreal.res.swigo_sleepy

import io.github.luffy016.rtr.minusDays
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.TodayUi
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.streakRecords
import io.github.luffy016.roottoreal.data.record
import io.github.luffy016.roottoreal.hooks.AutoplayBar
import io.github.luffy016.roottoreal.hooks.Hooks
import io.github.luffy016.roottoreal.hooks.MissYouCard
import io.github.luffy016.roottoreal.hooks.PledgeCard
import io.github.luffy016.roottoreal.hooks.RewardsTile
import io.github.luffy016.roottoreal.hooks.dayLeft
import io.github.luffy016.roottoreal.hooks.short
import io.github.luffy016.rtr.plusDays
import androidx.compose.material.icons.filled.HourglassBottom
import kotlinx.coroutines.launch
import io.github.luffy016.rtr.DayRecord
import io.github.luffy016.rtr.DayResult
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.MissionItem
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.TaskState
import io.github.luffy016.rtr.Xp
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

@Composable
fun TodayScreen(ui: TodayUi, repo: Repo, modifier: Modifier, onState: (MissionItem, TaskState) -> Unit, onCheck: (MissionItem, String) -> Unit, onFocus: () -> Unit,
    openQuest: String? = null, onQuestOpened: () -> Unit = {},
    onJournal: (String, Int) -> Unit = { _, _ -> }, onCamp: (Boolean, Int) -> Unit = { _, _ -> }, onBreakCamp: () -> Unit = {}, onApply: () -> Unit = {},
    onShop: () -> Unit = {}, onSprint: () -> Unit = {}, onRestart: () -> Unit = {}, onScreenTime: () -> Unit = {}) {
    val m = ui.mission
    val total = ui.active.roadmap.roadmap!!.durationDays
    // null until loaded: no "LV 1, 0 XP" flash while the records arrive.
    val xpRows by repo.xpFlow().collectAsState(null)
    val dayRows by repo.daysFlow(ui.active.enrollment.id).collectAsState(null)
    val xp = xpRows ?: return SkeletonList(modifier)
    val days = dayRows ?: return SkeletonList(modifier)
    val xpTotal = xp.sumOf { it.amount }
    val doneToday = m.items.any { it.done }
    val hooks by Hooks.state.collectAsState()
    // A day kept by 10 minutes of focus counts like a done quest for the streak.
    val activeToday = doneToday || m.date.toString() in hooks.kept
    val streak = Streaks.current(ui.active.streakRecords(days, doneToday), ui.active.settings.streak.freezes)
    // What one quest today keeps: the streak so far, or the one a comeback day brings back.
    val stake = if (activeToday) streak else (Streaks.current(ui.active.streakRecords(days, true), ui.active.settings.streak.freezes) - 1).coerceAtLeast(0)
    val (away, lastActive) = Hooks.away(days.map { it.record() }, hooks.kept)
    val titles = ui.active.settings.scoring.levelTitles

    val floor = when (val s = m.status) {
        is DayStatus.Journey -> "Floor ${s.day} of $total"
        is DayStatus.Maintenance -> "Dungeon cleared · keeping sharp"
        DayStatus.Paused -> "Resting at camp"
        DayStatus.NotStarted -> "The gates open ${friendlyDate(ui.active.plan.startDate)}"
    }
    val counted = m.items.filter { it.task.priority == "required" }
    val done = counted.count { it.done }
    val left = counted.filter { !it.done && it.state != TaskState.SKIPPED }
    val cleared = counted.isNotEmpty() && left.isEmpty()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // A quest tapped on the widget opens expanded here.
    LaunchedEffect(openQuest) { if (openQuest != null) { open = openQuest; onQuestOpened() } }
    val phase = (m.status as? DayStatus.Journey)?.let { s -> ui.active.roadmap.phases.firstOrNull { s.day in it.fromDay..it.toDay }?.title }
    // A few words under the gems: they already show how many are done.
    val status = when {
        counted.isEmpty() -> "Nothing required today"
        cleared -> "Floor cleared"
        done == 0 -> "${counted.size} quests · about ${duration(left.sumOf { it.task.durationMinutes })}"
        else -> "${left.size} to go · about ${duration(left.sumOf { it.task.durationMinutes })}"
    }
    val attempt = (m.status as? DayStatus.Journey)?.attempt ?: 0
    val dayNote = if (attempt > 0) (if (m.dayType == "assessment") "Boss rematch: your second try" else "Retraining before the rematch") else when (m.dayType) {
        "review" -> "Review floor: recap the week"
        "assessment" -> "Boss gate: prove this stage"
        "buffer" -> "Safe room: catch up"
        "rest" -> "Camp day: rest"
        else -> null
    }
    val progress by animateFloatAsState(if (counted.isEmpty()) 0f else done.toFloat() / counted.size, tween(600), label = "floor")

    // The next thing to conquer is lifted to the top; the rest keep their order.
    val next = m.items.firstOrNull { !it.done && it.state != TaskState.SKIPPED && it.state != TaskState.LOCKED && it.task.priority == "required" }
        ?: m.items.firstOrNull { !it.done && it.state != TaskState.SKIPPED && it.state != TaskState.LOCKED }
    val ordered = listOfNotNull(next) + m.items.filter { it !== next }
    val pause by androidx.compose.runtime.produceState<io.github.luffy016.roottoreal.data.PauseEntity?>(null, ui) { value = repo.activePause(ui.active, ui.active.today()) }
    var camp by rememberSaveable { mutableStateOf(false) }
    val now = io.github.luffy016.roottoreal.data.SimClock.now().toLocalDateTime(ui.active.zone)
    val beat = companionBeat(m.status !is DayStatus.NotStarted, m.status is DayStatus.Maintenance, m.dayType, attempt, done, counted.size, cleared,
        days.any { it.logicalDate == m.date.minusDays(1).toString() && it.result == "MISSED" }, now.hour,
        paused = m.status is DayStatus.Paused,
        bossInDays = (m.status as? DayStatus.Journey)?.day?.let { d -> ((d + 1)..minOf(d + 3, total)).firstOrNull(ui.active.schedule::isGate)?.let { (it - d).toLong() } })

    // The cliffhanger: once the floor is cleared, a look at tomorrow.
    val tomorrow by androidx.compose.runtime.produceState<String?>(null, cleared, m.date) {
        if (!cleared) return@produceState
        val t = repo.mission(ui.active, m.date.plusDays(1))
        val d = (t.status as? DayStatus.Journey)?.day ?: return@produceState
        value = "Tomorrow: " + if (t.dayType == "assessment") "floor $d is a boss gate" else "floor $d, " + (t.items.firstOrNull()?.task?.title ?: "a new floor")
    }
    // Autoplay: after a quest, the next one opens by itself in 5 seconds unless cancelled (Settings can turn it off).
    val autoplay = remember { io.github.luffy016.roottoreal.store("ui").getBoolean("autoplay", true) }
    var justDone by remember { mutableStateOf<String?>(null) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tick: (MissionItem, TaskState) -> Unit = { item, to -> onState(item, to); justDone = if (to == TaskState.COMPLETED && autoplay) item.instanceKey else null }

    // Confetti when the last quest of the floor is ticked (not when opening an already cleared day).
    var wasCleared by remember { mutableStateOf(cleared) }
    var burst by remember { mutableStateOf(0) }
    LaunchedEffect(cleared) { if (cleared && !wasCleared) burst++; wasCleared = cleared }
    Box(modifier.fillMaxWidth()) {
    LazyColumn(Modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            val boss = m.dayType == "assessment"
            val level = Xp.level(xpTotal)
            val tilt = remember { Tilt() }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // The one loud thing: the floor number carved on glass over a soft light; today's quests are gems that light up.
                Box(Modifier.fullBleed(16.dp).fillMaxWidth().entrance(0)) {
                    AmbientLight(Modifier.matchParentSize())
                    val shape = ContinuousShape(Radius.Large)
                    Column(Modifier.padding(16.dp).tilt(tilt).fillMaxWidth().glass(shape)
                        .then(if (boss) Modifier.border(1.5.dp, Crimson, shape) else Modifier).padding(24.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                phase?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = if (boss) Crimson else Gold, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                                val s0 = m.status
                                if (s0 is DayStatus.Journey) Row(verticalAlignment = Alignment.Bottom) {
                                    CountingText(s0.day, Numeral.copy(fontSize = 56.sp, lineHeight = 64.sp), Ink)
                                    Text(" / $total", style = Numeral.copy(fontSize = 20.sp), color = Muted, modifier = Modifier.padding(bottom = 16.dp))
                                } else Text(floor, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 8.dp))
                                Text(friendlyDate(m.date), style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                            Column(Modifier.depth(tilt, 2f), horizontalAlignment = Alignment.CenterHorizontally) {
                                LevelBadge(level, 56)
                                Text(rankFor(level, titles), style = MaterialTheme.typography.labelMedium, color = Gold, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                        Gems(counted.size, done, progress, boss, Modifier.padding(top = 16.dp).depth(tilt, 1f).semantics { contentDescription = "$done of ${counted.size} quests done" })
                        Text(status, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp), color = if (cleared) Emerald else Ink)
                    }
                }
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val lit = activeToday && streak > 0
                    val shown = if (activeToday) streak else stake
                    // After 20:00 with the streak unkept, the flame turns into an hourglass running out with the day.
                    val hourglass = !activeToday && stake > 0 && now.hour >= 20 && m.status is DayStatus.Journey
                    Tile(Modifier.weight(1f).fillMaxHeight().entrance(1), accent = if (lit) Ember.copy(alpha = 0.6f) else if (hourglass) Amber else null, radius = Radius.Medium) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // The flame grows with the streak: a week, a month, a hundred days.
                            val flame = when { shown >= 100 -> 36; shown >= 30 -> 32; shown >= 7 -> 28; else -> 24 }.dp
                            if (hourglass) Icon(Icons.Filled.HourglassBottom, contentDescription = null, tint = Amber, modifier = Modifier.size(24.dp))
                            else Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = if (lit) Ember else Muted, modifier = Modifier.size(flame))
                            CountingText(shown, Numeral.copy(fontSize = 28.sp), if (activeToday) Ink else Muted, modifier = Modifier.padding(start = 8.dp))
                        }
                        // Streak alive but nothing ticked yet today: it's at risk (and after a miss, it can come back today).
                        Text(when {
                            activeToday || stake == 0 -> "day streak"
                            hourglass -> "${ui.active.dayLeft().short()} left"
                            away == 1 -> "comes back today"
                            else -> "streak at risk"
                        }, style = MaterialTheme.typography.labelMedium, color = if (!activeToday && stake > 0) Amber else Muted)
                    }
                    Tile(Modifier.weight(1f).fillMaxHeight().entrance(2), radius = Radius.Medium, onClick = onFocus) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = Gold, modifier = Modifier.size(24.dp))
                        Text("Focus", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        Text(if (io.github.luffy016.roottoreal.Env.platform.canBlockApps) "blocks apps" else "study timer", style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                }
                if (m.status !is DayStatus.NotStarted) RewardsTile(repo, ui.active, m, streak, activeToday, onShop, Modifier.entrance(3))
                if (io.github.luffy016.roottoreal.Env.platform.hasScreenTime) io.github.luffy016.roottoreal.Env.platform.ScreenTimeCard(Modifier.entrance(3), onScreenTime)
                if (m.status is DayStatus.Journey) PledgeCard(ui.active, Modifier.entrance(3))
                dayNote?.let { Text(it, color = if (boss || attempt > 0) Crimson else Amber, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 4.dp).entrance(3)) }
                m.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(horizontal = 4.dp)) }
                // Camp mode: on a break, or about to be; otherwise a quiet way in.
                pause?.let { p ->
                    val resting = m.status is DayStatus.Paused
                    Tile(Modifier.fillMaxWidth().entrance(3), radius = Radius.Medium) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SwigoPortrait(Res.drawable.swigo_sleepy, 56.dp, float = false)
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(if (resting) "Resting at camp" else "Camp from ${friendlyDate(LocalDate.parse(p.startDate))}", style = MaterialTheme.typography.titleMedium)
                                Text("Until ${friendlyDate(LocalDate.parse(p.endDate))} · streak safe", style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                        }
                        TextButton(onClick = onBreakCamp) { Label(if (resting) "Break camp" else "Cancel camp") }
                    }
                }
                // Applications: the next deadline stays in sight every day (only when a tracker is imported).
                if (AppMode.apply) io.github.luffy016.roottoreal.apply.NextApplicationTile(Modifier.entrance(3), onApply)
            }
        }
        item {
            // Day cleared: the middle level of feedback (quest = float, day = this banner, gate = full-screen moment).
            AnimatedVisibility(cleared, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically()) {
                Card(shape = ContinuousShape(Radius.Medium), border = BorderStroke(1.dp, Emerald),
                    colors = CardDefaults.cardColors(containerColor = DoneSurface)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        SwigoPortrait(Res.drawable.swigo_proud, 64.dp, float = false)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text("Floor cleared", style = MaterialTheme.typography.titleLarge, color = Emerald)
                            Text(tomorrow ?: "+${ui.active.settings.scoring.dayCompleteBonus} XP tonight · next floor tomorrow", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            // Away for a day or more: SWIGO misses you, with a one-tap way back. Otherwise his line for the day.
            if (!activeToday && away >= 1 && m.status is DayStatus.Journey) MissYouCard(away, stake, lastActive, m.date, onSprint, onRestart)
            else if (!cleared || m.status is DayStatus.Paused) Companion(beat, left.size, next?.task?.title)
            if (pause == null && m.status is DayStatus.Journey) TextButton(onClick = { camp = true }) { Label("Need a break? Make camp") }
            if (camp) CampDialog(canStartToday = !doneToday, maxDays = ui.active.settings.schedule.maxPauseDays, onDismiss = { camp = false }, onCamp = onCamp)
        }
        if (m.items.isEmpty()) item { Text("No quests on this floor. Enjoy the break.", Modifier.padding(vertical = 24.dp)) }
        itemsIndexed(ordered, key = { _, it -> it.instanceKey }) { i, item ->
            QuestCard(ui, item, featured = item === next, boss = m.dayType == "assessment", expanded = open == item.instanceKey,
                onToggleOpen = { open = if (open == item.instanceKey) null else item.instanceKey }, tick, onCheck, Modifier.animateItem().entrance(4 + i))
        }
    }
    Confetti(burst, Modifier.matchParentSize())
    val upNext = next?.takeIf { justDone != null && it.instanceKey != justDone && !cleared && open != it.instanceKey }
    if (upNext != null) AutoplayBar(upNext.task.title, onGo = {
        open = upNext.instanceKey; justDone = null
        scope.launch { list.animateScrollToItem(2) } // the next quest is always the first card
    }, onCancel = { justDone = null }, modifier = Modifier.align(Alignment.TopCenter).padding(16.dp))
    }
}

/**
 * Today's required quests as gems that light up when done. On a boss gate they are the boss's health instead,
 * going dark as you clear them. Too many to count at a glance: a bar.
 */
@Composable
private fun Gems(total: Int, done: Int, progress: Float, boss: Boolean, modifier: Modifier) {
    if (total == 0) return
    val c = if (boss) Crimson else Emerald
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (boss) Text("Boss HP", style = MaterialTheme.typography.labelLarge, color = Crimson, modifier = Modifier.padding(end = 8.dp))
        if (total > 10) Box(Modifier.weight(1f).height(8.dp).clip(ContinuousShape(Radius.Small)).background(Border)) {
            Box(Modifier.fillMaxWidth(if (boss) 1f - progress else progress).height(8.dp).clip(ContinuousShape(Radius.Small)).background(c))
        } else repeat(total) { i ->
            val lit = if (boss) i >= done else i < done
            val s by animateFloatAsState(if (lit) 1f else 0f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "gem")
            val gem = RoundedCornerShape(3.dp)
            Box(Modifier.padding(end = 8.dp).size(16.dp).graphicsLayer { rotationZ = 45f }.border(2.dp, if (lit) c else Border, gem).padding(4.dp)
                .graphicsLayer { scaleX = s; scaleY = s }.background(c, gem))
        }
    }
}

@Composable
private fun QuestCard(ui: TodayUi, item: MissionItem, featured: Boolean, boss: Boolean, expanded: Boolean, onToggleOpen: () -> Unit,
    onState: (MissionItem, TaskState) -> Unit, onCheck: (MissionItem, String) -> Unit, modifier: Modifier = Modifier) {
    val t = item.task
    val checks = ui.checked[item.instanceKey].orEmpty()
    // Completion is enforced per mode (TSK-02); recite completes itself from practice answers.
    val canComplete = when (t.completion.mode) {
        "checklist" -> t.completion.checklist.all { it.id in checks }
        "recite" -> false
        else -> item.state != TaskState.LOCKED
    }
    val reward = Xp.forTask(t, ui.active.settings.scoring)
    val dot = ui.active.roadmap.tracks.firstOrNull { it.id == t.track }?.color
        ?.let { hexColor(it) } ?: Muted
    val haptics = LocalHapticFeedback.current
    var burst by remember { mutableStateOf(0) } // bumps when a quest is completed, drives the +XP float
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, spring(stiffness = 600f), label = "press")
    val track = ui.active.roadmap.tracks.firstOrNull { it.id == t.track }?.title
    val accent = if (boss) Crimson else Gold
    Box(modifier) {
        Card(Modifier.scale(scale), shape = ContinuousShape(Radius.Medium),
            border = BorderStroke(if (featured) 1.5.dp else 1.dp, when { featured -> accent; item.done -> Emerald.copy(alpha = 0.4f); else -> Border }),
            colors = CardDefaults.cardColors(containerColor = when { featured -> CardRaised; item.done -> Background; else -> Card })) {
            Column(Modifier.fillMaxWidth().clickable(interactionSource = press, indication = androidx.compose.material3.ripple(), onClick = onToggleOpen).padding(16.dp)) {
                // The encounter: what to conquer next, its objective and its reward, readable in seconds.
                if (featured) Row(Modifier.padding(start = 64.dp, bottom = 4.dp)) {
                    Text(if (boss) "Boss" else "Next", style = MaterialTheme.typography.labelLarge, color = accent)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QuestSeal(item.done, enabled = item.done || canComplete, locked = item.state == TaskState.LOCKED) {
                        val completing = !item.done
                        if (completing) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); burst++ }
                        onState(item, if (item.done) TaskState.AVAILABLE else TaskState.COMPLETED)
                    }
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(t.title, style = if (featured) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            color = if (item.done || item.state == TaskState.SKIPPED) Muted else Ink)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            Box(Modifier.size(8.dp).background(dot, CircleShape))
                            // The track's dot and name, how long; anything unusual in a word or two. The lock shows on the seal.
                            val tags = listOfNotNull(
                                track, duration(t.durationMinutes), "optional".takeIf { t.priority == "optional" },
                                "from ${shortDate(ui.active.schedule.dateOf(item.originDay, ui.active.plan))}".takeIf { item.carryCount > 0 || item.state == TaskState.BACKLOG },
                                "skipped".takeIf { item.state == TaskState.SKIPPED },
                            )
                            Text(tags.joinToString(" · "), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp),
                                color = if (item.carryCount > 0) Amber else Muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                    // Reward only on the next quest: one number to chase, not one per line.
                    if (featured) Text("+$reward XP", style = MaterialTheme.typography.labelLarge, color = accent)
                }
                if (featured && !expanded) t.instructions?.lineSequence()?.firstOrNull { it.isNotBlank() }?.let {
                    Text(richText(it, Gold), style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 64.dp, top = 4.dp))
                }
                if (expanded) {
                    val links = t.resources.mapNotNull { r ->
                        when (r) {
                            is JsonPrimitive -> ui.active.roadmap.resources.firstOrNull { it.id == r.content }?.let { it.title to it.url }
                            is JsonObject -> r["title"]?.jsonPrimitive?.content?.let { it to r["url"]?.jsonPrimitive?.content }
                            else -> null
                        }
                    }
                    Details(item, checks, links, onState, onCheck)
                }
            }
        }
        FloatingXp(burst, reward, Modifier.align(Alignment.TopEnd).padding(end = 16.dp))
    }
}

/** Round seal instead of a plain checkbox: gold ring when open, emerald when done, lock when blocked. */
@Composable
private fun QuestSeal(done: Boolean, enabled: Boolean, locked: Boolean, onToggle: () -> Unit) {
    val s by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "seal")
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .toggleable(value = done, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .semantics { stateDescription = if (done) "Done" else if (locked) "Locked" else "Not done" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(30.dp).border(2.dp, if (done) Emerald else if (enabled) Gold else Border, CircleShape)
            .background(Emerald.copy(alpha = 0.18f * s), CircleShape), contentAlignment = Alignment.Center) {
            when {
                locked -> Icon(Icons.Filled.Lock, contentDescription = null, tint = Muted, modifier = Modifier.size(14.dp))
                done -> Icon(Icons.Filled.Check, contentDescription = null, tint = Emerald, modifier = Modifier.size(18.dp).graphicsLayer { scaleX = s; scaleY = s })
            }
        }
    }
}

/** "+120 XP" that floats up and fades each time a quest is completed. */
@Composable
private fun FloatingXp(burst: Int, amount: Int, modifier: Modifier) {
    if (burst == 0) return
    var run by remember(burst) { mutableStateOf(false) }
    LaunchedEffect(burst) { run = true; delay(900); run = false }
    val y by animateFloatAsState(if (run) -60f else 0f, tween(900), label = "xpY")
    val a by animateFloatAsState(if (run) 0f else 1f, tween(900), label = "xpA")
    if (run || a < 1f) Text("+$amount XP", style = MaterialTheme.typography.titleMedium, color = Gold,
        modifier = modifier.graphicsLayer { translationY = y; alpha = if (run) 1f - (-y / 60f) * 0.9f else 0f })
}

@Composable
private fun Details(item: MissionItem, checks: Set<String>, links: List<Pair<String, String?>>, onState: (MissionItem, TaskState) -> Unit, onCheck: (MissionItem, String) -> Unit) {
    val t = item.task
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Column(Modifier.padding(start = 48.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // shortcut: RTR Text is shown as plain text; the Markdown-subset renderer comes later.
        t.instructions?.let { Text(richText(it, Gold), style = MaterialTheme.typography.bodyMedium) }
        t.completion.criteria?.let { Text("Done when: $it", style = MaterialTheme.typography.bodySmall) }
        if (item.state == TaskState.LOCKED) Text("Finish the earlier task it builds on first.", style = MaterialTheme.typography.bodySmall, color = Amber)
        when (t.completion.mode) {
            "recite" -> Text("Ticks itself when you finish today's questions in Training.", style = MaterialTheme.typography.bodySmall)
            "timer", "quiz", "journal" -> Text("Tick it yourself when you're done.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        t.completion.checklist.forEach { c ->
            // The whole line toggles, so tapping the text ticks the item instead of collapsing the task.
            Row(
                Modifier.fillMaxWidth().toggleable(value = c.id in checks, enabled = !item.done, role = Role.Checkbox) { onCheck(item, c.id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = c.id in checks, onCheckedChange = null, enabled = !item.done)
                Text(c.text)
            }
        }
        links.forEach { (title, url) ->
            val safe = url?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            Text(
                if (safe != null) "↗ $title (${safe.substringAfter("://").substringBefore('/')})" else "• $title",
                color = if (safe != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = if (safe != null) Modifier.clickable { runCatching { uri.openUri(safe) } } else Modifier,
            )
        }
        Row {
            if (!item.done && item.state != TaskState.SKIPPED) TextButton(onClick = { onState(item, TaskState.SKIPPED) }) { Label("Skip") }
            if (item.state == TaskState.SKIPPED) TextButton(onClick = { onState(item, TaskState.AVAILABLE) }) { Label("Unskip") }
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** SWIGO's line about the day. She reacts to state, never on a timer; a tap gets a pat reaction for a moment. */
@Composable
private fun Companion(beat: Beat, left: Int, next: String?) {
    var patted by remember { mutableStateOf(0) }
    LaunchedEffect(patted) { if (patted > 0) { delay(1600); patted = 0 } }
    val haptics = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()
        .clickable(onClickLabel = "Pat SWIGO") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); patted++ }) {
        SwigoPortrait(if (patted > 0) Res.drawable.swigo_pat else beat.pose, 72.dp)
        // Her line sits in a speech bubble pointing back at her.
        Box(Modifier.padding(start = 8.dp).weight(1f), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.size(16.dp).graphicsLayer { translationX = -6.dp.toPx(); rotationZ = 45f }.background(CardRaised, RoundedCornerShape(3.dp)))
            Text(if (patted > 0) "Ehehe~ more pats! Then quests, okay?" else companionLine(beat, left, next),
                style = MaterialTheme.typography.bodyMedium, color = Ink,
                modifier = Modifier.fillMaxWidth().background(CardRaised, ContinuousShape(Radius.Medium)).padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}
