@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.Codes
import io.github.luffy016.apply.CustomEvent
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
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_curious
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_proud
import io.github.luffy016.roottoreal.res.swigo_shocked
import io.github.luffy016.roottoreal.ui.Amber
import io.github.luffy016.roottoreal.ui.Background
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.Card
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.EmptyState
import io.github.luffy016.roottoreal.ui.Glow
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Ink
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

private enum class Section(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home), Unis("Universities", Icons.Filled.School), Docs("Documents", Icons.Filled.Description), Calendar("Calendar", Icons.Filled.CalendarMonth)
}

/**
 * The admissions tracker as its own space: the game's tabs step aside and it gets its own bar
 * (Home, Universities, Documents, Calendar). Everything stays on the device.
 */
@Composable
fun ApplyScreen(modifier: Modifier, onClose: () -> Unit) {
    val tracker by TrackerStore.tracker.collectAsState()
    var section by rememberSaveable { mutableStateOf(Section.Home) }
    var openUni by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<CustomEvent?>(null) }
    var report by remember { mutableStateOf<Pair<String, List<Issue>>?>(null) }
    var menu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = today()
    BackHandler { when { openUni != null -> openUni = null; section != Section.Home -> section = Section.Home; else -> onClose() } }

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
    if (t != null) editing?.let { EventEditor(t, it) { editing = null } }
    // A university removed here (or by an import) closes its page.
    LaunchedEffect(t, openUni) { openUni?.let { if (t?.uni(it) == null) openUni = null } }

    Scaffold(modifier, containerColor = Background, topBar = {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (openUni != null) openUni = null else onClose() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (openUni != null) "Back to the list" else "Back to the dungeon")
            }
            Column(Modifier.weight(1f)) {
                Text("Applications", style = MaterialTheme.typography.titleLarge, maxLines = 1)
                t?.profile?.let { p -> listOf(p.targetIntake, p.targetCountry).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotEmpty() } }
                    ?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Muted) }
            }
            if (t != null) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Update from Excel") }, onClick = { menu = false; importer.launch() })
                    DropdownMenuItem(text = { Text("Export Excel") }, onClick = { menu = false; xlsxSaver.launch("Germany_App_Tracker", "xlsx") })
                    DropdownMenuItem(text = { Text("Add to phone calendar (.ics)") }, onClick = { menu = false; icsSaver.launch("application-deadlines", "ics") })
                    DropdownMenuItem(text = { Text("Share today's reminders") }, onClick = {
                        menu = false
                        Env.platform.share(t.remindersOn(today).joinToString("\n") { "• ${it.text}" }.ifEmpty { "No application reminders today." })
                    })
                }
            }
        }
    }, bottomBar = {
        if (t != null) NavigationBar {
            Section.entries.forEach { s ->
                NavigationBarItem(selected = section == s && openUni == null, onClick = { section = s; openUni = null },
                    icon = { Icon(s.icon, contentDescription = null) }, label = { Text(s.label, maxLines = 1) })
            }
        }
    }) { pad ->
        if (t == null) {
            EmptyState(Modifier.padding(pad), "Track your university applications",
                "Import your shortlist workbook (.xlsx). Documents, readiness and deadline reminders are worked out on this device; nothing is uploaded anywhere.") {
                Button(onClick = { importer.launch() }, Modifier.padding(top = 16.dp)) { Text("Import workbook") }
                TextButton(onClick = { TrackerStore.save(Tracker(schemaVersion = "1.1")) }) { Text("Start with just the calendar") }
            }
            return@Scaffold
        }
        AnimatedContent(openUni ?: section.name, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "apply section") { key ->
            val list = Modifier.fillMaxSize().padding(pad)
            val gap = Arrangement.spacedBy(10.dp)
            val edge = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
            t.uni(key)?.let { return@AnimatedContent UniDetail(t, it, today, list, edge) }
            when (Section.entries.firstOrNull { it.name == key } ?: Section.Home) {
                Section.Home -> LazyColumn(list, contentPadding = edge, verticalArrangement = gap) {
                    item { Hero(t, today) }
                    item { Journey(t) }
                    homeItems(t, today, onOpenUni = { openUni = it }, onEdit = { editing = it }, onCalendar = { section = Section.Calendar })
                }
                Section.Unis -> LazyColumn(list, contentPadding = edge, verticalArrangement = gap) {
                    if (t.unis.isEmpty()) item { Text("No universities yet. Import your shortlist workbook from the menu (⋮).", color = Muted) }
                    items(t.unis.sortedBy { nextDate(t, it, today) }, key = { it.id }) { u -> UniCard(t, u, today) { openUni = u.id } }
                }
                Section.Docs -> LazyColumn(list, contentPadding = edge, verticalArrangement = gap) { docItems(t) }
                Section.Calendar -> LazyColumn(list, contentPadding = edge, verticalArrangement = gap) {
                    item { CalendarSection(t, today, onOpenUni = { openUni = it }, onEdit = { editing = it }) }
                }
            }
        }
    }
}

/** The one loud thing on Home: how long until the next date that matters, and SWIGO's face to match. */
@Composable
private fun Hero(t: Tracker, today: LocalDate) {
    val next = t.events(today).firstOrNull { it.state != EventState.DONE && it.date >= today }
    val d = next?.let { daysBetween(today, it.date) }
    val admitted = t.unis.any { it.status == "ADMITTED" }
    val tone = when { d == null -> Emerald; d <= 3 -> Crimson; d <= 14 -> Amber; else -> Gold }
    val pose = when { d == null -> if (admitted) Res.drawable.swigo_celebrating else Res.drawable.swigo_proud
        d <= 3 -> Res.drawable.swigo_shocked; d <= 14 -> Res.drawable.swigo_focused; else -> Res.drawable.swigo_curious }
    val shape = RoundedCornerShape(Radius.Large)
    Row(Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(Glow, Card))).border(1.dp, tone.copy(alpha = 0.6f), shape).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (next == null || d == null) {
                Text("All clear", style = MaterialTheme.typography.displaySmall, color = tone)
                Text("No dates left to chase. Add your own in the calendar.", style = MaterialTheme.typography.bodyMedium, color = Muted)
            } else {
                Text(if (d == 0) "Today" else "$d", style = MaterialTheme.typography.displayLarge, color = tone, fontWeight = FontWeight.Bold)
                if (d > 0) Text(if (d == 1) "day left" else "days left", style = MaterialTheme.typography.titleMedium, color = tone)
                Spacer(Modifier.height(6.dp))
                Text(next.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(day(next.date), style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        SwigoPortrait(pose, 96.dp, description = "SWIGO")
    }
}

/** Shortlisted, submitted, admitted: the road from here to Germany. */
@Composable
private fun Journey(t: Tracker) {
    val steps = listOf("Shortlisted" to t.unis.count { it.status != "SKIPPED" },
        "Submitted" to t.unis.count { it.status in setOf("SUBMITTED", "INTERVIEW_TEST", "ADMITTED") || it.submitted != null && it.status != "SKIPPED" && it.status != "REJECTED" },
        "Admitted" to t.unis.count { it.status == "ADMITTED" })
    val docsReady = t.docs.count { it.status in Codes.COMPLETE }
    Tile(Modifier.fillMaxWidth(), radius = Radius.Large) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            steps.forEachIndexed { i, (name, n) ->
                if (i > 0) Box(Modifier.weight(0.5f).height(2.dp).background(if (n > 0) Gold else Border))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(if (n > 0) Gold.copy(alpha = 0.18f) else Color.Transparent).border(2.dp, if (n > 0) Gold else Border, CircleShape),
                        contentAlignment = Alignment.Center) { Text("$n", style = MaterialTheme.typography.titleMedium, color = if (n > 0) Gold else Muted) }
                    Text(name, style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        if (t.docs.isNotEmpty()) {
            LinearProgressIndicator(progress = { docsReady / t.docs.size.toFloat() }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                color = if (docsReady == t.docs.size) Emerald else Gold, trackColor = Border)
            Text("$docsReady of ${t.docs.size} shared documents ready", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Home below the hero: what needs a hand now (overdue and the next two weeks) and documents that run out too early. */
private fun androidx.compose.foundation.lazy.LazyListScope.homeItems(t: Tracker, today: LocalDate, onOpenUni: (String) -> Unit, onEdit: (CustomEvent) -> Unit, onCalendar: () -> Unit) {
    val soon = t.events(today).filter { it.state == EventState.OVERDUE_MISSED || it.state != EventState.DONE && daysBetween(today, it.date) in 0..14 }
    item {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Text("Needs you now", style = MaterialTheme.typography.titleMedium, color = Gold, modifier = Modifier.weight(1f))
            TextButton(onClick = onCalendar) { Text("Open calendar") }
        }
    }
    if (soon.isEmpty()) item { Text("Nothing due in the next two weeks.", color = Muted, style = MaterialTheme.typography.bodyMedium) }
    items(soon, key = { "soon-" + it.key }) { e -> EventRow(e, today) { e.custom?.let(onEdit) ?: e.uni?.let { onOpenUni(it.id) } } }
    val warnings = t.expiryWarnings()
    if (warnings.isNotEmpty()) item { ExpiryTile(warnings) }
}

@Composable
private fun ExpiryTile(warnings: List<io.github.luffy016.apply.ExpiryWarning>) = Tile(Modifier.fillMaxWidth(), accent = Crimson, radius = Radius.Medium) {
    Text("Expires too early", style = MaterialTheme.typography.titleSmall, color = Crimson)
    warnings.forEach { w -> Text("${w.doc.name}: ${w.doc.expiry?.let(::day)}; needs to last until ${day(w.needed)}.", style = MaterialTheme.typography.bodySmall) }
}

private fun androidx.compose.foundation.lazy.LazyListScope.docItems(t: Tracker) {
    val warnings = t.expiryWarnings()
    if (warnings.isNotEmpty()) item { ExpiryTile(warnings) }
    if (t.docs.isEmpty()) item { Text("No documents yet. They come from the workbook's 2_Global_Docs_Bucket sheet.", color = Muted) }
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

private fun nextDate(t: Tracker, u: Uni, today: LocalDate): LocalDate =
    t.events(today).filter { it.uni?.id == u.id && it.state != EventState.DONE }.minOfOrNull { it.date } ?: LocalDate(9999, 12, 31)

@Composable
private fun UniCard(t: Tracker, u: Uni, today: LocalDate, onOpen: () -> Unit) {
    val (ready, total) = t.readiness(u.id)
    val next = t.events(today).firstOrNull { it.uni?.id == u.id && it.type != EventType.CUSTOM && it.state != EventState.DONE }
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
private fun UniDetail(t: Tracker, u: Uni, today: LocalDate, modifier: Modifier, edge: PaddingValues) {
    val uri = LocalUriHandler.current
    var confirmRemove by remember { mutableStateOf(false) }
    if (confirmRemove) AlertDialog(onDismissRequest = { confirmRemove = false },
        title = { Text("Remove ${u.university}?") }, text = { Text("Its checklist and reminders go too. A later import from Excel brings it back if it's still in the file.") },
        confirmButton = { TextButton(onClick = { confirmRemove = false; TrackerStore.update { it.withoutUni(u.id) } }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } })
    LazyColumn(modifier, contentPadding = edge, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column {
                Text(u.university, style = MaterialTheme.typography.headlineSmall)
                if (u.program.isNotBlank()) Text(u.program, color = Muted)
            }
        }
        item {
            Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
                Text("Status", style = MaterialTheme.typography.labelMedium, color = Muted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPicker(u.status, Codes.APP, ::appColor) { s -> TrackerStore.update { it.withUniStatus(u.id, s, today) } }
                    u.submitted?.let { Text("  submitted ${day(it)}", style = MaterialTheme.typography.bodySmall, color = Muted) }
                }
            }
        }
        item {
            Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
                Text("Dates · tap one to change it", style = MaterialTheme.typography.labelMedium, color = Muted)
                if (u.vpdRequired) EditableDate("Order VPD by", u, EventType.VPD_ORDER, if (u.vpdOrderByEstimated) " (estimated)" else "")
                EditableDate("Portal opens", u, EventType.PORTAL_OPEN)
                EditableDate("Target submit", u, EventType.TARGET_APPLY)
                EditableDate("Hard deadline", u, EventType.HARD_DEADLINE)
                if (u.status == "ACTION_NEEDED" || u.actionDue != null) EditableDate("Fix due", u, EventType.ACTION_DUE)
                if ("dates:${u.id}" in t.edited) Text("Changed here: an Excel update won't overwrite these dates.", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item {
            Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
                listOfNotNull(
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
    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Small)).clickable(onClick = onOpen).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(4.dp).height(36.dp).background(if (e.state == EventState.OVERDUE_MISSED) Crimson else eventColor(e), RoundedCornerShape(2.dp)))
    Column(Modifier.weight(1f).padding(start = 10.dp)) {
        Text(e.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(eventLine(e, today), style = MaterialTheme.typography.bodySmall, color = if (e.state == EventState.OVERDUE_MISSED) Crimson else Muted)
    }
}

internal fun eventLine(e: Event, today: LocalDate): String {
    val d = daysBetween(today, e.date)
    val whenText = when { d == 0 -> "today"; d > 0 -> "in $d ${if (d == 1) "day" else "days"}"; else -> "${-d} days ago" }
    val what = if (e.type == EventType.CUSTOM) day(e.date) else "${e.type.label} ${day(e.date)}"
    return "$what, $whenText" + when { e.state != EventState.OVERDUE_MISSED -> ""; e.type == EventType.CUSTOM -> " · tick it when done"; else -> " · update the status" }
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
internal fun day(d: LocalDate): String = if (d.year == today().year) friendlyDate(d) else "${friendlyDate(d)}, ${d.year}"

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
    val (ready, total) = next.uni?.let { t.readiness(it.id) } ?: (0 to 0)
    Tile(modifier.fillMaxWidth(), radius = Radius.Medium, accent = if (d <= 3) Crimson else if (next.type == EventType.HARD_DEADLINE && d <= 14) Amber else null, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SwigoPortrait(Res.drawable.swigo_curious, 44.dp, float = false)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(next.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val title = if (r.size == 1) r.first().text.substringBefore(":") + ": reminder" else "${r.size} application reminders"
    return title to r.sortedByDescending { it.urgent }.joinToString("\n") { "• " + it.text }
}
