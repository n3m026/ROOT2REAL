@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.Close
import io.github.luffy016.roottoreal.ui.ContinuousShape
import io.github.luffy016.roottoreal.ui.fadeEdges
import io.github.luffy016.roottoreal.ui.shake
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.Check
import io.github.luffy016.apply.Codes
import io.github.luffy016.apply.EventState
import io.github.luffy016.apply.EventType
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.Uni
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.apply.events
import io.github.luffy016.apply.timeline
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.Card
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Ink
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.Tile
import kotlinx.datetime.LocalDate

/** The list's filters, by where an application stands. */
private enum class Stage(val label: String, val statuses: Set<String>?) {
    All("All", null), Applied("Applied", setOf("SUBMITTED", "INTERVIEW_TEST", "ACTION_NEEDED")),
    Progress("In progress", setOf("DOCS_PENDING", "VPD_ORDERED", "VPD_RECEIVED", "READY_TO_SUBMIT")),
    Offer("Offer", setOf("ADMITTED")), NotApplied("Not applied", setOf("SHORTLISTED")), Closed("Closed", setOf("REJECTED", "SKIPPED")),
}

/** Universities: search, filter by stage, sorted by the next date that matters. */
internal fun LazyListScope.uniList(t: Tracker, today: LocalDate, query: String, onQuery: (String) -> Unit, stage: Int, onStage: (Int) -> Unit, onOpen: (String) -> Unit) {
    item {
        // Clear dissolves the text first, then empties the field.
        var clearing by remember { mutableStateOf(false) }
        val ink by animateFloatAsState(if (clearing) 0f else 1f, tween(180), label = "clear") { if (clearing) { onQuery(""); clearing = false } }
        OutlinedTextField(query, onQuery, Modifier.fillMaxWidth(), placeholder = { Text("Search universities or programs") },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink.copy(alpha = ink)),
            leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = ContinuousShape(Radius.Medium),
            trailingIcon = if (query.isEmpty()) null else { { IconButton(onClick = { clearing = true }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") } } })
    }
    item {
        Row(Modifier.fadeEdges(16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stage.entries.forEachIndexed { i, s ->
                val n = if (s.statuses == null) t.unis.size else t.unis.count { it.status in s.statuses }
                FilterChip(selected = stage == i, onClick = { onStage(i) }, label = { Text("${s.label} $n") },
                    leadingIcon = if (stage == i) { { Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) } } else null)
            }
        }
    }
    val filter = Stage.entries[stage].statuses
    val q = query.trim()
    val shown = t.unis.filter { (filter == null || it.status in filter) && (q.isEmpty() || it.university.contains(q, true) || it.program.contains(q, true)) }
        .sortedBy { u -> t.events(today).filter { it.uni?.id == u.id && it.state != EventState.DONE }.minOfOrNull { it.date } ?: LocalDate(9999, 12, 31) }
    if (shown.isEmpty()) item {
        Text(if (t.unis.isEmpty()) "No universities yet. Tap + to add one, or import your workbook in Settings." else "No university matches.", color = Muted,
            modifier = Modifier.padding(top = 16.dp))
    }
    items(shown, key = { it.id }) { u ->
        val (ready, total) = t.readiness(u.id)
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium, accent = if (u.status == "ACTION_NEEDED") Crimson else null, onClick = { onOpen(u.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UniBadge(u.university, u.id)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(u.university, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (u.program.isNotBlank()) Text(u.program, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Due ${io.github.luffy016.roottoreal.ui.shortDate(u.hardDeadline)}", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
                Chip(label(u.status), appColor(u.status))
            }
            if (total > 0) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Bar(ready, total, modifier = Modifier.weight(1f))
                Text("  $ready/$total docs", style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
    }
}

/** One university: a banner, then Overview, Requirements, Checklist and Timeline. */
@Composable
internal fun UniPage(t: Tracker, u: Uni, today: LocalDate, startTab: Int, modifier: Modifier, edge: PaddingValues) {
    var tab by rememberSaveable(u.id) { mutableStateOf(startTab) }
    val tabs = listOf("Overview", "Requirements", "Checklist", "Timeline")
    LazyColumn(modifier, contentPadding = edge, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            val c = uniColor(u.id)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Large)).background(Brush.verticalGradient(listOf(c.copy(alpha = 0.28f), Card)))
                .border(1.dp, Border, RoundedCornerShape(Radius.Large)).padding(24.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    UniBadge(u.university, u.id, 64.dp)
                    Spacer(Modifier.weight(1f))
                    Chip(u.tier, Gold)
                }
                Text(u.university, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp))
                if (u.program.isNotBlank()) Text(u.program, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
        item {
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                tabs.forEachIndexed { i, name -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(name) }) }
            }
        }
        when (tab) {
            0 -> overview(t, u, today, onChecklist = { tab = 2 })
            1 -> requirements(t, u)
            2 -> checklist(t, u)
            else -> timelineTab(t, u, today)
        }
    }
}

private fun LazyListScope.overview(t: Tracker, u: Uni, today: LocalDate, onChecklist: () -> Unit) {
    item {
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            Text("Status", style = MaterialTheme.typography.labelMedium, color = Muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPicker(u.status, Codes.APP, ::appColor) { s -> edit { it.withUniStatus(u.id, s, today) } }
                u.submitted?.let { Text("  submitted ${day(it)}", style = MaterialTheme.typography.bodySmall, color = Muted) }
            }
            val next = t.events(today).firstOrNull { it.uni?.id == u.id && it.type != EventType.CUSTOM && it.state != EventState.DONE }
            next?.let { Text("Next: ${eventLine(it, today)}", style = MaterialTheme.typography.bodySmall, color = stateColor(it.state), modifier = Modifier.padding(top = 8.dp)) }
        }
    }
    item {
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            Text("Key info", style = MaterialTheme.typography.titleSmall)
            listOfNotNull(
                "Application deadline" to day(u.hardDeadline),
                t.profile.semesterStart?.let { "Semester starts" to day(it) },
                u.feeEur?.let { "Application fee" to if (it == 0.0) "None" else "€" + (if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()) },
                u.channel.takeIf { it.isNotBlank() }?.let { "Apply through" to it.replace('_', ' ') },
                u.admissionMode.takeIf { it.isNotBlank() }?.let { "Admission" to it.replace('_', ' ') },
                u.expectedDecision?.let { "Decision expected" to day(it) },
            ).forEach { (k, v) -> InfoRow(k, v) }
        }
    }
    item {
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            Text("Dates · tap one to change it", style = MaterialTheme.typography.titleSmall)
            if (u.vpdRequired) EditableDate("Order VPD by", u, EventType.VPD_ORDER, if (u.vpdOrderByEstimated) " (estimated)" else "")
            EditableDate("Portal opens", u, EventType.PORTAL_OPEN)
            EditableDate("Target submit", u, EventType.TARGET_APPLY)
            EditableDate("Hard deadline", u, EventType.HARD_DEADLINE)
            if (u.status == "ACTION_NEEDED" || u.actionDue != null) EditableDate("Fix due", u, EventType.ACTION_DUE)
            if ("dates:${u.id}" in t.edited) Text("Changed here: an Excel update won't overwrite these dates.", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
        }
    }
    item { Button(onClick = onChecklist, Modifier.fillMaxWidth()) { Label("Open the checklist") } }
    item { PortalAndRemove(u) }
}

@Composable
private fun PortalAndRemove(u: Uni) {
    val uri = LocalUriHandler.current
    val undo = LocalUndo.current
    Column {
        if (u.portalUrl.startsWith("https://") || u.portalUrl.startsWith("http://"))
            OutlinedButton(onClick = { runCatching { uri.openUri(u.portalUrl) } }, Modifier.fillMaxWidth()) { Label("Open the application portal") }
        TextButton(onClick = { undo("Removed ${u.university}") { it.withoutUni(u.id) } }) { Label("Remove this university", color = Crimson) }
    }
}

@Composable
private fun InfoRow(k: String, v: String) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(k, Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
    Text(v, style = MaterialTheme.typography.bodySmall)
}

private fun LazyListScope.requirements(t: Tracker, u: Uni) {
    val p = t.profile
    item {
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            Text("Admission requirements", style = MaterialTheme.typography.titleSmall)
            listOfNotNull(
                u.minIelts?.let { "IELTS ${fmt(it)} or higher" to (p.ieltsExamOrScore.ifBlank { label(p.ieltsStatus) }) },
                ("English proof by MOI" to if (u.moiAccepted) "Accepted" else "Not accepted"),
                ("APS certificate" to label(p.apsStatus)),
                ("VPD from uni-assist" to if (u.vpdRequired) "Needed" else "Not needed").takeIf { u.channel.isNotBlank() || u.vpdRequired },
                p.bachelorsCgpa?.let { "Your bachelor's CGPA" to fmt(it) + (p.germanGrade?.let { g -> " (German ${fmt(g)})" } ?: "") },
            ).forEach { (k, v) -> InfoRow(k, v) }
        }
    }
    if (u.notes.isNotBlank()) item {
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            Text("Notes and key gates", style = MaterialTheme.typography.titleSmall)
            Text(u.notes, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
    }
    item { Text("Your grades and English results come from Settings, Academic profile.", style = MaterialTheme.typography.bodySmall, color = Muted) }
}

private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

/** Completed and pending items with round ticks; the status menu stays for in-between states. */
private fun LazyListScope.checklist(t: Tracker, u: Uni) {
    val items = t.itemsFor(u.id)
    val (ready, total) = t.readiness(u.id)
    item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bar(ready, total, modifier = Modifier.weight(1f))
            Text("  $ready / $total", style = MaterialTheme.typography.titleSmall)
        }
    }
    val groups = items.groupBy { s -> t.status(s).let { when (it) { in Codes.COMPLETE -> 0; in Codes.NOT_NEEDED -> 2; else -> 1 } } }
    listOf(0 to "Completed", 1 to "Pending", 2 to "Not needed").forEach { (g, name) ->
        val list = groups[g].orEmpty()
        if (list.isNotEmpty()) {
            item { Heading(name) }
            items(list, key = { "chk-" + it.id }) { c -> CheckRow(t, c) }
        }
    }
    if (items.isEmpty()) item { Text("No documents listed for this university.", color = Muted) }
    if (groups[1].orEmpty().isNotEmpty()) item { MarkAll(t, u, groups[1].orEmpty()) }
    if (items.isNotEmpty()) item { Text("Files you attach stay only in this app. Export them all from Shared documents.", style = MaterialTheme.typography.bodySmall, color = Muted) }
}

@Composable
private fun CheckRow(t: Tracker, c: Check) {
    val status = t.status(c)
    val shared = c.source == "GLOBAL_REUSE" && t.doc(c.docId) != null
    fun set(s: String) = edit { if (shared) it.withDocStatus(c.docId, s) else it.withCheckStatus(c.id, s) }
    val owner = if (shared) "doc:${c.docId}" else "chk:${c.id}"
    Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TickCircle(status in Codes.COMPLETE, c.requirement) { set(if (status in Codes.COMPLETE) "IN_PROGRESS" else "READY") }
        Column(Modifier.weight(1f)) {
            Text(c.requirement, style = MaterialTheme.typography.bodyMedium, color = if (status in Codes.NOT_NEEDED) Muted else Ink)
            Text(listOfNotNull(if (c.mandatory == "YES") null else c.mandatory.lowercase(), if (shared) "shared with ${t.usedBy(c.docId)} universities" else null,
                c.notes.ifBlank { null }).joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        AttachButton(owner, c.requirement)
        StatusPicker(status, if (shared) Codes.DOC else Codes.CUSTOM) { set(it) }
    }
    VaultFiles(owner)
    }
}

@Composable
private fun MarkAll(t: Tracker, u: Uni, pending: List<Check>) {
    val undo = LocalUndo.current
    val sharedCount = pending.count { it.source == "GLOBAL_REUSE" && t.doc(it.docId) != null }
    OutlinedButton(onClick = {
        undo(if (sharedCount > 0) "Marked ${pending.size} ready, $sharedCount shared with other universities" else "Marked ${pending.size} ready") { tr ->
            pending.fold(tr) { acc, c -> if (c.source == "GLOBAL_REUSE" && acc.doc(c.docId) != null) acc.withDocStatus(c.docId, "READY") else acc.withCheckStatus(c.id, "READY") }
        }
    }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Label("Mark all ready") }
}

/** Shortlist to result as a vertical line of steps. */
private fun LazyListScope.timelineTab(t: Tracker, u: Uni, today: LocalDate) {
    val steps = t.timeline(u, today)
    val current = steps.indexOfFirst { !it.done }
    item {
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            steps.forEachIndexed { i, s ->
                Row {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(32.dp)) {
                        val c = when { s.done -> Emerald; i == current -> Gold; else -> Border }
                        Box(Modifier.size(24.dp).clip(CircleShape).background(if (s.done) c else androidx.compose.ui.graphics.Color.Transparent).border(2.dp, c, CircleShape),
                            contentAlignment = Alignment.Center) {
                            if (s.done) Icon(Icons.Filled.Check, null, tint = io.github.luffy016.roottoreal.ui.Looks.look.onHighlight, modifier = Modifier.size(16.dp))
                        }
                        if (i < steps.lastIndex) Box(Modifier.width(2.dp).height(32.dp).background(if (s.done) Emerald else Border))
                    }
                    Column(Modifier.padding(start = 16.dp, bottom = 16.dp)) {
                        Text(s.title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (i == current) FontWeight.Bold else FontWeight.Normal, color = if (s.done || i == current) Ink else Muted)
                        val sub = listOfNotNull(s.date?.let { (if (s.done) "" else "~ ") + day(it) }, s.note.ifBlank { null }).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
            }
        }
    }
    item {
        val late = u.status !in Codes.APPLIED && today > u.hardDeadline
        val (ready, total) = t.readiness(u.id)
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium, accent = if (late) Crimson else Gold) {
            Text(when {
                late -> "The deadline has passed. Submitted? Update the status."
                u.status == "ADMITTED" -> "Admitted. Next: the visa and the enrolment."
                u.status in Codes.APPLIED -> "Submitted. Keep an eye on your email and the portal."
                total > 0 && ready < total -> "${total - ready} documents to go, ${daysBetween(today, u.hardDeadline)} days to the deadline."
                else -> "Documents ready. Submit before ${day(u.hardDeadline)}."
            }, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Add a university that isn't in the workbook (or when there's no workbook at all). */
@Composable
internal fun AddUniDialog(t: Tracker, onDone: (String?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var program by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf<LocalDate?>(null) }
    var portal by remember { mutableStateOf<LocalDate?>(null) }
    var picking by remember { mutableStateOf(0) }
    var tier by remember { mutableStateOf("Core") }
    var channel by remember { mutableStateOf("uni-assist") }
    var fee by remember { mutableStateOf("") }
    var ielts by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var nameMiss by remember { mutableStateOf(0) }
    var dateMiss by remember { mutableStateOf(0) }
    val today = io.github.luffy016.rtr.today()
    if (picking == 1) PickDate(deadline ?: today, onDismiss = { picking = 0 }) { deadline = it }
    if (picking == 2) PickDate(portal ?: today, onDismiss = { picking = 0 }) { portal = it }
    AlertDialog(onDismissRequest = { onDone(null) }, title = { Text("Add a university") },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) nameMiss++
                if (deadline == null) dateMiss++
                if (name.isBlank() || deadline == null) return@TextButton
                val u = Uni(t.newUniId(), name.trim(), program.trim(), tier = tier, channel = channel, feeEur = fee.replace(',', '.').toDoubleOrNull(),
                    minIelts = ielts.replace(',', '.').toDoubleOrNull(), vpdRequired = channel == "VPD_then_Direct", portalOpen = portal,
                    hardDeadline = deadline!!, portalUrl = url.trim())
                edit { it.withNewUni(u) }
                onDone(u.id)
            }) { Label("Add") }
        },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Label("Cancel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("University") }, singleLine = true, isError = nameMiss > 0 && name.isBlank(),
                    modifier = Modifier.fillMaxWidth().shake(nameMiss))
                OutlinedTextField(program, { program = it }, label = { Text("Program") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = { picking = 1 }, Modifier.fillMaxWidth().shake(dateMiss)) {
                    Label(deadline?.let { "Deadline ${day(it)}" } ?: "Set the deadline", color = if (dateMiss > 0 && deadline == null) Crimson else androidx.compose.ui.graphics.Color.Unspecified)
                }
                OutlinedButton(onClick = { picking = 2 }, Modifier.fillMaxWidth()) { Label(portal?.let { "Portal opens ${day(it)}" } ?: "Portal opening date (optional)") }
                Text("Priority", style = MaterialTheme.typography.labelMedium, color = Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Codes.TIERS.forEach { FilterChip(selected = tier == it, onClick = { tier = it }, label = { Text(it) }) } }
                Text("Apply through", style = MaterialTheme.typography.labelMedium, color = Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("uni-assist" to "uni-assist", "VPD_then_Direct" to "VPD, then the university", "Direct_Portal" to "University portal").forEach { (k, v) ->
                        FilterChip(selected = channel == k, onClick = { channel = k }, label = { Text(v) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(fee, { fee = it }, label = { Text("Fee €") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(ielts, { ielts = it }, label = { Text("Min IELTS") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                OutlinedTextField(url, { url = it }, label = { Text("Portal link (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Text("The 7 usual documents are added to its checklist; change them on its page.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        })
}
