@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.CustomEvent
import io.github.luffy016.apply.EventState
import io.github.luffy016.apply.Issue
import io.github.luffy016.apply.MyList
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.TrackerExport
import io.github.luffy016.apply.TrackerImport
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.apply.events
import io.github.luffy016.apply.expiryWarnings
import io.github.luffy016.apply.merge
import io.github.luffy016.apply.overall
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
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.EmptyState
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Looks
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.SwigoPortrait
import io.github.luffy016.roottoreal.ui.Tile
import io.github.luffy016.rtr.today
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The four places on the tracker's own bar; the + in the middle adds things. */
private enum class Place(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home), Unis("Universities", Icons.Filled.AccountBalance), Lists("Checklists", Icons.Filled.Checklist), Progress("Progress", Icons.Filled.BarChart)
}

/**
 * The admissions tracker as its own space, with its own bar (Home, Universities, +, Checklists, Progress).
 * Pages (a university, the calendar, the shared documents, a checklist, settings) open on top and Back closes them.
 * [onClose] is null when the tracker is the whole app.
 */
@Composable
fun ApplyScreen(modifier: Modifier, onClose: (() -> Unit)?) {
    val tracker by TrackerStore.tracker.collectAsState()
    var place by rememberSaveable { mutableStateOf(Place.Home) }
    // Open pages, newest last, '|' separated: "uni:UNI_01:2", "cal", "docs", "list:LIST_001", "settings".
    var stack by rememberSaveable { mutableStateOf("") }
    val pages = stack.split('|').filter { it.isNotEmpty() }
    fun push(p: String) { stack = (pages + p).joinToString("|") }
    fun pop() { stack = pages.dropLast(1).joinToString("|") }
    var editing by remember { mutableStateOf<CustomEvent?>(null) }
    var newList by remember { mutableStateOf<MyList?>(null) }
    var addUni by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<Pair<String, List<Issue>>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var stage by rememberSaveable { mutableStateOf(0) }
    var listView by rememberSaveable { mutableStateOf(0) }
    var progressView by rememberSaveable { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val today = today()
    BackHandler(enabled = pages.isNotEmpty() || place != Place.Home || onClose != null) {
        when { pages.isNotEmpty() -> pop(); place != Place.Home -> place = Place.Home; else -> onClose?.invoke() }
    }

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
    if (t != null) {
        editing?.let { EventEditor(t, it) { editing = null } }
        newList?.let { start -> ListDialog(start) { made -> newList = null; made?.let { push("list:${it.id}") } } }
        if (addUni) AddUniDialog(t) { id -> addUni = false; id?.let { push("uni:$it:0") } }
    }
    // A page whose university or checklist is gone (removed here, or by an import) closes.
    LaunchedEffect(t, stack) {
        val top = pages.lastOrNull() ?: return@LaunchedEffect
        val gone = top.startsWith("uni:") && t?.uni(top.split(':')[1]) == null || top.startsWith("list:") && t?.lists?.none { it.id == top.removePrefix("list:") } != false
        if (gone) pop()
    }
    val top = pages.lastOrNull()

    Scaffold(modifier, containerColor = Background, topBar = {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 4.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            if (top != null) IconButton(onClick = ::pop) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            else if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to the dungeon") }
            else Box(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                val title = when {
                    top == null -> if (place == Place.Home) "Applications" else place.label
                    top.startsWith("uni:") -> t?.uni(top.split(':')[1])?.university.orEmpty()
                    top.startsWith("list:") -> t?.lists?.firstOrNull { it.id == top.removePrefix("list:") }?.title.orEmpty()
                    top == "cal" -> "Calendar"; top == "docs" -> "Shared documents"; else -> "Settings"
                }
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (top == null && place == Place.Home) t?.profile?.let { p -> listOf(p.targetIntake, p.targetCountry).filter { it.isNotBlank() }.joinToString(" · ") }
                    ?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Muted) }
            }
            if (top == null && t != null) {
                IconButton(onClick = { push("cal") }) { Icon(Icons.Filled.CalendarMonth, contentDescription = "Calendar") }
                IconButton(onClick = { push("settings") }) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
            }
        }
    }, bottomBar = {
        if (t != null && top == null) NavigationBar {
            Place.entries.forEachIndexed { i, p ->
                if (i == 2) AddButton(onEvent = { editing = CustomEvent(t.newCustomId(), "", today) }, onList = { newList = MyList(t.newListId(), "") }, onUni = { addUni = true })
                NavigationBarItem(selected = place == p, onClick = { place = p }, icon = { Icon(p.icon, contentDescription = null) },
                    label = { Text(p.label, maxLines = 1, overflow = TextOverflow.Clip) })
            }
        }
    }) { pad ->
        if (t == null) {
            EmptyState(Modifier.padding(pad), "Track your university applications",
                "Import your shortlist workbook (.xlsx), or start from scratch and add universities by hand. Everything is worked out on this device; nothing is uploaded.") {
                Button(onClick = { importer.launch() }, Modifier.padding(top = 16.dp)) { Text("Import workbook") }
                TextButton(onClick = { TrackerStore.save(Tracker(schemaVersion = "1.1")) }) { Text("Start from scratch") }
            }
            return@Scaffold
        }
        AnimatedContent(top ?: place.name, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "apply page") { key ->
            val list = Modifier.fillMaxSize().padding(pad)
            val edge = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)
            val gap = Arrangement.spacedBy(10.dp)
            if (key.startsWith("uni:")) {
                val parts = key.split(':')
                t.uni(parts[1])?.let { UniPage(t, it, today, parts.getOrNull(2)?.toIntOrNull() ?: 0, list, edge) }
                return@AnimatedContent
            }
            LazyColumn(list, contentPadding = edge, verticalArrangement = gap) {
                when {
                    key == "cal" -> item { CalendarSection(t, today, onOpenUni = { push("uni:$it:0") }, onEdit = { editing = it }) }
                    key == "docs" -> docsPage(t)
                    key == "settings" -> settingsPage(t, onImport = { importer.launch() }, onExport = { xlsxSaver.launch("Germany_App_Tracker", "xlsx") },
                        onIcs = { icsSaver.launch("application-deadlines", "ics") },
                        onShare = { Env.platform.share(t.remindersOn(today).joinToString("\n") { "• ${it.text}" }.ifEmpty { "No application reminders today." }) })
                    key.startsWith("list:") -> t.lists.firstOrNull { it.id == key.removePrefix("list:") }?.let { l -> listPage(l, onDeleted = ::pop) }
                    key == Place.Unis.name -> uniList(t, today, query, { query = it }, stage, { stage = it }) { push("uni:$it:0") }
                    key == Place.Lists.name -> checklists(t, listView, { listView = it }, onDocs = { push("docs") }, onUni = { push("uni:$it:2") },
                        onList = { push("list:$it") }, onNew = { newList = MyList(t.newListId(), "") })
                    key == Place.Progress.name -> progressPage(t, progressView, { progressView = it }) { push("uni:$it:2") }
                    else -> home(t, today, onCalendar = { push("cal") }, onOpen = { e -> e.custom?.let { editing = it } ?: e.uni?.let { push("uni:${it.id}:0") } },
                        onPlace = { place = it }, onDocs = { push("docs") })
                }
            }
        }
    }
}

/** The + in the middle of the bar: add an event, a checklist or a university. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.AddButton(onEvent: () -> Unit, onList: () -> Unit, onUni: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Gold).clickable { open = true }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, contentDescription = "Add", tint = Looks.look.onHighlight)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Calendar event") }, leadingIcon = { Icon(Icons.Filled.Event, null) }, onClick = { open = false; onEvent() })
            DropdownMenuItem(text = { Text("Checklist") }, leadingIcon = { Icon(Icons.Filled.Checklist, null) }, onClick = { open = false; onList() })
            DropdownMenuItem(text = { Text("University") }, leadingIcon = { Icon(Icons.Filled.AccountBalance, null) }, onClick = { open = false; onUni() })
        }
    }
}

/** Home: overall progress with SWIGO, the next dates with how far away they are, and shortcuts. */
private fun LazyListScope.home(t: Tracker, today: LocalDate, onCalendar: () -> Unit, onOpen: (io.github.luffy016.apply.Event) -> Unit,
                               onPlace: (Place) -> Unit, onDocs: () -> Unit) {
    val events = t.events(today)
    val next = events.firstOrNull { it.state != EventState.DONE && it.date >= today }
    item {
        val (done, started, todo) = t.overall()
        val total = done + started + todo
        val active = t.unis.count { it.status != "SKIPPED" }
        val submitted = t.unis.count { it.submitted != null || it.status in setOf("SUBMITTED", "INTERVIEW_TEST", "ACTION_NEEDED", "ADMITTED") }
        val d = next?.let { daysBetween(today, it.date) }
        val pose = when { d == null -> if (t.unis.any { it.status == "ADMITTED" }) Res.drawable.swigo_celebrating else Res.drawable.swigo_proud
            d <= 3 -> Res.drawable.swigo_shocked; d <= 14 -> Res.drawable.swigo_focused; else -> Res.drawable.swigo_curious }
        Tile(Modifier.fillMaxWidth(), radius = Radius.Large, glow = true) {
            Text("Application progress", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                Ring(if (total == 0) 0f else done / total.toFloat(), 104.dp, if (total > 0 && done == total) Emerald else Gold)
                Column(Modifier.weight(1f).padding(start = 18.dp)) {
                    Text("$submitted / $active", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("universities submitted", style = MaterialTheme.typography.bodySmall, color = Muted)
                    Text("$done of $total documents ready", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 6.dp))
                }
                SwigoPortrait(pose, 64.dp, description = "SWIGO")
            }
        }
    }
    item {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text("Coming up", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onCalendar) { Text("See all") }
        }
    }
    val soon = (events.filter { it.state == EventState.OVERDUE_MISSED } + events.filter { it.state != EventState.DONE && it.date >= today }).take(5)
    if (soon.isEmpty()) item { Text("No dates ahead. Add your own with +.", color = Muted, style = MaterialTheme.typography.bodyMedium) }
    items(soon, key = { "soon-" + it.key }) { e ->
        val d = daysBetween(today, e.date)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Small)).clickable { onOpen(e) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(Radius.Small)).background(eventColor(e).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Event, null, tint = eventColor(e))
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(e.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(day(e.date), style = MaterialTheme.typography.bodySmall, color = if (e.state == EventState.OVERDUE_MISSED) Crimson else Muted)
            }
            DayBadge(d)
        }
    }
    item { Text("Quick access", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Shortcut(Modifier.weight(1f), Icons.Filled.AccountBalance, "Universities") { onPlace(Place.Unis) }
            Shortcut(Modifier.weight(1f), Icons.Filled.Description, "Documents", onDocs)
            Shortcut(Modifier.weight(1f), Icons.Filled.CalendarMonth, "Calendar", onCalendar)
            Shortcut(Modifier.weight(1f), Icons.Filled.BarChart, "Progress") { onPlace(Place.Progress) }
        }
    }
    val warnings = t.expiryWarnings()
    if (warnings.isNotEmpty()) item {
        Tile(Modifier.fillMaxWidth(), accent = Crimson, radius = Radius.Medium, onClick = onDocs) {
            Text("Expires too early", style = MaterialTheme.typography.titleSmall, color = Crimson)
            warnings.forEach { w -> Text("${w.doc.name}: ${w.doc.expiry?.let(::day)}; needs to last until ${day(w.needed)}.", style = MaterialTheme.typography.bodySmall) }
        }
    }
    val action = t.unis.filter { it.status == "ACTION_NEEDED" }
    if (action.isNotEmpty()) item {
        Tile(Modifier.fillMaxWidth(), accent = Amber, radius = Radius.Medium, onClick = { onPlace(Place.Unis) }) {
            Text("Waiting on you", style = MaterialTheme.typography.titleSmall, color = Amber)
            action.forEach { Text("${it.university}: fix requested" + (it.actionDue?.let { d -> " by ${day(d)}" } ?: ""), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun Shortcut(modifier: Modifier, icon: ImageVector, name: String, onClick: () -> Unit) =
    Tile(modifier, radius = Radius.Medium, onClick = onClick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Gold, modifier = Modifier.size(26.dp))
            Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
    }
