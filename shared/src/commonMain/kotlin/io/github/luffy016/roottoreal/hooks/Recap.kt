package io.github.luffy016.roottoreal.hooks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.data.Active
import io.github.luffy016.roottoreal.data.AttemptEntity
import io.github.luffy016.roottoreal.data.DayRecordEntity
import io.github.luffy016.roottoreal.data.FocusSessionEntity
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.XpEntity
import io.github.luffy016.roottoreal.data.record
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_happy
import io.github.luffy016.roottoreal.res.swigo_proud
import io.github.luffy016.roottoreal.ui.Background
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.Ember
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.Glow
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Ink
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Numeral
import io.github.luffy016.roottoreal.ui.SwigoPortrait
import io.github.luffy016.roottoreal.ui.friendlyDate
import io.github.luffy016.roottoreal.ui.grouped
import io.github.luffy016.rtr.DayResult
import io.github.luffy016.rtr.Schedule
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.plusDays
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus

/**
 * Wraps [content] so it can be shared as a picture: the share sheet opens with the image and [text], and the user
 * decides where it goes. The app never posts anything itself. [content] should paint its own background.
 */
@Composable
fun ShareBox(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) { content() }
        OutlinedButton(onClick = {
            scope.launch { note = runCatching { Env.platform.shareImage(layer.toImageBitmap(), text) }.getOrElse { "Couldn't share: ${it.message}" } }
        }, modifier = Modifier.padding(top = 8.dp)) {
            Icon(Icons.Filled.Share, null, modifier = Modifier.size(18.dp)); Label("  Share")
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center) }
    }
}

/** Heat levels 0-4 per day: quartiles of XP among active days; a day kept by focus alone is at least 1. */
fun heatLevels(xpByDay: Map<LocalDate, Int>, kept: Set<String>): Map<LocalDate, Int> {
    val positive = xpByDay.values.filter { it > 0 }.sorted()
    fun q(f: Double) = positive.getOrElse(((positive.size - 1) * f).toInt()) { 0 }
    val a = q(0.25); val b = q(0.5); val c = q(0.75)
    return (xpByDay.keys + kept.map(LocalDate::parse)).associateWith { d ->
        val x = xpByDay[d] ?: 0
        when { x <= 0 -> if (d.toString() in kept) 1 else 0; x <= a -> 1; x <= b -> 2; x <= c -> 3; else -> 4 }
    }
}

/** XP per logical day over all runs, so a restarted plan keeps its history on the heatmap. */
fun xpByDay(xp: List<XpEntity>): Map<LocalDate, Int> = xp.groupBy { it.logicalDate }.mapKeys { LocalDate.parse(it.key) }.mapValues { r -> r.value.sumOf { it.amount } }

/** The last [weeks] weeks as a grid of days, Monday on top; brighter = more done that day. */
@Composable
fun YearHeatmap(levels: Map<LocalDate, Int>, today: LocalDate, modifier: Modifier = Modifier, weeks: Int = 53) {
    val start = today.minus(today.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY).minus((weeks - 1) * 7, DateTimeUnit.DAY)
    val empty = Border; val c = Emerald
    val active = levels.count { it.value > 0 && it.key >= start && it.key <= today }
    Canvas(modifier.fillMaxWidth().aspectRatio(weeks / 7f).semantics { contentDescription = "$active active days in the last ${weeks / 4} months" }) {
        val cell = size.width / weeks; val gap = cell * 0.18f
        for (w in 0 until weeks) for (d in 0 until 7) {
            val date = start.plusDays(w * 7 + d)
            if (date > today) continue
            val lv = levels[date] ?: 0
            drawRoundRect(if (lv == 0) empty else c.copy(alpha = listOf(0f, 0.35f, 0.55f, 0.8f, 1f)[lv]), Offset(w * cell, d * cell),
                Size(cell - gap, cell - gap), CornerRadius(cell * 0.2f))
        }
    }
}

/** One month in numbers, for Wrapped. */
data class Recap(
    val year: Int, val month: Month, val quests: Int, val xp: Int, val floors: Int, val bestDay: LocalDate?, val bestXp: Int,
    val longest: Int, val answers: Int, val accuracy: Int?, val focusMin: Int, val topTrack: String?, val activeDays: Int,
) {
    val name get() = month.name.lowercase().replaceFirstChar { it.uppercase() }
    val empty get() = activeDays == 0
}

fun recap(a: Active, year: Int, month: Month, xp: List<XpEntity>, days: List<DayRecordEntity>, attempts: List<AttemptEntity>, focus: List<FocusSessionEntity>, h: HookState): Recap {
    fun inMonth(d: String) = LocalDate.parse(d).let { it.year == year && it.month == month }
    val rows = xp.filter { inMonth(it.logicalDate) }
    val tasks = rows.filter { it.sourceKey.startsWith("task:") && it.amount > 0 }
    val perDay = rows.groupBy { it.logicalDate }.mapValues { r -> r.value.sumOf { it.amount } }
    val best = perDay.maxByOrNull { it.value }
    val tracks = tasks.mapNotNull { r ->
        val instance = r.sourceKey.removePrefix("task:${r.enrollmentId}:").substringBeforeLast(':')
        a.schedule.task(Schedule.taskKeyOf(instance))?.track
    }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    val tried = attempts.filter { inMonth(it.logicalDate) }
    val monthDays = days.filter { inMonth(it.logicalDate) }
    return Recap(
        year, month, quests = tasks.size - rows.count { it.sourceKey.startsWith("rev:") }, xp = rows.sumOf { it.amount },
        floors = monthDays.count { it.result == DayResult.COMPLETE.name }, bestDay = best?.key?.let(LocalDate::parse), bestXp = best?.value ?: 0,
        longest = Streaks.longest(Hooks.mapped(monthDays.map { it.record() }, h.kept, h.frozen, false), a.settings.streak.freezes),
        answers = tried.size, accuracy = tried.takeIf { it.size >= 5 }?.let { t -> t.count { it.correct } * 100 / t.size },
        focusMin = focus.filter { inMonth(it.logicalDate) && it.endReason == "completed" }.sumOf { it.plannedMin },
        topTrack = tracks?.let { id -> a.roadmap.tracks.firstOrNull { it.id == id }?.title },
        activeDays = (perDay.filter { it.value > 0 }.keys + h.kept.filter(::inMonth)).size,
    )
}

/** The month to show on the Log tab: last month once it has anything in it, otherwise this month so far. */
fun wrappedMonth(today: LocalDate, hasData: (Int, Month) -> Boolean): Triple<Int, Month, Boolean> {
    val last = today.minus(1, DateTimeUnit.MONTH)
    return if (hasData(last.year, last.month)) Triple(last.year, last.month, true) else Triple(today.year, today.month, false)
}

/** Monthly Wrapped: a few swipeable pages, then a summary card to share. */
@Composable
fun WrappedScreen(repo: Repo, a: Active, year: Int, month: Month, modifier: Modifier, onClose: () -> Unit) {
    val xp by repo.xpFlow().collectAsState(null)
    val days by repo.daysFlow(a.enrollment.id).collectAsState(null)
    val attempts by repo.attemptsFlow(a.enrollment.id).collectAsState(null)
    val focus by remember { repo.focusFlow() }.collectAsState(null)
    val h by Hooks.state.collectAsState()
    val r = remember(xp, days, attempts, focus, h) {
        val x = xp ?: return@remember null; val d = days ?: return@remember null
        recap(a, year, month, x, d, attempts ?: return@remember null, focus ?: return@remember null, h)
    } ?: return Box(modifier)
    val pager = rememberPagerState { 4 }
    Box(modifier.fillMaxSize().background(Brush.radialGradient(listOf(Glow, Background)))) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally) {
                when (page) {
                    0 -> {
                        Text("Your ${r.name}", style = MaterialTheme.typography.headlineMedium, color = Gold)
                        SwigoPortrait(Res.drawable.swigo_happy, 140.dp)
                        Big("${r.quests}", "quests cleared")
                        Text("+${grouped(r.xp)} XP · ${r.activeDays} active days", style = MaterialTheme.typography.titleMedium, color = Muted)
                    }
                    1 -> {
                        SwigoPortrait(Res.drawable.swigo_proud, 120.dp)
                        Big("${r.floors}", "floors cleared")
                        Text("Longest streak: ${r.longest} days", style = MaterialTheme.typography.titleMedium, color = Ember)
                        r.bestDay?.let { Text("Best day: ${friendlyDate(it)}, +${grouped(r.bestXp)} XP", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center) }
                    }
                    2 -> {
                        SwigoPortrait(Res.drawable.swigo_focused, 120.dp)
                        Big("${r.answers}", "training answers")
                        r.accuracy?.let { Text("$it% right", style = MaterialTheme.typography.titleMedium, color = Emerald) }
                        if (r.focusMin > 0) Text("${r.focusMin} minutes of deep focus", style = MaterialTheme.typography.bodyLarge)
                        r.topTrack?.let { Text("Most time on: $it", style = MaterialTheme.typography.bodyLarge, color = Gold) }
                    }
                    else -> ShareBox("My ${r.name} on ROOT//TO//REAL: ${r.quests} quests, ${r.floors} floors, ${r.longest}-day best streak.") {
                        Column(Modifier.background(Brush.verticalGradient(listOf(Glow, Background)), androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${r.name} ${r.year}", style = MaterialTheme.typography.headlineSmall, color = Gold)
                            SwigoPortrait(Res.drawable.swigo_celebrating, 120.dp, float = false)
                            listOf("${r.quests}" to "quests", "${r.floors}" to "floors", "${r.longest}" to "best streak", "+${grouped(r.xp)}" to "XP").chunked(2).forEach { row ->
                                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                    row.forEach { (v, l) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(v, style = Numeral, color = Ink); Text(l, color = Muted) } }
                                }
                            }
                            Text("ROOT//TO//REAL", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 16.dp))
                        }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { i -> Box(Modifier.size(8.dp).background(if (i == pager.currentPage) Gold else Border, CircleShape)) }
        }
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) { Label("Close") }
    }
}

@Composable
private fun Big(value: String, label: String) {
    Text(value, style = Numeral.copy(fontSize = 64.sp, lineHeight = 72.sp), color = Ink)
    Text(label, style = MaterialTheme.typography.titleMedium, color = Muted)
}
