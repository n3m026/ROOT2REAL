package io.github.luffy016.roottoreal.ui

import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Castle
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import io.github.luffy016.roottoreal.AppViewModel
import io.github.luffy016.roottoreal.ImportUi
import io.github.luffy016.roottoreal.TodayUi
import io.github.luffy016.rtr.Finding
import io.github.luffy016.rtr.Occurrences
import io.github.luffy016.rtr.DayStatus
import androidx.compose.runtime.collectAsState
import io.github.luffy016.rtr.Severity
import io.github.luffy016.rtr.Schedule
import io.github.luffy016.rtr.daysBetween
import io.github.luffy016.rtr.systemZone
import io.github.luffy016.rtr.today
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import io.github.luffy016.rtr.RtrLoader
import io.github.luffy016.rtr.SourceFile
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readString
import io.github.vinceglb.filekit.size
import io.github.vinceglb.filekit.write

@Composable
fun RoadmapScreen(vm: AppViewModel, importUi: ImportUi, today: TodayUi?, modifier: Modifier) {
    val files = rememberFileActions(vm)
    when (importUi) {
        ImportUi.Working -> Column(modifier.padding(32.dp)) { CircularProgressIndicator(); Text("Checking your roadmap…") }
        is ImportUi.Failed -> Findings(importUi.findings, modifier, onBack = vm::cancelImport, onPasteMore = files.pasteMore.takeIf { importUi.pasted })
        is ImportUi.Preview -> Preview(importUi, modifier, onCancel = vm::cancelImport, onActivate = { start, join -> vm.confirmImport(importUi, start, join) },
            onUpdate = { reopen -> vm.confirmUpdate(importUi, reopen) }, onPasteMore = files.pasteMore.takeIf { importUi.pasted })
        ImportUi.Idle -> if (today == null) Welcome(modifier, files) else WorldMap(vm, today, modifier)
    }
}

/** System file pickers for import, backup and restore, plus pasting an AI reply, shared by the Plan tab and Settings. */
class FileActions(val import: () -> Unit, val backup: () -> Unit, val restore: () -> Unit, val paste: () -> Unit, val pasteMore: () -> Unit)

@Suppress("DEPRECATION") // LocalClipboardManager reads plain text the same way on every platform
@Composable
fun rememberFileActions(vm: AppViewModel): FileActions {
    val scope = rememberCoroutineScope()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val picker = rememberFilePickerLauncher(type = FileKitType.File(listOf("json", "txt")), mode = FileKitMode.Multiple()) { files ->
        scope.launch {
            val picked = files.orEmpty()
            val tooBig = picked.firstOrNull { it.size() > RtrLoader.MAX_BYTES }?.name
            vm.importFiles(if (tooBig != null) emptyList() else picked.map { SourceFile(it.name, it.readString()) }, tooBig)
        }
    }
    val saver = rememberFileSaverLauncher(dialogSettings = io.github.vinceglb.filekit.dialogs.FileKitDialogSettings.createDefault()) { file -> file?.let { f -> vm.export { bytes -> f.write(bytes) } } }
    val restorer = rememberFilePickerLauncher(type = FileKitType.File(listOf("json"))) { file ->
        file?.let { f -> scope.launch { vm.pickRestore(if (f.size() > 200L * 1024 * 1024) null else f.readString()) } }
    }
    return FileActions(
        paste = { vm.paste(clipboard.getText()?.text, append = false) },
        pasteMore = { vm.paste(clipboard.getText()?.text, append = true) },
        import = { picker.launch() },
        backup = { saver.launch("rtr-backup-${today()}", "json") },
        restore = { restorer.launch() },
    )
}

/** First run: what the app does, in three steps. */
@Composable
fun Welcome(modifier: Modifier, files: FileActions) {
    Column(modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Welcome to ROOT//TO//REAL", style = MaterialTheme.typography.headlineSmall)
        Text("Turn a study plan into a simple daily to-do list.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        listOf(
            "1. Add your plan" to "Copy your AI's reply and tap Paste, or pick the roadmap file(s).",
            "2. Do today's tasks" to "Each day shows only what's due today. Tick tasks off as you go.",
            "3. Practise and focus" to "Answer a few quick cards a day, and block distracting apps while you study.",
        ).forEach { (t, b) -> Column { Text(t, style = MaterialTheme.typography.titleMedium); Text(b, style = MaterialTheme.typography.bodyMedium) } }
        Button(onClick = files.paste, Modifier.fillMaxWidth()) { Label("Paste roadmap from AI chat") }
        OutlinedButton(onClick = files.import, Modifier.fillMaxWidth()) { Label("Choose roadmap file(s)") }
        OutlinedButton(onClick = files.restore, Modifier.fillMaxWidth()) { Label("Restore a backup") }
    }
}

@Composable
@Suppress("DEPRECATION")
private fun Findings(findings: List<Finding>, modifier: Modifier, onBack: () -> Unit, onPasteMore: (() -> Unit)?) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    LazyColumn(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("This file can't be added yet", style = MaterialTheme.typography.titleLarge)
            Text("We found ${findings.count { it.severity == Severity.ERROR }} problem(s) in it. If an AI tool or someone else made the file, copy the report below and send it back to them. It explains exactly what to fix.")
            Button(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(report(findings))) }) { Text("Copy report") }
            onPasteMore?.let { OutlinedButton(onClick = it) { Label("Paste the next AI reply") } }
            OutlinedButton(onClick = onBack) { Label("Back") }
        }
        items(findings) { f ->
            Column {
                Text("${f.code} · ${f.file}${if (f.path.isNotEmpty()) " · ${f.path}" else ""}", style = MaterialTheme.typography.labelSmall, color = if (f.severity == Severity.ERROR) MaterialTheme.colorScheme.error else Amber)
                Text(f.message)
            }
        }
    }
}

/** VALIDATION.md §8 repair report: facts about the file only, no personal data. */
private fun report(findings: List<Finding>) = buildString {
    appendLine("RTR validation report")
    appendLine("Result: ${findings.count { it.severity == Severity.ERROR }} errors, ${findings.count { it.severity == Severity.WARNING }} warnings")
    findings.forEachIndexed { i, f -> appendLine("${i + 1}. RTR-${f.code}  ${f.file}  ${f.path}\n   ${f.message}") }
    appendLine("\nFix only the listed items. Keep every id unchanged. Return the corrected objects as RTR 1.0 JSON.")
}


@Composable
private fun Preview(p: ImportUi.Preview, modifier: Modifier, onCancel: () -> Unit, onActivate: (LocalDate, Int) -> Unit, onUpdate: (Boolean) -> Unit, onPasteMore: (() -> Unit)?) {
    val r = p.roadmap; val meta = r.roadmap!!
    // Same logical date the engine uses (RTR §16.1), so "day N" here matches Today.
    val today = Schedule.logicalDate(io.github.luffy016.roottoreal.data.SimClock.now(), systemZone(), LocalTime.parse(r.settings?.profile?.dayStartsAt ?: "04:00"))
    val suggested = r.settings?.profile?.startDate?.let(LocalDate::parse)
    val tasks = r.days.sumOf { it.tasks.size }
    LazyColumn(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(meta.title, style = MaterialTheme.typography.headlineSmall)
            meta.subtitle?.let { Text(it) }
            Text("by ${meta.authors.joinToString { it.name }} · v${meta.version} · ${meta.durationDays} days · ${meta.subject}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$tasks tasks over ${meta.durationDays} days${if (r.questions.isNotEmpty()) " · ${r.questions.size} practice questions" else ""}")
            meta.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 6, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            onPasteMore?.let {
                Text("Did the AI send more days in another reply? Copy it and add it here.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                OutlinedButton(onClick = it, Modifier.fillMaxWidth()) { Label("Paste the next AI reply") }
            }
        }
        if (p.warnings.isNotEmpty()) item { Text("${p.warnings.size} warning(s)", color = Amber) }
        items(p.warnings) { Text("${it.code}: ${it.message}", style = MaterialTheme.typography.bodySmall) }
        p.update?.let { u ->
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Update your active roadmap", style = MaterialTheme.typography.titleMedium)
                Text("${u.diff.added.size} added · ${u.diff.removed.size} removed · ${u.diff.significant.size} changed · ${u.diff.minor.size} small edits · ${u.diff.renamed.size} renamed")
                Text("Your progress, XP and history are kept. Removed tasks stay in your history.", style = MaterialTheme.typography.bodySmall)
            }
            if (u.changedCompleted.isEmpty()) item {
                Button(onClick = { onUpdate(false) }, Modifier.fillMaxWidth()) { Text("Update and keep progress") }
            } else {
                item { Text("${u.changedCompleted.size} task(s) you completed changed meaning. Keep them completed, or redo them?", color = Amber) }
                items(u.changedCompleted) { id -> Text("• " + (p.roadmap.days.flatMap { it.tasks }.firstOrNull { it.id == id }?.title ?: id), style = MaterialTheme.typography.bodySmall) }
                item {
                    Button(onClick = { onUpdate(false) }, Modifier.fillMaxWidth()) { Text("Update, keep them completed") }
                    OutlinedButton(onClick = { onUpdate(true) }, Modifier.fillMaxWidth()) { Text("Update, reopen them") }
                }
            }
            item { Text("Or start fresh as a new run (old progress stays in history):", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp)) }
        }
        item {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            if (suggested != null && suggested < today) {
                val day = daysBetween(suggested, today).toInt() + 1
                Button(onClick = { onActivate(suggested, day.coerceIn(1, meta.durationDays + 1)) }, Modifier.fillMaxWidth()) {
                    Text("Follow the roadmap's dates (today is day $day)")
                }
                Text("Days before today are recorded as before you joined, never as missed.", style = MaterialTheme.typography.bodySmall)
            } else if (suggested != null) {
                Button(onClick = { onActivate(suggested, 1) }, Modifier.fillMaxWidth()) { Text("Start on $suggested") }
            }
            OutlinedButton(onClick = { onActivate(today, 1) }, Modifier.fillMaxWidth()) { Text("Start at day 1 today") }
            OutlinedButton(onClick = onCancel, Modifier.fillMaxWidth()) { Label("Cancel") }
        }
    }
}

/** Floors of one stretch of the journey (a castle's stage), with today's floor highlighted. */
@Composable
internal fun FloorList(vm: AppViewModel, ui: TodayUi, range: IntRange, modifier: Modifier) {
    val r = ui.active.roadmap; val n = r.roadmap!!.durationDays
    val byDay = r.days.associateBy { it.day }
    val records by vm.repo.daysFlow(ui.active.enrollment.id).collectAsState(emptyList())
    val result = records.associate { it.day to it.result }
    val current = (ui.mission.status as? DayStatus.Journey)?.day ?: 0
    var open by rememberSaveable { mutableStateOf(current) }
    // Start the map at today's floor instead of the entrance.
    val list = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = if (current in range) current - range.first else 0)
    // Current floor glows softly so it's easy to find while scrolling.
    val glow = androidx.compose.animation.core.rememberInfiniteTransition(label = "glow").animateFloat(
        0.35f, 0.9f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1200), androidx.compose.animation.core.RepeatMode.Reverse), label = "g")
    LazyColumn(modifier.padding(horizontal = 16.dp), state = list) {
        items(range.toList(), key = { it }) { d ->
            val day = byDay[d]
            val phase = r.phases.firstOrNull { d in it.fromDay..it.toDay }
            if (phase != null && phase.fromDay == d && d != range.first) Text(phase.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Gold,
                modifier = Modifier.padding(start = 56.dp, top = 16.dp, bottom = 8.dp))
            val date = ui.active.schedule.dateOf(d, ui.active.plan)
            val gate = day?.type == "assessment"
            val res = result[d]
            val (nodeColor, label) = when {
                d == current -> Gold to "You are here"
                res == "COMPLETE" || res == "REST" -> Emerald to "Cleared"
                res == "PARTIAL" -> Amber to "Partly cleared"
                res == "MISSED" -> Amber to "Missed"
                res == "BEFORE_ENROLLMENT" -> Muted to "Before you joined"
                gate -> Crimson to "Boss gate"
                else -> Border to ""
            }
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).clickable { open = if (open == d) -1 else d }) {
                // Path column: line through every floor, with a node per floor.
                Box(Modifier.width(40.dp).heightIn(min = 64.dp), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.width(2.dp).fillMaxHeight().background(Border))
                    Box(Modifier.padding(top = 16.dp).size(if (d == current) 26.dp else 20.dp)
                        // Glow read in the draw phase only, so the list item isn't recomposed every frame.
                        .drawBehind { drawCircle(if (d == current) Gold.copy(alpha = glow.value) else Card) }
                        .border(2.dp, nodeColor, androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center) {
                        when {
                            res == "COMPLETE" || res == "REST" -> Icon(androidx.compose.material.icons.Icons.Filled.Check, null, tint = Emerald, modifier = Modifier.size(12.dp))
                            gate -> Icon(androidx.compose.material.icons.Icons.Filled.Castle, null, tint = Crimson, modifier = Modifier.size(12.dp))
                        }
                    }
                }
                Column(Modifier.weight(1f).padding(start = 16.dp, top = 8.dp, bottom = 8.dp)
                    .then(if (d == current) Modifier.background(CardRaised, ContinuousShape(Radius.Medium)).border(1.dp, Gold, ContinuousShape(Radius.Medium)).padding(16.dp) else Modifier)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Floor $d · ${friendlyDate(date)}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                            color = if (d == current) Gold else Ink)
                        if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelMedium, color = nodeColor)
                    }
                    if (open == d) {
                        day?.tasks?.forEach { Text("• ${it.title} (${duration(it.durationMinutes)})", style = MaterialTheme.typography.bodySmall) }
                        r.routines.filter { d in Occurrences.daysFor(it, n) }.forEach { Text("• ${it.title} (daily)", style = MaterialTheme.typography.bodySmall) }
                    } else day?.tasks?.firstOrNull()?.let { Text(it.title, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1) }
                }
            }
        }
    }
}

@Composable
fun ReminderRow() {
    val prefs = io.github.luffy016.roottoreal.ReminderPrefs
    var on by remember { mutableStateOf(prefs.enabled()) }
    // null = learned: 15 minutes before you usually start (shown with the time it learned).
    var picked by remember { mutableStateOf(prefs.pickedMinutes()) }
    val habit = remember { io.github.luffy016.roottoreal.hooks.Hooks.snapshot()?.habit }
    var picking by remember { mutableStateOf(false) }
    fun label(m: Int) = "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}"
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("Daily reminder", Modifier.weight(1f))
        TextButton(onClick = { picking = true }) { Text(picked?.let(::label) ?: ("Auto · " + label(prefs.morning(habit)))) }
        Switch(checked = on, onCheckedChange = { on = it; prefs.set(it, picked ?: prefs.morning(habit)); if (picked == null) prefs.useHabit() })
    }
    if (picking) {
        val start = picked ?: prefs.morning(habit)
        val state = androidx.compose.material3.rememberTimePickerState(start / 60, start % 60, is24Hour = true)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = {
                picked = state.hour * 60 + state.minute; picking = false
                prefs.set(on, picked!!)
            }) { Text("Set") } },
            dismissButton = { TextButton(onClick = { picked = null; picking = false; prefs.useHabit() }) { Text("Auto") } },
            title = { Text("Auto learns when you usually start") },
            text = { androidx.compose.material3.TimePicker(state) },
        )
    }
}
