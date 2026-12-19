@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.Codes
import io.github.luffy016.apply.Event
import io.github.luffy016.apply.EventState
import io.github.luffy016.apply.EventType
import io.github.luffy016.apply.Issue
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.TrackerExport
import io.github.luffy016.apply.TrackerImport
import io.github.luffy016.apply.Uni
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.apply.events
import io.github.luffy016.apply.expiryWarnings
import io.github.luffy016.apply.merge
import io.github.luffy016.apply.remindersOn
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_curious
import io.github.luffy016.roottoreal.ui.Amber
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.EmptyState
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.SwigoPortrait
import io.github.luffy016.roottoreal.ui.Tile
import io.github.luffy016.roottoreal.ui.friendlyDate
import io.github.luffy016.rtr.today
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private enum class Section(val label: String) { Unis("Universities"), Docs("Documents"), Calendar("Calendar") }

/** The admissions tracker: universities, the shared document vault and the deadline calendar, all on the device. */
@Composable
fun ApplyScreen(modifier: Modifier, onClose: () -> Unit) {
    val tracker by TrackerStore.tracker.collectAsState()
    var section by rememberSaveable { mutableStateOf(Section.Unis) }
    var openUni by rememberSaveable { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<Pair<String, List<Issue>>?>(null) }
    val scope = rememberCoroutineScope()
    val today = today()
    BackHandler { if (openUni != null) openUni = null else onClose() }

    val importer = rememberFilePickerLauncher(type = FileKitType.File(listOf("xlsx"))) { file ->
        file ?: return@rememberFilePickerLauncher
        scope.launch {
            val r = TrackerImport.read(file.readBytes())
            val fresh = r.tracker
            report = if (fresh == null) "Nothing was imported" to r.issues else {
                val old = TrackerStore.load()
                val (t, mergeIssues) = if (old != null) merge(old, fresh) else fresh to emptyList()
                TrackerStore.save(t)
                (if (old != null) "Updated: ${t.unis.size} universities" else "Imported ${t.unis.size} universities") to (r.issues + mergeIssues)
            }
        }
    }
    val xlsxSaver = rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) { f ->
        val t = tracker ?: return@rememberFileSaverLauncher
        f?.let { scope.launch { it.write(TrackerExport.xlsx(t, today)) } }
    }
    val icsSaver = rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) { f ->
        val t = tracker ?: return@rememberFileSaverLauncher
        f?.let { scope.launch { it.write(TrackerExport.ics(t, today).encodeToByteArray()) } }
    }

    report?.let { (title, issues) ->
        AlertDialog(onDismissRequest = { report = null }, confirmButton = { TextButton(onClick = { report = null }) { Text("OK") } },
            title = { Text(title) },
            text = {
                LazyColumn(Modifier.height(320.dp)) {
                    if (issues.isEmpty()) item { Text("No problems found.") }
                    items(issues) { i -> Text("• ${i.where}: ${i.message}", color = if (i.error) Crimson else Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            })
    }

    val t = tracker
    if (t == null) {
        Column(modifier.padding(horizontal = 16.dp)) {
            Header("Applications", onClose)
            EmptyState(Modifier.weight(1f), "Track your university applications",
                "Import your shortlist workbook (.xlsx). Documents, readiness and deadline reminders are worked out on this device; nothing is uploaded anywhere.") {
                Button(onClick = { importer.launch() }, Modifier.padding(top = 16.dp)) { Text("Import workbook") }
            }
        }
        return
    }
    openUni?.let { id -> t.uni(id)?.let { return UniDetail(t, it, today, modifier) { openUni = null } } }

    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Header("Applications · ${t.profile.targetIntake.ifBlank { t.profile.targetCountry }}", onClose) }
        item { Summary(t, today) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Section.entries.forEach { s -> FilterChip(selected = section == s, onClick = { section = s }, label = { Text(s.label) }) }
            }
        }
        when (section) {
            Section.Unis -> items(t.unis.sortedBy { nextDate(t, it, today) }, key = { it.id }) { u -> UniCard(t, u, today) { openUni = u.id } }
            Section.Docs -> {
                val warnings = t.expiryWarnings()
                if (warnings.isNotEmpty()) item {
                    Tile(Modifier.fillMaxWidth(), accent = Crimson, radius = Radius.Medium) {
                        Text("Expires too early", style = MaterialTheme.typography.titleSmall, color = Crimson)
                        warnings.forEach { w -> Text("${w.doc.name}: ${w.doc.expiry?.let(::day)}; needs to last until ${day(w.needed)}.", style = MaterialTheme.typography.bodySmall) }
                    }
                }
                t.docs.groupBy { it.category.ifBlank { "Other" } }.forEach { (cat, docs) ->
                    item { Text(cat, style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 6.dp)) }
                    items(docs, key = { "doc-" + it.id }) { d ->
                        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(d.name, style = MaterialTheme.typography.titleSmall)
                                    val used = t.usedBy(d.id)
                                    Text(listOfNotNull(d.requiredFor.ifBlank { null }, if (used > 0) "used by $used ${if (used == 1) "university" else "universities"}" else null,
                                        d.expiry?.let { "expires ${day(it)}" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                                StatusPicker(d.status, Codes.DOC) { s -> TrackerStore.update { it.withDocStatus(d.id, s) } }
                            }
                            if (d.notes.isNotBlank()) Text(d.notes, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            Section.Calendar -> {
                val todays = t.remindersOn(today)
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { Env.platform.share(todays.joinToString("\n") { "• ${it.text}" }.ifEmpty { "No application reminders today." }) }) { Text("Share today") }
                        OutlinedButton(onClick = { icsSaver.launch("application-deadlines", "ics") }) { Text("Add to calendar") }
                    }
                }
                val events = t.events(today).filter { it.state != EventState.DONE }
                events.groupBy { "${it.date.month.name.lowercase().replaceFirstChar { c -> c.uppercase() }} ${it.date.year}" }.forEach { (month, list) ->
                    item { Text(month, style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 6.dp)) }
                    items(list, key = { "evt-" + it.uni.id + it.type.name }) { e -> EventRow(e, today) { openUni = e.uni.id } }
                }
                if (events.isEmpty()) item { Text("Nothing left on the calendar.", color = Muted) }
            }
        }
        item {
            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { importer.launch() }) { Text("Update from Excel") }
                OutlinedButton(onClick = { xlsxSaver.launch("Germany_App_Tracker", "xlsx") }) { Text("Export Excel") }
            }
        }
    }
}

@Composable
private fun Header(title: String, onClose: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    TextButton(onClick = onClose) { Text("Done") }
}

@Composable
private fun Summary(t: Tracker, today: LocalDate) {
    val next = t.events(today).firstOrNull { it.state != EventState.DONE && it.date >= today }
    val submitted = t.unis.count { it.status in Codes.APPLIED && it.status != "SKIPPED" }
    val docsReady = t.docs.count { it.status in Codes.COMPLETE }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(Modifier.weight(1.4f), glow = true, radius = Radius.Medium) {
            Text("Next up", style = MaterialTheme.typography.labelMedium, color = Muted)
            if (next == null) Text("All clear", style = MaterialTheme.typography.titleMedium)
            else {
                val d = daysBetween(today, next.date)
                Text(if (d == 0) "Today" else "in $d ${if (d == 1) "day" else "days"}", style = MaterialTheme.typography.headlineSmall, color = if (d <= 7) Crimson else Gold)
                Text("${next.type.label}: ${next.uni.university}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) { Text("$submitted / ${t.unis.size}", style = MaterialTheme.typography.titleMedium); Text("submitted", style = MaterialTheme.typography.bodySmall, color = Muted) }
            Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) { Text("$docsReady / ${t.docs.size}", style = MaterialTheme.typography.titleMedium); Text("documents ready", style = MaterialTheme.typography.bodySmall, color = Muted) }
        }
    }
}

private fun nextDate(t: Tracker, u: Uni, today: LocalDate): LocalDate =
    t.events(today).filter { it.uni.id == u.id && it.state != EventState.DONE }.minOfOrNull { it.date } ?: LocalDate(9999, 12, 31)

@Composable
private fun UniCard(t: Tracker, u: Uni, today: LocalDate, onOpen: () -> Unit) {
    val (ready, total) = t.readiness(u.id)
    val next = t.events(today).firstOrNull { it.uni.id == u.id && it.state != EventState.DONE }
    Tile(Modifier.fillMaxWidth(), radius = Radius.Medium, accent = if (u.status == "ACTION_NEEDED" || next?.state == EventState.OVERDUE_MISSED) Crimson else null, onClick = onOpen) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(u.university, style = MaterialTheme.typography.titleSmall)
                Text(listOf(u.program, u.tier, u.channel).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Chip(label(u.status), appColor(u.status))
        }
        if (total > 0) {
            LinearProgressIndicator(progress = { ready / total.toFloat() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = if (ready == total) Emerald else Gold, trackColor = Border)
            Text("$ready of $total documents ready", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 2.dp))
        }
        next?.let { e -> Text(eventLine(e, today), style = MaterialTheme.typography.bodySmall, color = stateColor(e.state), modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
private fun UniDetail(t: Tracker, u: Uni, today: LocalDate, modifier: Modifier, onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    var confirmRemove by remember { mutableStateOf(false) }
    if (confirmRemove) AlertDialog(onDismissRequest = { confirmRemove = false },
        title = { Text("Remove ${u.university}?") }, text = { Text("Its checklist and reminders go too. A later import from Excel brings it back if it's still in the file.") },
        confirmButton = { TextButton(onClick = { TrackerStore.update { it.withoutUni(u.id) }; onBack() }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } })
    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(u.university, style = MaterialTheme.typography.headlineSmall)
                    Text(u.program, color = Muted)
                }
                TextButton(onClick = onBack) { Text("Back") }
            }
        }
        item {
            Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
                Text("Status", style = MaterialTheme.typography.labelMedium, color = Muted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPicker(u.status, Codes.APP, ::appColor) { s -> TrackerStore.update { it.withUniStatus(u.id, s, today) } }
                    u.submitted?.let { Text("  submitted ${day(it)}", style = MaterialTheme.typography.bodySmall, color = Muted) }
                }
                Spacer(Modifier.height(8.dp))
                listOfNotNull(
                    u.vpdOrderBy?.takeIf { u.vpdRequired }?.let { "Order VPD by" to (day(it) + if (u.vpdOrderByEstimated) " (estimated)" else "") },
                    u.portalOpen?.let { "Portal opens" to day(it) }, u.targetApply?.let { "Target submit" to day(it) },
                    "Hard deadline" to day(u.hardDeadline), u.actionDue?.let { "Fix due" to day(it) },
                    u.expectedDecision?.let { "Decision expected" to day(it) },
                    u.feeEur?.let { "Fee" to "€" + (if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()) },
                    u.minIelts?.let { "IELTS minimum" to "$it" + if (u.moiAccepted) " · MOI accepted" else "" },
                ).forEach { (k, v) -> Row { Text(k, Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall); Text(v, style = MaterialTheme.typography.bodySmall) } }
                if (u.notes.isNotBlank()) Text(u.notes, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                if (u.portalUrl.startsWith("https://") || u.portalUrl.startsWith("http://"))
                    TextButton(onClick = { runCatching { uri.openUri(u.portalUrl) } }) { Text("Open the application portal") }
            }
        }
        item { Text("Documents for this university", style = MaterialTheme.typography.titleSmall, color = Gold) }
        items(t.itemsFor(u.id), key = { it.id }) { c ->
            val status = t.status(c)
            Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.requirement, style = MaterialTheme.typography.titleSmall)
                        Text(listOfNotNull(if (c.mandatory == "YES") null else c.mandatory.lowercase(),
                            if (c.source == "GLOBAL_REUSE") "shared: changes every university using it" else "only for this university",
                            c.notes.ifBlank { null }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    if (c.source == "GLOBAL_REUSE" && t.doc(c.docId) != null) StatusPicker(status, Codes.DOC) { s -> TrackerStore.update { it.withDocStatus(c.docId, s) } }
                    else StatusPicker(status, Codes.CUSTOM) { s -> TrackerStore.update { it.withCheckStatus(c.id, s) } }
                }
            }
        }
        item { OutlinedButton(onClick = { confirmRemove = true }, Modifier.padding(vertical = 12.dp)) { Text("Remove this university") } }
    }
}

@Composable
private fun EventRow(e: Event, today: LocalDate, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(4.dp).height(36.dp).background(stateColor(e.state), RoundedCornerShape(2.dp)))
    Column(Modifier.weight(1f).padding(start = 10.dp)) {
        Text("${e.type.label}: ${e.uni.university}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(eventLine(e, today), style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

private fun eventLine(e: Event, today: LocalDate): String {
    val d = daysBetween(today, e.date)
    val whenText = when { d == 0 -> "today"; d > 0 -> "in $d ${if (d == 1) "day" else "days"}"; else -> "${-d} days ago" }
    return "${e.type.label} ${day(e.date)}, $whenText" + if (e.state == EventState.OVERDUE_MISSED) " · update the status" else ""
}

/** A status chip that opens a menu of the allowed values. */
@Composable
private fun StatusPicker(current: String, options: List<String>, color: (String) -> Color = ::statusColor, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.clickable { open = true }) { Chip(label(current) + " ▾", color(current)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(label(o)) }, onClick = { open = false; if (o != current) onPick(o) }) }
        }
    }
}

@Composable
private fun Chip(text: String, color: Color) = Text(text, style = MaterialTheme.typography.labelMedium, color = color,
    modifier = Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(Radius.Small)).padding(horizontal = 10.dp, vertical = 6.dp))

/** "NOT_STARTED" -> "Not started", "VPD_RECEIVED" -> "VPD received". */
internal fun label(code: String) = if (code == "NA" || code == "NOT_APPLICABLE") "Not needed"
    else code.split('_').mapIndexed { i, w -> if (w in ACRONYMS) w else if (i == 0) w.lowercase().replaceFirstChar { it.uppercase() } else w.lowercase() }.joinToString(" ")
private val ACRONYMS = setOf("VPD", "APS", "MOI", "CV", "LOR", "OD", "IELTS")

/** Dates in the tracker span years: show the year unless it's this one. */
private fun day(d: LocalDate): String = if (d.year == today().year) friendlyDate(d) else "${friendlyDate(d)}, ${d.year}"

private fun statusColor(s: String) = when (s) {
    in Codes.COMPLETE -> Emerald; "IN_PROGRESS", "DRAFTING" -> Amber; "MISSING" -> Crimson; else -> Muted
}
private fun appColor(s: String) = when (s) {
    "ADMITTED" -> Emerald; "REJECTED", "ACTION_NEEDED" -> Crimson; "SUBMITTED", "INTERVIEW_TEST" -> Gold; "SKIPPED" -> Muted; else -> Amber
}
private fun stateColor(s: EventState) = when (s) { EventState.OVERDUE_MISSED -> Crimson; EventState.ACTIVE_NAG -> Amber; EventState.UPCOMING -> Muted; EventState.DONE -> Emerald }

/** The Quests tile: what's next in the applications, one tap from the Apply screen. */
@Composable
fun NextApplicationTile(modifier: Modifier, onOpen: () -> Unit) {
    val t = TrackerStore.tracker.collectAsState().value ?: return
    val today = today()
    val next = t.events(today).firstOrNull { it.state != EventState.DONE && it.state != EventState.UPCOMING }
        ?: t.events(today).firstOrNull { it.state != EventState.DONE } ?: return
    val d = daysBetween(today, next.date)
    val (ready, total) = t.readiness(next.uni.id)
    Tile(modifier.fillMaxWidth(), radius = Radius.Medium, accent = if (d <= 3) Crimson else if (next.type == EventType.HARD_DEADLINE && d <= 14) Amber else null, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SwigoPortrait(Res.drawable.swigo_curious, 44.dp, float = false)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text("${next.type.label}: ${next.uni.university}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text((if (d < 0) "${-d} days ago, update it" else if (d == 0) "today" else "in $d ${if (d == 1) "day" else "days"}") +
                    if (total > 0) " · $ready of $total documents ready" else "", style = MaterialTheme.typography.bodySmall, color = if (d <= 3) Crimson else Muted)
            }
        }
    }
}

/** One notification's worth: the title and lines for [day], or null when there's nothing to say. */
fun applyDigest(day: LocalDate): Pair<String, String>? {
    val r = TrackerStore.load()?.remindersOn(day).orEmpty()
    if (r.isEmpty()) return null
    val title = if (r.size == 1) r.first().text.substringBefore(":") + ": application reminder" else "${r.size} application reminders"
    return title to r.sortedByDescending { it.urgent }.joinToString("\n") { "• " + it.text }
}

