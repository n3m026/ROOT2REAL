package io.github.luffy016.roottoreal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.luffy016.roottoreal.focus.Focus
import io.github.luffy016.roottoreal.focus.ScreenTime
import io.github.luffy016.roottoreal.hooks.short
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_curious
import io.github.luffy016.roottoreal.res.swigo_disappointed
import io.github.luffy016.roottoreal.res.swigo_proud
import java.time.LocalDate
import java.time.format.TextStyle as NameStyle
import java.util.Locale
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Long.hm() = milliseconds.short()
private fun day(d: LocalDate, locale: Locale, style: NameStyle = NameStyle.SHORT) = d.dayOfWeek.getDisplayName(style, locale)
/** The app's language, read so that a change redraws the names. */
@Composable private fun locale(): Locale = LocalConfiguration.current.locales[0]

/** Bumps once per return to the app, so the numbers are fresh; 0 until the first resume. */
@Composable
private fun resumes(): Int {
    var n by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { n++; onPauseOrDispose { } }
    return n
}

/** What the Quests card shows: today against the line, and yesterday's pay. */
private class Glance(val today: Long, val line: ScreenTime.Baseline?, val paid: Pair<Long, Boolean>?)

/** The Quests card: today's screen time as a budget under the old average. Tapping opens the full page. */
@Composable
fun ScreenTimeCard(modifier: Modifier, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val n = resumes()
    val granted = remember(n) { ScreenTime.granted(ctx) }
    val g by produceState<Glance?>(null, n, granted) {
        if (n == 0 || !granted) return@produceState
        value = withContext(Dispatchers.IO) {
            val b = ScreenTime.baseline(ctx)
            Glance(ScreenTime.day(ctx, LocalDate.now()).total, b, b?.let { ScreenTime.settle(ctx, it) })
        }
    }
    Tile(modifier.fillMaxWidth(), radius = Radius.Medium, onClick = onOpen) {
        if (!granted) Row(verticalAlignment = Alignment.CenterVertically) {
            SwigoPortrait(Res.drawable.swigo_curious, 48.dp, float = false)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Screen time", style = MaterialTheme.typography.titleSmall, color = Ink)
                Text("See the hours you win back from your phone. Every day under your old average pays coins.",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Text("Set up", style = MaterialTheme.typography.labelLarge, color = Gold)
        } else {
            val x = g
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Screen time today", style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f))
                Text(x?.today?.hm() ?: "…", style = Numeral.copy(fontSize = 24.sp, lineHeight = 30.sp), color = Ink)
            }
            val line = x?.line?.msPerDay
            if (x != null && line != null && line > 0) {
                Budget(x.today, line, Modifier.padding(top = 8.dp))
                Text(if (x.today <= line) "${(line - x.today).hm()} left before your old average" else "${(x.today - line).hm()} over your old average",
                    style = MaterialTheme.typography.bodySmall, color = if (x.today <= line) Emerald else Amber, modifier = Modifier.padding(top = 6.dp))
            }
            x?.paid?.let { (under, _) ->
                Text("Yesterday: ${(under * 60_000).hm()} under. +${ScreenTime.UNDER_COINS} coins", style = MaterialTheme.typography.labelLarge,
                    color = Gold, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Today as a bar that fills toward the old average; it turns amber past it. */
@Composable
private fun Budget(today: Long, line: Long, modifier: Modifier) {
    val under = today <= line
    Box(modifier.fillMaxWidth().height(8.dp).clip(ContinuousShape(Radius.Small)).background(Border)
        .semantics { contentDescription = "${today.hm()} of ${line.hm()}" }) {
        Box(Modifier.fillMaxWidth((today.toFloat() / line).coerceIn(0.02f, 1f)).height(8.dp).background(if (under) Emerald else Amber))
    }
}

private class AppUse(val pkg: String, val label: String, val ms: Long, val blockable: Boolean)
private class Report(
    val today: Long, val unlocks: Int, val line: ScreenTime.Baseline?, val days: List<Pair<LocalDate, Long>>,
    val week: List<Pair<LocalDate, Long?>>, val paid: Pair<Long, Boolean>?, val milestone: Int?, val last: Int, val apps: List<AppUse>,
)

private fun report(ctx: android.content.Context): Report {
    val now = LocalDate.now()
    val use = ScreenTime.day(ctx, now)
    val b = ScreenTime.baseline(ctx)
    val days = b?.let { ScreenTime.since(ctx, it) }.orEmpty()
    val paid = b?.let { ScreenTime.settle(ctx, it) }
    val milestone = b?.let { ScreenTime.takeMilestone(ctx, ScreenTime.wonBack(days, it.msPerDay)) }
    val pm = ctx.packageManager
    val prot = Focus.protectedPackages(ctx)
    val apps = use.perApp.entries.sortedByDescending { it.value }.filter { it.value >= 60_000 }.take(6).map { (pkg, ms) ->
        val label = runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrDefault(pkg.substringAfterLast('.'))
        AppUse(pkg, label, ms, pkg !in prot && pm.getLaunchIntentForPackage(pkg) != null)
    }
    val week = (6 downTo 1L).map { now.minusDays(it) }.map { it to ScreenTime.total(ctx, it) } + (now to use.total)
    return Report(use.total, use.unlocks, b, days, week, paid, milestone, ScreenTime.lastMilestone(ctx), apps)
}

/** Screen time before ROOT//TO//REAL and now: the hours won back, the streak under the line, today's apps. */
@Composable
fun ScreenTimeScreen(modifier: Modifier, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val n = resumes()
    val granted = remember(n) { ScreenTime.granted(ctx) }
    val r by produceState<Report?>(null, n, granted) {
        if (n == 0 || !granted) return@produceState
        value = withContext(Dispatchers.IO) { report(ctx) }
    }
    var moment by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(r) { r?.milestone?.let { moment = it } }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Screen time", style = MaterialTheme.typography.titleLarge, color = Ink, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close") }
        }
        val x = r
        when {
            !granted -> Setup()
            x == null -> Text("Counting your screen time…", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(4.dp))
            else -> Body(x)
        }
    }
    moment?.let { h ->
        MomentScreen("$h hours won back", Res.drawable.swigo_celebrating, { moment = null }, accent = Emerald,
            shareText = "$h hours won back from my phone with ROOT//TO//REAL #ROOTTOREAL") { pop ->
            Text("${h}h", style = Numeral.copy(fontSize = 56.sp, lineHeight = 64.sp), color = Ink,
                modifier = Modifier.padding(top = 12.dp).graphicsLayer { scaleX = pop(); scaleY = pop() })
            Text("+${ScreenTime.MILESTONE_COINS} coins", style = MaterialTheme.typography.titleMedium, color = Gold, textAlign = TextAlign.Center)
            Text("Time that went to your roadmap, not your feed.", style = MaterialTheme.typography.bodyMedium, color = Muted,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Separate, plain disclosure before the system switch, as for Accessibility. */
@Composable
private fun Setup() {
    val ctx = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SwigoPortrait(Res.drawable.swigo_curious, 96.dp, Modifier.align(Alignment.CenterHorizontally))
        Text("How many hours will you win back?", style = MaterialTheme.typography.titleLarge, color = Ink)
        Text("Android already counts how long each app is open. With Usage access, ROOT//TO//REAL reads that count to show your screen time before you started and now, and pays ${ScreenTime.UNDER_COINS} coins for every day under your old average.")
        Text("It sees app names and times only: nothing on your screen, no messages. It keeps one number per day. Nothing leaves your phone: this app has no internet access.")
        Button(onClick = { ScreenTime.openSettings(ctx) }, Modifier.fillMaxWidth()) { Text("Turn on Usage access") }
        Text("Find ROOT//TO//REAL in the list, switch it on, then come back here.", style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@Composable
private fun Body(r: Report) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(Focus.chosenApps(ctx)) }
    val line = r.line
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (line == null) Tile(Modifier.fillMaxWidth()) {
            Text("Android has no usage record yet. Come back tomorrow: your old average is worked out from what it keeps.",
                style = MaterialTheme.typography.bodyMedium, color = Ink)
        } else {
            Hero(r, line)
            BeforeNow(r, line)
        }
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("Today", style = MaterialTheme.typography.titleSmall, color = Ink)
                    if (r.unlocks > 0) Text(if (r.unlocks == 1) "1 unlock" else "${r.unlocks} unlocks", style = MaterialTheme.typography.labelMedium, color = Muted)
                }
                Text(r.today.hm(), style = Numeral.copy(fontSize = 28.sp, lineHeight = 34.sp), color = Ink)
            }
            if (line != null && line.msPerDay > 0) {
                Budget(r.today, line.msPerDay, Modifier.padding(top = 10.dp))
                Text(if (r.today <= line.msPerDay) "${(line.msPerDay - r.today).hm()} left before your old average"
                    else "${(r.today - line.msPerDay).hm()} over your old average. Block the worst one below.",
                    style = MaterialTheme.typography.bodySmall, color = if (r.today <= line.msPerDay) Emerald else Amber, modifier = Modifier.padding(top = 6.dp))
            }
            if (r.apps.isEmpty()) Text("No app over a minute yet today.", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(top = 10.dp))
            r.apps.forEach { a ->
                AppLine(a, a.pkg in chosen) { chosen = if (a.pkg in chosen) chosen - a.pkg else chosen + a.pkg; Focus.setChosenApps(ctx, chosen) }
            }
            if (r.apps.any { it.blockable }) Text("Block puts the app on your F*CK//DISTRACTIONS list: it goes dark when you lock in, and waits for a quest when Earn your scroll is on.",
                style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
        }
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            Text("Last 7 days", style = MaterialTheme.typography.titleSmall, color = Ink)
            Week(r.week, line?.msPerDay, Modifier.padding(top = 10.dp))
            if (line != null) Text("Dashed line: your old average, ${line.msPerDay.hm()} a day.", style = MaterialTheme.typography.bodySmall, color = Muted,
                modifier = Modifier.padding(top = 6.dp))
        }
        Text("Android counts this; ROOT//TO//REAL reads it on your phone and keeps one number per day. Time in ROOT//TO//REAL and on your home screen doesn't count.",
            style = MaterialTheme.typography.bodySmall, color = Muted)
        TextButton(onClick = { ScreenTime.openSettings(ctx) }) { Text("Usage access settings") }
    }
}

/** The payoff: hours won back (net), counting up, with the streak and the next milestone. */
@Composable
private fun Hero(r: Report, line: ScreenTime.Baseline) {
    val won = ScreenTime.wonBack(r.days, line.msPerDay)
    val streak = ScreenTime.streak(r.days, line.msPerDay)
    Tile(Modifier.fillMaxWidth(), glow = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SwigoPortrait(if (r.days.isEmpty() || won > 0) Res.drawable.swigo_proud else Res.drawable.swigo_disappointed, 88.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                when {
                    r.days.isEmpty() -> {
                        Text("Your line: ${line.msPerDay.hm()} a day", style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text("Stay under it today. Every day under pays ${ScreenTime.UNDER_COINS} coins.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    }
                    won > 0 -> {
                        CountingText((won / 60_000).toInt(), Numeral.copy(fontSize = 40.sp, lineHeight = 48.sp), Emerald) { (it * 60_000L).hm() }
                        val first = r.days.first().first; val loc = locale()
                        Text("won back since ${day(first, loc)} ${first.dayOfMonth} ${first.month.getDisplayName(NameStyle.SHORT, loc)}",
                            style = MaterialTheme.typography.labelLarge, color = Muted)
                    }
                    else -> {
                        Text("${(-won).hm()} over", style = Numeral.copy(fontSize = 32.sp, lineHeight = 40.sp), color = Amber)
                        Text("your old average so far. One good day turns it around.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    }
                }
                if (streak > 0) Text(if (streak == 1) "1 day under the line" else "$streak days in a row under the line",
                    style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 6.dp))
            }
        }
        r.paid?.let { (under, _) ->
            Text("Yesterday: ${(under * 60_000).hm()} under your old average. +${ScreenTime.UNDER_COINS} coins",
                style = MaterialTheme.typography.labelLarge, color = Gold, modifier = Modifier.padding(top = 10.dp))
        }
        val hours = won / 3_600_000f
        ScreenTime.MILESTONES.firstOrNull { it > hours }?.let { next ->
            val prev = ScreenTime.MILESTONES.lastOrNull { it <= hours } ?: 0
            Text("Next: $next hours won back", style = MaterialTheme.typography.labelLarge, color = Ink, modifier = Modifier.padding(top = 12.dp))
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(ContinuousShape(Radius.Small)).background(Border)
                .semantics { contentDescription = "%.1f of $next hours".format(hours.coerceAtLeast(0f)) }) {
                Box(Modifier.fillMaxWidth(((hours - prev) / (next - prev)).coerceIn(0.02f, 1f)).height(8.dp).background(Gold))
            }
        }
    }
}

/** Before vs now, a day: the whole point, said in numbers and in hours a month. */
@Composable
private fun BeforeNow(r: Report, line: ScreenTime.Baseline) {
    val recent = r.days.takeLast(7)
    Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
        Row {
            Column(Modifier.weight(1f)) {
                Text(line.label, style = MaterialTheme.typography.labelMedium, color = Muted)
                Text(line.msPerDay.hm(), style = Numeral.copy(fontSize = 28.sp, lineHeight = 34.sp), color = Ink)
                Text("a day", style = MaterialTheme.typography.labelMedium, color = Muted)
            }
            Column(Modifier.weight(1f)) {
                Text(if (recent.size < 7) "Since then" else "Last 7 days", style = MaterialTheme.typography.labelMedium, color = Muted)
                if (recent.isEmpty()) Text("—", style = Numeral.copy(fontSize = 28.sp, lineHeight = 34.sp), color = Muted)
                else {
                    val now = recent.sumOf { it.second } / recent.size
                    Text(now.hm(), style = Numeral.copy(fontSize = 28.sp, lineHeight = 34.sp), color = if (now < line.msPerDay) Emerald else Amber)
                    Text("a day", style = MaterialTheme.typography.labelMedium, color = Muted)
                }
            }
        }
        if (recent.isNotEmpty()) {
            val now = recent.sumOf { it.second } / recent.size
            val diff = line.msPerDay - now
            Text(if (diff > 0) "${diff.hm()} less a day (${diff * 100 / maxOf(1, line.msPerDay)}% down). At this pace that's ${diff * 30 / 3_600_000} hours a month back."
                else "${(-diff).hm()} more a day than before. Block the app that eats the most below.",
                style = MaterialTheme.typography.bodyMedium, color = if (diff > 0) Emerald else Amber, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun AppLine(a: AppUse, blocked: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, a.pkg) {
        value = withContext(Dispatchers.IO) { runCatching { ctx.packageManager.getApplicationIcon(a.pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        val bmp = icon
        if (bmp != null) Image(bmp, contentDescription = null, modifier = Modifier.size(32.dp)) else Spacer(Modifier.size(32.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(a.label, style = MaterialTheme.typography.bodyLarge, color = Ink, maxLines = 1)
            Text(a.ms.hm(), style = MaterialTheme.typography.labelMedium, color = Muted)
        }
        if (a.blockable) {
            val shape = ContinuousShape(Radius.Small)
            Box(Modifier.heightIn(min = 40.dp).clip(shape).background(if (blocked) Crimson.copy(alpha = 0.18f) else Card)
                .border(1.dp, if (blocked) Crimson else Border, shape)
                .toggleable(blocked, role = Role.Switch) { onToggle() }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text(if (blocked) "Blocked" else "Block", style = MaterialTheme.typography.labelLarge, color = if (blocked) Crimson else Ink)
            }
        }
    }
}

/** Seven bars, today last (paler: still running), against the dashed old-average line. Bars grow in once. */
@Composable
private fun Week(week: List<Pair<LocalDate, Long?>>, line: Long?, modifier: Modifier) {
    val still = rememberReducedMotion()
    val loc = locale()
    val grow = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(700)) }
    val max = maxOf(line ?: 0L, week.maxOf { it.second ?: 0L }, 1L) * 1.15f // headroom, so the line never sits on the top edge
    val under = Emerald; val over = Amber; val empty = Border; val dash = Gold
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        contentDescription = week.joinToString(", ") { (d, ms) -> "${day(d, loc, NameStyle.FULL)} ${ms?.hm() ?: "no record"}" } +
            (line?.let { ". Old average ${it.hm()}" } ?: "")
    }) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val slot = size.width / week.size; val w = slot * 0.56f; val r = CornerRadius(6.dp.toPx())
            week.forEachIndexed { i, (_, ms) ->
                val x = i * slot + (slot - w) / 2
                if (ms == null) { drawRoundRect(empty, Offset(x, size.height - 4.dp.toPx()), Size(w, 4.dp.toPx()), r); return@forEachIndexed }
                val h = maxOf(4.dp.toPx(), ms / max * size.height * grow.value)
                val c = if (line == null || ms <= line) under else over
                drawRoundRect(if (i == week.lastIndex) c.copy(alpha = 0.5f) else c, Offset(x, size.height - h), Size(w, h), r)
            }
            line?.let {
                val y = size.height - it / max * size.height
                drawLine(dash, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            week.forEachIndexed { i, (d, _) ->
                Text(if (i == week.lastIndex) "Today" else day(d, loc, NameStyle.NARROW), style = MaterialTheme.typography.labelMedium,
                    color = Muted, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            }
        }
    }
}
