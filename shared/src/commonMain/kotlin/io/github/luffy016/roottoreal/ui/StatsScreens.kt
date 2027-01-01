package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.res.Res
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.github.luffy016.roottoreal.res.swigo_curious

import io.github.luffy016.rtr.plusDays
import io.github.luffy016.rtr.minusDays
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.roottoreal.TodayUi
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.streakRecords
import io.github.luffy016.rtr.Attempt
import io.github.luffy016.rtr.DayRecord
import io.github.luffy016.rtr.DayResult
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.Grade
import io.github.luffy016.rtr.Mastery
import io.github.luffy016.rtr.MasteryRules
import io.github.luffy016.rtr.Occurrences
import io.github.luffy016.rtr.SrScheduler
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.Xp
import kotlinx.datetime.LocalDate

@Composable
private fun Stat(label: String, value: String, note: String? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
        }
        // Numbers in the body face: the carved display face is for places and moments, not data.
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp), modifier = Modifier.padding(start = 16.dp))
    }
    HorizontalDivider(color = Border)
}

/** One number of the log's grid: the value loud, its label and note quiet. The grid draws the hairlines, not a box. */
@Composable
private fun StatCell(label: String, value: String, note: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 12.dp)) {
        Text(value, style = Numeral.copy(fontSize = 28.sp, lineHeight = 36.sp), color = Gold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelLarge, color = Ink)
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

/** XP grouped by day, newest first (last 60 days). */
internal fun chronicle(xp: List<io.github.luffy016.roottoreal.data.XpEntity>): List<Triple<String, String, Int>> =
    xp.groupBy { it.logicalDate }.entries.sortedByDescending { it.key }.take(60).map { (date, rows) ->
        fun n(prefix: String) = rows.count { it.sourceKey.startsWith(prefix) && it.amount > 0 }
        fun plural(k: Int, one: String, many: String) = if (k == 1) "1 $one" else "$k $many"
        val parts = listOfNotNull(
            n("task:").takeIf { it > 0 }?.let { plural(it, "quest", "quests") },
            n("ans:").takeIf { it > 0 }?.let { plural(it, "right answer", "right answers") },
            n("focus:").takeIf { it > 0 }?.let { plural(it, "focus session", "focus sessions") },
            "floor cleared".takeIf { n("day:") > 0 },
            rows.count { it.sourceKey.startsWith("rev:") }.takeIf { it > 0 }?.let { plural(it, "quest reopened", "quests reopened") },
        )
        Triple(date, parts.joinToString(", ").replaceFirstChar { it.uppercase() }, rows.sumOf { it.amount })
    }

/** XP and streaks only: motivation, never progress or mastery (07 §1). */
@Composable
fun ChampionshipScreen(repo: Repo, ui: TodayUi?, modifier: Modifier, onShop: () -> Unit = {}, onStory: () -> Unit = {}) {
    if (ui == null) return EmptyState(modifier, "No hero yet", "Your level and rank start when you add a roadmap.")
    val xpRows by repo.xpFlow().collectAsState(null)
    val dayRows by repo.daysFlow(ui.active.enrollment.id).collectAsState(null)
    val xp = xpRows ?: return SkeletonList(modifier)
    val days = dayRows ?: return SkeletonList(modifier)
    val total = xp.sumOf { it.amount }
    val level = Xp.level(total)
    val titles = ui.active.settings.scoring.levelTitles
    val today = ui.active.today().toString()
    val stats = rememberGameStats(repo, ui)
    var hall by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (hall && stats != null) return TrophyHall(stats, modifier) { hall = false }
    val hooks by io.github.luffy016.roottoreal.hooks.Hooks.state.collectAsState()
    LazyColumn(modifier.padding(horizontal = 16.dp)) {
        item {
            // One loud thing: the emblem. Streak and coins sit in the HUD above; the rest are plain rows.
            val todayXp = xp.filter { it.logicalDate == today }.sumOf { it.amount }
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).entrance(0), contentAlignment = Alignment.Center) {
                AmbientLight(Modifier.matchParentSize().clip(ContinuousShape(Radius.Large)))
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LevelBadge(level, 104)
                    Text(rankFor(level, titles), style = MaterialTheme.typography.headlineSmall, color = Gold, modifier = Modifier.padding(top = 12.dp), maxLines = 1)
                    XpBar(total, Modifier.padding(top = 12.dp).fillMaxWidth(0.75f))
                    Text(if (todayXp > 0) "+${grouped(todayXp)} XP today" else "Quests, answers and focus earn XP",
                        style = MaterialTheme.typography.labelLarge, color = if (todayXp > 0) Gold else Muted, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Column(Modifier.padding(top = 8.dp).entrance(1)) {
                stats?.let { TrophyRow(it) { hall = true } }
                HudRow("Shop", note = "Streak freezes, outfits for SWIGO, themes", icon = { RowIcon(Icons.Filled.Toll, io.github.luffy016.roottoreal.hooks.METAL) },
                    trailing = { Text("${grouped(hooks.coins)} coins", style = MaterialTheme.typography.labelLarge, color = Ink) }, onClick = onShop, action = "Open the shop")
                // SWIGO's story: chapters unlocked by cleared floors.
                val story = io.github.luffy016.roottoreal.hooks.Story
                val unlocked = story.unlocked(days.count { it.result == "COMPLETE" }, ui.active.roadmap.roadmap!!.durationDays)
                val fresh = unlocked > hooks.chapters
                HudRow("SWIGO's story", note = if (fresh) "A new chapter is open" else "Chapters open as you clear floors", noteColor = if (fresh) Gold else Muted,
                    icon = { RowIcon(Icons.Filled.AutoStories) },
                    trailing = { Text("$unlocked/${story.CHAPTERS.size}", style = MaterialTheme.typography.labelLarge, color = Ink) }, onClick = onStory, action = "Open SWIGO's story")
            }
            Text("The road of ranks", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
        }
        // Ranks as a road you walk along: one line through every rank, lit up to where you stand.
        item {
            val rankLevels = (1..61 step 4).toList()
            val here = rankLevels.indexOfLast { it <= level }.coerceAtLeast(0)
            val road = androidx.compose.foundation.lazy.rememberLazyListState()
            // XP loads after the first frame, so glide to your rank once it's known.
            androidx.compose.runtime.LaunchedEffect(here) { road.animateScrollToItem(maxOf(0, here - 1)) }
            androidx.compose.foundation.lazy.LazyRow(state = road) {
                items(rankLevels.size) { i ->
                    val lv = rankLevels[i]; val reached = lv <= level; val current = i == here
                    Column(Modifier.width(112.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                            Row(Modifier.fillMaxWidth()) {
                                Box(Modifier.weight(1f).height(2.dp).background(if (i == 0) Color.Transparent else if (reached) Gold else Border))
                                Box(Modifier.weight(1f).height(2.dp).background(if (i == rankLevels.lastIndex) Color.Transparent else if (i < here) Gold else Border))
                            }
                            if (current) Box(Modifier.size(28.dp).background(Gold.copy(alpha = 0.25f), CircleShape))
                            Box(Modifier.size(if (current) 16.dp else 12.dp).background(if (reached) Gold else Background, CircleShape)
                                .border(2.dp, if (reached) Gold else Border, CircleShape))
                        }
                        Text("LV $lv", style = MaterialTheme.typography.labelLarge, color = if (reached) Gold else Muted, modifier = Modifier.padding(top = 8.dp))
                        Text(rankFor(lv, titles), style = MaterialTheme.typography.titleSmall, color = if (reached) Ink else Muted, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                        Text(when { current -> "you are here"; reached -> "passed"; else -> "${grouped(Xp.xpForLevel(lv) - total)} XP to go" },
                            style = MaterialTheme.typography.labelMedium, color = if (current) Gold else Muted)
                    }
                }
            }
        }
        item {
            Text("Chronicle", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            if (xp.isEmpty()) Text("Your deeds will be written here.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        // One line per day instead of one per answer: "Thu, Jan 28: 4 quests, 20 answers, floor cleared  +268 XP".
        items(chronicle(xp), key = { it.first }) { (date, line, sum) ->
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(friendlyDate(LocalDate.parse(date)), style = MaterialTheme.typography.titleSmall)
                    Text(line, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Text("${if (sum >= 0) "+" else ""}$sum XP", style = MaterialTheme.typography.labelLarge, color = if (sum >= 0) Gold else Muted)
            }
        }
    }
}

/** Progress, performance and mastery, each from its own records (PRG-03). */
@Composable
fun ProgressScreen(repo: Repo, ui: TodayUi?, modifier: Modifier, onReport: () -> Unit = {}, onWrapped: (Int, kotlinx.datetime.Month) -> Unit = { _, _ -> }) {
    if (ui == null) return EmptyState(modifier, "No stats yet", "Your progress shows up here once you've started.")
    val e = ui.active.enrollment.id
    val progressRows by repo.progressFlow(e).collectAsState(null)
    val dayRows by repo.daysFlow(e).collectAsState(null)
    val attemptRows by repo.attemptsFlow(e).collectAsState(null)
    val progress = progressRows ?: return SkeletonList(modifier)
    val days = dayRows ?: return SkeletonList(modifier)
    val attempts = attemptRows ?: return SkeletonList(modifier)
    val r = ui.active.roadmap; val n = r.roadmap!!.durationDays
    val requiredKeys = remember(r) {
        r.days.flatMap { d -> d.tasks.filter { it.priority == "required" }.map { it.id } } +
            r.routines.filter { it.priority == "required" }.flatMap { rt -> Occurrences.daysFor(rt, n).map { "${rt.id}@$it" } }
    }
    val done = progress.filter { it.state == "COMPLETED" }.map { it.instanceKey }.toSet()
    val requiredDone = requiredKeys.count { it in done }
    val dayNow = (ui.mission.status as? DayStatus.Journey)?.day
    val first = attempts.groupBy { it.cardKey }.mapValues { it.value.first() }
    val today = ui.active.today()
    val mastery = remember(attempts) {
        val sr = SrScheduler(ui.active.settings.quiz.spacedRepetition.preset, ui.active.settings.quiz.spacedRepetition.maxIntervalDays)
        attempts.groupBy { it.cardKey }.map { (k, list) ->
            val at = list.map { Attempt(LocalDate.parse(it.logicalDate), Grade.valueOf(it.grade), it.scheduling) }
            MasteryRules.classify(at, sr.replay(k, at), today)
        }.groupingBy { it }.eachCount()
    }
    val totalCards = r.questions.sumOf { if (it.reverse != null) 2L else 1L }
    val recs = days.map { DayRecord(LocalDate.parse(it.logicalDate), it.day, DayResult.valueOf(it.result), it.requiredDone, it.requiredTotal) }
    var details by remember { mutableStateOf(false) }
    val mastered = (mastery[Mastery.MASTERED] ?: 0) + (mastery[Mastery.PROFICIENT] ?: 0)
    // Nothing done yet: no wall of zeros, just when the log starts.
    val started = requiredDone > 0 || attempts.isNotEmpty() || recs.any { it.result == DayResult.COMPLETE || it.result == DayResult.PARTIAL }
    if (!started) return Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        SwigoPortrait(Res.drawable.swigo_curious, 120.dp)
        Text(if (ui.mission.status is DayStatus.NotStarted) "Your log starts ${friendlyDate(ui.active.plan.startDate)}" else "Your log starts with your first quest",
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
        Text("Quests, floors and answers land here.", style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp))
    }
    LazyColumn(modifier.padding(horizontal = 16.dp)) {
        item {
            // The expedition: how far through the plan, then four honest numbers. Everything else is one tap away.
            val targetPct = if (requiredKeys.isEmpty()) 0 else requiredDone * 100 / requiredKeys.size
            val pct by animateIntAsState(targetPct, tween(500), label = "plan percentage")
            val planProgress by animateFloatAsState(targetPct / 100f, tween(600), label = "plan progress")
            Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
                Text("Expedition log", style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 16.dp)) {
                    Text(if (pct < 10) percentLabel(requiredDone, requiredKeys.size) else "$pct%", style = Numeral.copy(fontSize = 48.sp, lineHeight = 56.sp), color = Gold)
                    Text("of the plan" + (dayNow?.let { " · floor $it/$n" } ?: ""), style = MaterialTheme.typography.titleSmall, color = Muted,
                        modifier = Modifier.padding(start = 8.dp, bottom = 16.dp))
                }
                LinearProgressIndicator(progress = { planProgress }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = Gold, trackColor = Border, drawStopIndicator = {})
            }
            // Four numbers in a grid split by hairlines, not four boxes.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                StatCell("Quests done", grouped(requiredDone), "of ${grouped(requiredKeys.size)}", Modifier.weight(1f).padding(end = 12.dp))
                VerticalDivider(color = Border)
                StatCell("Floors cleared", "${recs.count { it.result == DayResult.COMPLETE }}",
                    recs.count { it.result == DayResult.PARTIAL }.let { if (it > 0) "$it partly" else "" }, Modifier.weight(1f).padding(start = 16.dp))
            }
            HorizontalDivider(color = Border)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                StatCell("Accuracy", if (first.isEmpty()) "—" else "${first.values.count { it.correct } * 100 / first.size}%",
                    if (attempts.isEmpty()) "try Training" else "first try", Modifier.weight(1f).padding(end = 12.dp))
                VerticalDivider(color = Border)
                StatCell("Remembered", "$mastered", "of $totalCards cards", Modifier.weight(1f).padding(start = 16.dp))
            }
            HorizontalDivider(color = Border)
            // The year at a glance, and the month as a story (Wrapped).
            val xpAll by repo.xpFlow().collectAsState(emptyList())
            val hooks by io.github.luffy016.roottoreal.hooks.Hooks.state.collectAsState()
            val perDay = remember(xpAll) { io.github.luffy016.roottoreal.hooks.xpByDay(xpAll) }
            val levels = remember(perDay, hooks.kept) { io.github.luffy016.roottoreal.hooks.heatLevels(perDay, hooks.kept) }
            val (wy, wm, whole) = io.github.luffy016.roottoreal.hooks.wrappedMonth(today) { y, mo -> perDay.any { (d, x) -> d.year == y && d.month == mo && x > 0 } }
            val monthName = wm.name.lowercase().replaceFirstChar { it.uppercase() }
            HudRow("Week report", note = "Your last 7 days", icon = { RowIcon(Icons.Filled.Insights) }, onClick = onReport)
            HudRow(if (whole) "$monthName Wrapped" else "$monthName so far", note = "Your month as a story, ready to share",
                icon = { RowIcon(Icons.Filled.Celebration) }, onClick = { onWrapped(wy, wm) })
            val active = levels.count { it.value > 0 }
            if (active > 0) {
                Text("Last 12 months", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 24.dp))
                io.github.luffy016.roottoreal.hooks.YearHeatmap(levels, today, Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("$active active ${if (active == 1) "day" else "days"}", style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.weight(1f))
                    if (io.github.luffy016.roottoreal.Env.platform.hasWidget)
                        TextButton(onClick = { io.github.luffy016.roottoreal.Env.platform.pinWidget(io.github.luffy016.roottoreal.Platform.Widget.Days) }) { Label("Put on the home screen") }
                }
            }
            // Streak records as on Hero: today counts once a quest is done, so "longest" never trails the live streak.
            ExpeditionChronicle(ui, days, attempts, ui.active.streakRecords(days, ui.mission.items.any { it.done }))
            TextButton(onClick = { details = !details }) { Label(if (details) "Hide details" else "More details") }
            AnimatedVisibility(
                visible = details,
                enter = fadeIn(tween(180)) + expandVertically(tween(240)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
            ) {
                Stat("Left-over tasks", "${progress.count { it.state == "BACKLOG" }}", "tasks you didn't finish; they wait for a catch-up day")
                Stat("Mastery breakdown", "${mastery[Mastery.MASTERED] ?: 0} solid",
                    "Good: ${mastery[Mastery.PROFICIENT] ?: 0} · Getting there: ${mastery[Mastery.FAMILIAR] ?: 0} · Still learning: ${mastery[Mastery.LEARNING] ?: 0} · Not tried yet: ${totalCards - mastery.values.sum()}")
                Stat("Answers given", "${attempts.size}")
                Text("Day by day", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            }
        }
        if (details) items(days.reversed(), key = { it.logicalDate }) { d ->
            val word = mapOf("COMPLETE" to "done", "PARTIAL" to "partly done", "MISSED" to "missed", "REST" to "rest", "PAUSED" to "paused",
                "BEFORE_ENROLLMENT" to "before you joined", "MAINTENANCE" to "done")[d.result] ?: d.result.lowercase()
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("${friendlyDate(LocalDate.parse(d.logicalDate))}${d.day?.let { " · day $it" } ?: ""}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text("$word${if (d.requiredTotal > 0) " (${d.requiredDone}/${d.requiredTotal})" else ""}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** The Expedition Log as a story: this week in one sentence, personal records, and milestones with their dates. */
@Composable
private fun ExpeditionChronicle(ui: TodayUi, days: List<io.github.luffy016.roottoreal.data.DayRecordEntity>, attempts: List<io.github.luffy016.roottoreal.data.AttemptEntity>, recs: List<DayRecord>) {
    val repo = io.github.luffy016.roottoreal.LocalRepo.current
    val prefs = io.github.luffy016.roottoreal.store("ui")
    val xp by repo.xpFlow().collectAsState(emptyList())
    val today = ui.active.today()
    fun within(d: String, from: LocalDate, to: LocalDate) = LocalDate.parse(d).let { it >= from && it < to }
    val w0 = today.minusDays(6); val w1 = today.minusDays(13) // this week = today and the 6 days before it
    fun acc(from: LocalDate, to: LocalDate) = attempts.filter { it.scheduling && within(it.logicalDate, from, to) }.takeIf { it.size >= 5 }?.let { a -> a.count { it.correct } * 100 / a.size }
    val story = weeklyStory(
        // Closed days, plus today once every required quest is done (its record is only written when the day closes).
        floors = days.count { it.result == "COMPLETE" && within(it.logicalDate, w0, today) } +
            (if (ui.mission.items.filter { it.task.priority == "required" }.let { r -> r.isNotEmpty() && r.all { it.done } }) 1 else 0),
        quests = xp.count { it.sourceKey.startsWith("task:") && it.amount > 0 && within(it.logicalDate, w0, today.plusDays(1)) } -
            xp.count { it.sourceKey.startsWith("rev:") && within(it.logicalDate, w0, today.plusDays(1)) },
        sessions = attempts.filter { it.scheduling && within(it.logicalDate, w0, today.plusDays(1)) }.map { it.logicalDate }.distinct().size,
        accNow = acc(w0, today.plusDays(1)), accPrev = acc(w1, w0),
        trophies = ACHIEVEMENTS.count { a -> prefs.getString("achDate:${a.id}", null)?.let { within(it, w0, today.plusDays(1)) } == true },
    )
    Text("This week", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 24.dp))
    Text(story, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
    // Personal records: only what can be computed exactly from stored records.
    Text("Personal records", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 16.dp, bottom = 2.dp))
    val bestDay = chronicle(xp).maxByOrNull { it.third }
    val bestTraining = attempts.filter { it.scheduling }.groupBy { it.logicalDate }.filterValues { it.size >= 10 }
        .mapValues { (_, a) -> a.count { it.correct } * 100 / a.size }.maxByOrNull { it.value }
    val bestWeek = days.filter { it.result == "COMPLETE" }.groupBy { LocalDate.parse(it.logicalDate).let { d -> d.minusDays(d.dayOfWeek.ordinal) } }.maxByOrNull { it.value.size }
    val castles = castles(ui.active, currentDay(ui), days)
    Stat("Longest streak", "${grouped(Streaks.longest(recs, ui.active.settings.streak.freezes))} days")
    bestDay?.let { Stat("Most productive day", "+${grouped(it.third)} XP", friendlyDate(LocalDate.parse(it.first))) }
    bestTraining?.let { Stat("Best training day", "${it.value}%", friendlyDate(LocalDate.parse(it.key)) + ", 10 or more answers") }
    bestWeek?.let { Stat("Best week", "${it.value.size} floors", "week of " + friendlyDate(it.key)) }
    Stat("Castles conquered", "${castles.count { it.state.conquered }} of ${castles.size}", "${grouped(days.count { it.result == "COMPLETE" })} floors cleared in total")
    // Milestones: conquered castles (the day their boss gate fell) and trophies, newest first.
    val gateWins = days.filter { it.result == "COMPLETE" && it.day != null && ui.active.schedule.isGate(it.day!!) }
        .mapNotNull { d -> ui.active.roadmap.phases.firstOrNull { d.day!! in it.fromDay..it.toDay }?.let { d.logicalDate to "Conquered ${it.title}" } }
    val trophies = ACHIEVEMENTS.mapNotNull { a -> prefs.getString("achDate:${a.id}", null)?.let { it to "Trophy: ${a.title}" } }
    val milestones = (gateWins + trophies).sortedByDescending { it.first }.take(12)
    if (milestones.isNotEmpty()) {
        Text("Milestones", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 16.dp, bottom = 2.dp))
        milestones.forEach { (date, what) -> Stat(what, friendlyDate(LocalDate.parse(date))) }
    }
}
