@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.res.Res
import androidx.compose.foundation.background
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_proud
import io.github.luffy016.roottoreal.res.swigo_sleepy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.TodayUi
import io.github.luffy016.roottoreal.data.JournalEntity
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.WeekReport
import io.github.luffy016.roottoreal.data.weekReport

/**
 * The small Markdown subset roadmap authors use: **bold**, `code`, [links](https://...), "- " bullets, line breaks.
 * Only http(s) links become tappable; everything else stays plain text.
 */
fun richText(src: String, link: Color): AnnotatedString = buildAnnotatedString {
    val token = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\[([^\]]+)]\((https?://[^)\s]+)\)""")
    src.lines().forEachIndexed { i, raw ->
        if (i > 0) append('\n')
        val line = if (raw.trimStart().startsWith("- ") || raw.trimStart().startsWith("* ")) "• " + raw.trimStart().drop(2) else raw
        var pos = 0
        token.findAll(line).forEach { m ->
            append(line.substring(pos, m.range.first))
            when {
                m.groupValues[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(m.groupValues[1]) }
                m.groupValues[2].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(m.groupValues[2]) }
                else -> withLink(LinkAnnotation.Url(m.groupValues[4], TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline)))) {
                    append(m.groupValues[3])
                }
            }
            pos = m.range.last + 1
        }
        append(line.substring(pos))
    }
}

private val FEELINGS = listOf("Rough", "Meh", "Okay", "Good", "Great")

/** End-of-day note with SWIGO: how it felt and what you learned. Saved per day; editable until the day closes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalCard(entry: JournalEntity?, cleared: Boolean, onSave: (String, Int) -> Unit) {
    var editing by rememberSaveable(entry?.updatedAt) { mutableStateOf(entry == null) }
    var text by rememberSaveable(entry?.updatedAt) { mutableStateOf(entry?.text.orEmpty()) }
    var feeling by rememberSaveable(entry?.updatedAt) { mutableIntStateOf(entry?.feeling ?: 3) }
    Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SwigoPortrait(Res.drawable.swigo_focused, 56.dp, float = false)
            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                Text("Journal", style = MaterialTheme.typography.titleMedium)
                Text(if (cleared) "Floor cleared. What did you learn today?" else "Before you rest: how did today go?", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        if (!editing && entry != null) {
            Text("${FEELINGS[entry.feeling]}: ${entry.text}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            TextButton(onClick = { editing = true }) { Text("Edit note") }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                FEELINGS.forEachIndexed { i, f -> FilterChip(selected = feeling == i, onClick = { feeling = i }, label = { Text(f) }) }
            }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 2,
                placeholder = { Text("One thing I learned, one thing that was hard...") })
            Button(onClick = { onSave(text.trim(), feeling); editing = false }, enabled = text.isNotBlank(), modifier = Modifier.padding(top = 8.dp)) { Text("Save note") }
        }
    }
}

/** All notes, newest first (Log tab). */
@Composable
fun JournalList(entries: List<JournalEntity>) {
    if (entries.isEmpty()) { Text("No notes yet. SWIGO asks at the end of each floor.", style = MaterialTheme.typography.bodySmall, color = Muted); return }
    entries.take(60).forEach { j ->
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(friendlyDate(kotlinx.datetime.LocalDate.parse(j.logicalDate)) + (j.day?.let { ", floor $it" } ?: "") + " · " + FEELINGS[j.feeling],
                style = MaterialTheme.typography.titleSmall)
            Text(j.text, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        HorizontalDivider(color = Border)
    }
}

/** Camp mode: pause the journey for a few days. Later floors move back; paused days never break the streak. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CampDialog(canStartToday: Boolean, maxDays: Int, onDismiss: () -> Unit, onCamp: (startTomorrow: Boolean, days: Int) -> Unit) {
    var days by rememberSaveable { mutableIntStateOf(2) }
    var tomorrow by rememberSaveable { mutableStateOf(true) }
    AlertDialog(onDismissRequest = onDismiss, icon = { SwigoPortrait(Res.drawable.swigo_sleepy, 72.dp, float = false) },
        title = { Text("Make camp") },
        text = {
            Column {
                Text("Pause the journey for a few days: sick, travelling, exams. Later floors move back, and paused days never break your streak.",
                    style = MaterialTheme.typography.bodyMedium)
                Text("How long?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 7, 14).filter { it <= maxDays }.forEach { d -> FilterChip(selected = days == d, onClick = { days = d }, label = { Text(if (d == 1) "1 day" else "$d days") }) }
                }
                Text("Starting", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tomorrow, onClick = { tomorrow = true }, label = { Text("Tomorrow") })
                    if (canStartToday) FilterChip(selected = !tomorrow, onClick = { tomorrow = false }, label = { Text("Today") })
                }
            }
        },
        confirmButton = { Button(onClick = { onCamp(tomorrow, days); onDismiss() }) { Text("Make camp") } },
        dismissButton = { TextButton(onClick = onDismiss) { Label("Cancel") } })
}

/** The week in numbers with SWIGO (Sunday notification, Log tab). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekReportSheet(repo: Repo, ui: TodayUi, onDismiss: () -> Unit) {
    val r by produceState<WeekReport?>(null, ui) { value = repo.weekReport(ui.active) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Card) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            val good = (r?.floorsCleared ?: 0) >= 5
            Row(verticalAlignment = Alignment.CenterVertically) {
                SwigoPortrait(if (good) Res.drawable.swigo_proud else Res.drawable.swigo_focused, 88.dp)
                Column(Modifier.padding(start = 8.dp)) {
                    Text("Week report", style = MaterialTheme.typography.headlineSmall)
                    Text(if (good) "Sugoi week, Boss!" else "Every floor counts. Next week we push.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
            val rep = r ?: return@Column
            io.github.luffy016.roottoreal.hooks.ShareBox("My week on ROOT//TO//REAL: ${rep.floorsCleared} floors cleared, ${rep.streak}-day streak.", Modifier.padding(top = 16.dp)) {
                Column(Modifier.background(Card).padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tile(Modifier.weight(1f)) { CountingText(rep.floorsCleared, MaterialTheme.typography.headlineMedium, Emerald); Text("of ${rep.floorsTotal} floors cleared", style = MaterialTheme.typography.labelMedium, color = Muted) }
                        Tile(Modifier.weight(1f)) { CountingText(rep.xp, MaterialTheme.typography.headlineMedium, Gold, format = { "+${grouped(it)}" }); Text("XP this week", style = MaterialTheme.typography.labelMedium, color = Muted) }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tile(Modifier.weight(1f)) { CountingText(rep.streak, MaterialTheme.typography.headlineMedium, Ember); Text("day streak", style = MaterialTheme.typography.labelMedium, color = Muted) }
                        Tile(Modifier.weight(1f)) { Text(rep.rightPct?.let { "$it%" } ?: "–", style = MaterialTheme.typography.headlineMedium); Text("right in training", style = MaterialTheme.typography.labelMedium, color = Muted) }
                    }
                    // The picture travels without the sheet around it, so it names itself.
                    Text("My week on ROOT//TO//REAL", style = MaterialTheme.typography.labelLarge, color = Muted, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (rep.weak.isNotEmpty()) {
                Text("Trickiest this week", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                rep.weak.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                Text("Train them with \"Weak cards\" in Training.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            rep.nextGate?.let { g ->
                Text("Coming up", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                Text("Boss gate on floor $g" + (rep.nextStage?.let { ", $it" } ?: "") + ", " + when (rep.nextGateInDays) { 0L -> "today"; 1L -> "tomorrow"; else -> "in ${rep.nextGateInDays} days" } + ".",
                    style = MaterialTheme.typography.bodyMedium, color = Crimson)
            }
        }
    }
}

/** The Journal: its own place (next to Settings), so Quests stays about today's quests. */
@Composable
fun JournalScreen(repo: Repo, ui: TodayUi?, modifier: Modifier, onSave: (String, Int) -> Unit, onClose: () -> Unit) {
    androidx.compose.ui.backhandler.BackHandler(onBack = onClose)
    val entries by (ui?.let { repo.journalFlow(it.active.enrollment.id) } ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsState(emptyList())
    androidx.compose.foundation.lazy.LazyColumn(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Journal", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Label("Done") }
            }
            Text("One line a day: how it felt, what you learned. It helps on hard days to see how far you've come.",
                style = MaterialTheme.typography.bodySmall, color = Muted)
            if (ui != null) {
                val today = ui.mission.date.toString()
                val cleared = ui.mission.items.filter { it.task.priority == "required" }.let { r -> r.isNotEmpty() && r.all { it.done } }
                Box(Modifier.padding(vertical = 16.dp)) { JournalCard(entries.firstOrNull { it.logicalDate == today }, cleared, onSave) }
                Text("Earlier", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            }
        }
        item { JournalList(entries.filter { it.logicalDate != ui?.mission?.date?.toString() }) }
    }
}
