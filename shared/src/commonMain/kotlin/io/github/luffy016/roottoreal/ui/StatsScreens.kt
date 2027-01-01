package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_proud

import io.github.luffy016.rtr.plusDays
import io.github.luffy016.rtr.minusDays
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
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

@Composable
private fun StatTile(label: String, value: String, note: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = ContinuousShape(Radius.Medium),
        border = BorderStroke(1.dp, Border),
        colors = CardDefaults.cardColors(containerColor = Card),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = Muted)
            Text(value, style = Numeral.copy(fontSize = 28.sp, lineHeight = 36.sp), color = Gold, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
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
    val doneToday = ui.mission.items.any { it.done }
    val recs = ui.active.streakRecords(days, doneToday)
    val freezes = ui.active.settings.streak.freezes
    val stats = rememberGameStats(repo, ui)
    var hall by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (hall && stats != null) return TrophyHall(stats, modifier) { hall = false }
    var shareStreak by remember { mutableStateOf(false) }
    val hooks by io.github.luffy016.roottoreal.hooks.Hooks.state.collectAsState()
    LazyColumn(modifier.padding(horizontal = 16.dp)) {
        item {
            // Bento: the emblem is the big tile; streak and today's XP stack beside it; trophies run full width.
            val streakNow = Streaks.current(recs, freezes)
            val todayXp = xp.filter { it.logicalDate == today }.sumOf { it.amount }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(Modifier.weight(1.4f).fillMaxHeight().entrance(0), glow = true) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        LevelBadge(level, 84)
                        Text(rankFor(level, titles), style = MaterialTheme.typography.headlineSmall, color = Gold, modifier = Modifier.padding(top = 8.dp), maxLines = 1)
                    }
                    XpBar(total, Modifier.padding(top = 8.dp).fillMaxWidth())
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (shareStreak) StreakMoment(streakNow, milestone = false) { shareStreak = false }
                    Tile(Modifier.weight(1f).fillMaxWidth().entrance(1), accent = if (doneToday && streakNow > 0) Ember.copy(alpha = 0.6f) else null,
                        onClick = { if (streakNow > 0) shareStreak = true }) {
                        CountingText(streakNow, Numeral, if (doneToday) Ember else Muted)
                        Text("day streak", style = MaterialTheme.typography.labelMedium, color = Muted)
                        Text("best ${Streaks.longest(recs, freezes)}", style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                    Tile(Modifier.weight(1f).fillMaxWidth().entrance(2)) {
                        CountingText(todayXp, Numeral, Gold, format = { "+${grouped(it)}" })
                        Text("XP today", style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                }
            }
            stats?.let { Box(Modifier.entrance(3)) { TrophyRow(it) { hall = true } } }
            // Coins and SWIGO's story: the shop and the chapters unlocked by cleared floors.
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(Modifier.weight(1f).fillMaxHeight(), radius = Radius.Medium, onClick = onShop) {
                    Text("${hooks.coins}", style = Numeral, color = Gold)
                    Text("coins · shop", style = MaterialTheme.typography.labelMedium, color = Muted)
                }
                val cleared = days.count { it.result == "COMPLETE" }
                val unlocked = io.github.luffy016.roottoreal.hooks.Story.unlocked(cleared, ui.active.roadmap.roadmap!!.durationDays)
                Tile(Modifier.weight(1f).fillMaxHeight(), radius = Radius.Medium, onClick = onStory, accent = if (unlocked > hooks.chapters) Gold else null) {
                    Text("$unlocked/${io.github.luffy016.roottoreal.hooks.Story.CHAPTERS.size}", style = Numeral, color = Ink)
                    Text(if (unlocked > hooks.chapters) "new chapter" else "SWIGO's story", style = MaterialTheme.typography.labelMedium, color = if (unlocked > hooks.chapters) Gold else Muted)
                }
            }
            Text("Quests, answers and focus earn XP. It measures effort, not skill.",
                style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
            Text("The road of ranks", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        }
        // Ranks as a road you scroll along, not a table: past ranks behind you, the next ones ahead.
        item {
            val rankLevels = (1..61 step 4).toList()
            val here = rankLevels.indexOfLast { it <= level }.coerceAtLeast(0)
            val road = androidx.compose.foundation.lazy.rememberLazyListState()
            // XP loads after the first frame, so glide to your rank once it's known.
            androidx.compose.runtime.LaunchedEffect(here) { road.animateScrollToItem(maxOf(0, here - 1)) }
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), state = road) {
                items(rankLevels.size) { i ->
                    val lv = rankLevels[i]; val reached = lv <= level; val current = i == here
                    Tile(Modifier.width(132.dp), accent = if (current) Gold else null, glow = current, radius = Radius.Medium) {
                        Text("LV $lv", style = MaterialTheme.typography.labelLarge, color = if (reached) Gold else Muted)
                        Text(rankFor(lv, titles), style = MaterialTheme.typography.titleSmall, color = if (reached) Ink else Muted, maxLines = 1)
                        Text(when { current -> "you are here"; reached -> "passed"; else -> "${grouped(Xp.xpForLevel(lv) - total)} XP to go" },
                            style = MaterialTheme.typography.labelMedium, color = Muted)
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
    val progress by repo.progressFlow(e).collectAsState(emptyList())
    val days by repo.daysFlow(e).collectAsState(emptyList())
    val attempts by repo.attemptsFlow(e).collectAsState(emptyList())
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
    LazyColumn(modifier.padding(horizontal = 16.dp)) {
        item {
            // The expedition: how far through the plan, then two honest numbers. Everything else is one tap away.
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
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 2,
            ) {
                StatTile("Quests done", grouped(requiredDone), "of ${grouped(requiredKeys.size)}", Modifier.fillMaxWidth(0.48f))
                StatTile("Floors cleared", "${recs.count { it.result == DayResult.COMPLETE }}",
                    recs.count { it.result == DayResult.PARTIAL }.let { if (it > 0) "$it partly" else "" }, Modifier.fillMaxWidth(0.48f))
                StatTile("Accuracy", if (first.isEmpty()) "—" else "${first.values.count { it.correct } * 100 / first.size}%",
                    if (attempts.isEmpty()) "try Training" else "first try", Modifier.fillMaxWidth(0.48f))
                StatTile("Remembered", "$mastered", "of $totalCards cards", Modifier.fillMaxWidth(0.48f))
            }
            Tile(Modifier.fillMaxWidth().padding(top = 8.dp), radius = Radius.Medium, onClick = onReport) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SwigoPortrait(Res.drawable.swigo_proud, 48.dp, float = false)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text("Week report", style = MaterialTheme.typography.titleMedium)
                        Text("Your last 7 days", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
            }
            // The year at a glance, and the month as a story (Wrapped).
            val xpAll by repo.xpFlow().collectAsState(emptyList())
            val hooks by io.github.luffy016.roottoreal.hooks.Hooks.state.collectAsState()
            val perDay = remember(xpAll) { io.github.luffy016.roottoreal.hooks.xpByDay(xpAll) }
            val levels = remember(perDay, hooks.kept) { io.github.luffy016.roottoreal.hooks.heatLevels(perDay, hooks.kept) }
            Tile(Modifier.fillMaxWidth().padding(top = 8.dp), radius = Radius.Medium) {
                Text("Last 12 months", style = MaterialTheme.typography.titleSmall)
                io.github.luffy016.roottoreal.hooks.YearHeatmap(levels, today, Modifier.padding(top = 8.dp))
                Text("${levels.count { it.value > 0 }} active days", style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.padding(top = 4.dp))
            }
            val (wy, wm, whole) = io.github.luffy016.roottoreal.hooks.wrappedMonth(today) { y, mo -> perDay.any { (d, x) -> d.year == y && d.month == mo && x > 0 } }
            val monthName = wm.name.lowercase().replaceFirstChar { it.uppercase() }
            Tile(Modifier.fillMaxWidth().padding(top = 8.dp), radius = Radius.Medium, onClick = { onWrapped(wy, wm) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SwigoPortrait(Res.drawable.swigo_proud, 48.dp, float = false)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(if (whole) "$monthName Wrapped" else "$monthName so far", style = MaterialTheme.typography.titleMedium)
                        Text("Your month as a story, ready to share", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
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
    Tile(Modifier.fillMaxWidth().padding(top = 8.dp), radius = Radius.Medium) {
        Text("This week", style = MaterialTheme.typography.titleSmall, color = Gold)
        Text(story, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
    }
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
