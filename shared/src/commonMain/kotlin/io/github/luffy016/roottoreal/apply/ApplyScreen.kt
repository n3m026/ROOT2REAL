@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material.icons.filled.Panorama
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.backhandler.PredictiveBackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.CustomEvent
import io.github.luffy016.apply.Event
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
import io.github.luffy016.roottoreal.Platform
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_curious
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_proud
import io.github.luffy016.roottoreal.res.swigo_shocked
import io.github.luffy016.roottoreal.ui.AmbientLight
import io.github.luffy016.roottoreal.ui.Amber
import io.github.luffy016.roottoreal.ui.Background
import io.github.luffy016.roottoreal.ui.Confetti
import io.github.luffy016.roottoreal.ui.ContinuousShape
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.EmptyState
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Ink
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Looks
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.PopText
import io.github.luffy016.roottoreal.ui.Numeral
import io.github.luffy016.roottoreal.ui.friendlyDate
import androidx.compose.ui.unit.sp
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.SkeletonList
import io.github.luffy016.roottoreal.ui.SwigoPortrait
import io.github.luffy016.roottoreal.ui.Tile
import io.github.luffy016.roottoreal.ui.Tilt
import io.github.luffy016.roottoreal.ui.depth
import io.github.luffy016.roottoreal.ui.entrance
import io.github.luffy016.roottoreal.ui.focusRing
import io.github.luffy016.roottoreal.ui.fullBleed
import io.github.luffy016.roottoreal.ui.glass
import io.github.luffy016.roottoreal.ui.tilt
import io.github.luffy016.rtr.today
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** The four places on the tracker's own bar; the + in the middle adds things. */
private enum class Place(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home), Unis("Universities", Icons.Filled.AccountBalance), Lists("Checklists", Icons.Filled.Checklist), Progress("Progress", Icons.Filled.BarChart)
}

private val desktop get() = Env.platform.kind == Platform.Kind.Desktop

/**
 * The admissions tracker as its own space, with its own bar (Home, Universities, +, Checklists, Progress).
 * Pages (a university, the calendar, the shared documents, a checklist, settings) open on top and Back closes them,
 * following the finger with the system's predictive back. [onClose] is null when the tracker is the whole app.
 */
@Composable
fun ApplyScreen(modifier: Modifier, onVision: () -> Unit, onClose: (() -> Unit)?) {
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
    var adding by remember { mutableStateOf(false) }
    var commands by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<Pair<String, List<Issue>>?>(null) }
    var ai by remember { mutableStateOf(false) } // "Use any spreadsheet": the prompt for the student's AI, then its reply
    @Suppress("DEPRECATION") // LocalClipboardManager reads and writes plain text the same way on every platform
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var stage by rememberSaveable { mutableStateOf(0) }
    var listView by rememberSaveable { mutableStateOf(0) }
    var progressView by rememberSaveable { mutableStateOf(0) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val today = today()
    // A new number each time the tracker opens (or the app comes back after a minute away): the globe spins again.
    // One intro per opening of the tracker; saved, so a rotation or coming back from another app doesn't replay it.
    val intro = rememberSaveable { Intro.next() }

    // Pages: the page shrinks and slides with the back swipe, and closes when it's let go.
    PredictiveBackHandler(enabled = pages.isNotEmpty()) { progress ->
        try { progress.collect { backProgress = it.progress }; backProgress = 0f; pop() }
        catch (e: CancellationException) { backProgress = 0f; throw e }
    }
    BackHandler(enabled = pages.isEmpty() && (place != Place.Home || onClose != null)) {
        if (place != Place.Home) place = Place.Home else onClose?.invoke()
    }

    // Undo: the change is already saved; Undo puts the old state back unless something else changed since.
    val undo: (String, (Tracker) -> Tracker) -> Unit = { message, change ->
        val before = TrackerStore.load()
        edit(change)
        val after = TrackerStore.load()
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            if (snack.showSnackbar(message, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                if (TrackerStore.load() === after) TrackerStore.save(before) else snack.showSnackbar("Can't undo: something else changed since.")
            }
        }
    }

    val toast: (String, () -> Unit, () -> Unit) -> Unit = { message, onUndo, expire ->
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            if (snack.showSnackbar(message, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) onUndo() else expire()
        }
    }

    // An Excel file or an AI's reply: read off the main thread (the placeholder keeps moving), then merged by ID.
    fun land(read: suspend () -> io.github.luffy016.apply.ImportResult) {
        scope.launch {
            importing = true
            try {
                val r = withContext(Dispatchers.Default) { read() }
                val fresh = r.tracker
                report = if (fresh == null) "Nothing was imported" to r.issues else {
                    val old = TrackerStore.load()
                    val (t, mergeIssues) = if (old != null) merge(old, fresh) else fresh to emptyList()
                    TrackerStore.save(t)
                    (if (old != null) "Updated: ${t.unis.size} universities" else "Imported ${t.unis.size} universities") to (r.issues + mergeIssues)
                }
            } finally { importing = false }
        }
    }
    val importer = rememberFilePickerLauncher(type = FileKitType.File(listOf("xlsx"))) { file ->
        file ?: return@rememberFilePickerLauncher
        land { TrackerImport.read(file.readBytes()) }
    }
    val xlsxSaver = rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) { f ->
        val t = tracker ?: return@rememberFileSaverLauncher
        f?.let { scope.launch { it.write(TrackerExport.xlsx(t, today)) } }
    }
    // The blank-ish workbook to fill in: fictional sample rows that show the format (see APPLICATION_TRACKER_TEMPLATE.xlsx).
    val templateSaver = rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) { f ->
        f?.let { scope.launch { it.write(TrackerExport.xlsx(io.github.luffy016.apply.TrackerTemplate.sample, today)) } }
    }
    val icsSaver = rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) { f ->
        val t = tracker ?: return@rememberFileSaverLauncher
        f?.let { scope.launch { it.write(TrackerExport.ics(t, today).encodeToByteArray()) } }
    }
    val shareToday = { t: Tracker -> Env.platform.share(t.remindersOn(today).joinToString("\n") { "• ${it.text}" }.ifEmpty { "No application reminders today." }) }

    // Any layout of spreadsheet: the student's own AI converts it with our prompt; this app only reads the reply.
    if (ai) {
        var copied by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { ai = false },
            title = { Text("Use any spreadsheet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("1. Copy our prompt.")
                    OutlinedButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(io.github.luffy016.apply.TrackerAi.PROMPT)); copied = true },
                        Modifier.fillMaxWidth()) { Label(if (copied) "Prompt copied" else "Copy the prompt") }
                    Text("2. In any AI chat (ChatGPT, Gemini, Claude…), attach your spreadsheet or paste its cells, then paste the prompt and send.")
                    Text("3. Copy the AI's whole reply and tap Paste reply. Dates and deadlines come only from your sheet; check them on the official pages.")
                    Text("This app uploads nothing. The AI sees only what you give it.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            },
            confirmButton = { Button(onClick = { ai = false; val text = clipboard.getText()?.text.orEmpty(); land { io.github.luffy016.apply.TrackerAi.read(text) } }) { Label("Paste reply") } },
            dismissButton = { TextButton(onClick = { ai = false }) { Label("Cancel") } })
    }
    report?.let { (title, issues) ->
        AlertDialog(onDismissRequest = { report = null }, confirmButton = { TextButton(onClick = { report = null }) { Label("OK") } },
            title = { Text(title) },
            text = {
                LazyColumn(Modifier.height(320.dp)) {
                    if (issues.isEmpty()) item { Text("No problems found.") }
                    items(issues) { i -> Text("• ${i.where}: ${i.message}", color = if (i.error) Crimson else Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp)) }
                }
            })
    }
    val t = tracker
    if (t != null) {
        editing?.let { EventEditor(t, it) { editing = null } }
        newList?.let { start -> ListDialog(start) { made -> newList = null; made?.let { push("list:${it.id}") } } }
        if (addUni) AddUniDialog(t) { id -> addUni = false; id?.let { push("uni:$it:0") } }
        if (adding) AddSheet(onDismiss = { adding = false }, onEvent = { editing = CustomEvent(t.newCustomId(), "", today) },
            onList = { newList = MyList(t.newListId(), "") }, onUni = { addUni = true })
        if (commands) CommandMenu(t, onDismiss = { commands = false }) { cmd ->
            commands = false
            when (cmd) {
                "home", "unis", "lists", "progress" -> { stack = ""; place = Place.entries.first { it.name.lowercase() == cmd || (cmd == "unis" && it == Place.Unis) || (cmd == "lists" && it == Place.Lists) } }
                "event" -> editing = CustomEvent(t.newCustomId(), "", today)
                "list" -> newList = MyList(t.newListId(), "")
                "uni" -> addUni = true
                "import" -> importer.launch()
                "export" -> xlsxSaver.launch("Germany_App_Tracker", "xlsx")
                "template" -> templateSaver.launch("APPLICATION_TRACKER_TEMPLATE", "xlsx")
                "ics" -> icsSaver.launch("application-deadlines", "ics")
                "share" -> shareToday(t)
                else -> push(cmd)
            }
        }
    }
    // A page whose university or checklist is gone (removed here, or by an import) closes.
    LaunchedEffect(t, stack) {
        val top = pages.lastOrNull() ?: return@LaunchedEffect
        val gone = top.startsWith("uni:") && t?.uni(top.split(':')[1]) == null || top.startsWith("list:") && t?.lists?.none { it.id == top.removePrefix("list:") } != false
        if (gone) pop()
    }
    val top = pages.lastOrNull()
    // Ctrl+K (⌘K) opens the command menu on a keyboard.
    val keys = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (desktop) runCatching { keys.requestFocus() } }

    Box(modifier.focusRequester(keys).focusable().onPreviewKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && (e.isCtrlPressed || e.isMetaPressed) && e.key == Key.K && t != null) { commands = true; true } else false
    }) {
        Scaffold(Modifier.fillMaxSize(), containerColor = Background, contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
            snackbarHost = { SnackbarHost(snack) }, topBar = {
            Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 4.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                if (top != null) IconButton(onClick = ::pop) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                else if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to the dungeon") }
                else Box(Modifier.size(16.dp))
                Column(Modifier.weight(1f)) {
                    val title = when {
                        top == null -> if (place == Place.Home) "Applications" else place.label
                        top.startsWith("uni:") -> t?.uni(top.split(':')[1])?.university.orEmpty()
                        top.startsWith("list:") -> t?.lists?.firstOrNull { it.id == top.removePrefix("list:") }?.title.orEmpty()
                        top == "cal" -> "Calendar"; top == "docs" -> "Shared documents"; top == "dream" -> "Globe destinations"; else -> "Settings"
                    }
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (top == null && place == Place.Home) t?.profile?.let { p -> listOf(p.targetIntake, p.targetCountry).filter { it.isNotBlank() }.joinToString(" · ") }
                        ?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Muted) }
                }
                if (top == null && t != null) {
                    Hint(if (desktop) "Search and commands · Ctrl K" else "Search and commands") {
                        IconButton(onClick = { commands = true }) { Icon(Icons.Filled.Search, contentDescription = "Search and commands") }
                    }
                    Hint("Vision board") { IconButton(onClick = onVision) { Icon(Icons.Filled.Panorama, contentDescription = "Vision board") } }
                    Hint("Calendar") { IconButton(onClick = { push("cal") }) { Icon(Icons.Filled.CalendarMonth, contentDescription = "Calendar") } }
                    Hint("Settings") { IconButton(onClick = { push("settings") }) { Icon(Icons.Filled.Settings, contentDescription = "Settings") } }
                }
            }
        }, bottomBar = {
            if (t != null && top == null) io.github.luffy016.roottoreal.ui.FloatingBar(Place.entries.map { it.icon to it.label }, place.ordinal,
                onSelect = { place = Place.entries[it] }, center = { AddButton(open = adding) { adding = true } }, centerAt = 2)
        }) { pad ->
            if (t == null) {
                EmptyState(Modifier.padding(pad), "Track your university applications",
                    "Import your shortlist workbook (.xlsx), or start from scratch and add universities by hand. Everything is worked out on this device; nothing is uploaded.") {
                    Button(onClick = { importer.launch() }, Modifier.padding(top = 16.dp)) { Label("Import workbook") }
                    OutlinedButton(onClick = { ai = true }) { Label("Use any spreadsheet (with your AI)") }
                    OutlinedButton(onClick = { templateSaver.launch("APPLICATION_TRACKER_TEMPLATE", "xlsx") }) { Label("Get the Excel template") }
                    TextButton(onClick = { TrackerStore.save(Tracker(schemaVersion = "1.1")) }) { Label("Start from scratch") }
                }
                if (importing) SkeletonList(Modifier.padding(pad).background(Background))
                return@Scaffold
            }
            CompositionLocalProvider(LocalUndo provides undo, LocalToast provides toast, LocalIntro provides intro) {
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalShared provides this) {
                        AnimatedContent(top ?: place.name, Modifier.graphicsLayer {
                            val p = backProgress
                            scaleX = 1f - 0.08f * p; scaleY = 1f - 0.08f * p; translationX = p * 24.dp.toPx()
                            shape = ContinuousShape(Radius.Large); clip = p > 0f
                        }, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }, label = "apply page") { key ->
                            CompositionLocalProvider(LocalAnim provides this) {
                                Page(key, t, today, pad, query, { query = it }, stage, { stage = it }, listView, { listView = it }, progressView, { progressView = it },
                                    push = ::push, pop = ::pop, onEdit = { editing = it }, onPlace = { place = it }, onNewList = { newList = MyList(t.newListId(), "") },
                                    onImport = { importer.launch() }, onExport = { xlsxSaver.launch("Germany_App_Tracker", "xlsx") },
                                    onIcs = { icsSaver.launch("application-deadlines", "ics") }, onShare = { shareToday(t) },
                                    onTemplate = { templateSaver.launch("APPLICATION_TRACKER_TEMPLATE", "xlsx") }, onAi = { ai = true })
                            }
                        }
                    }
                }
            }
            if (importing) SkeletonList(Modifier.padding(pad).background(Background))
        }
        Confetti(Celebrate.burst)
    }
}

@Composable
private fun Page(key: String, t: Tracker, today: LocalDate, pad: PaddingValues, query: String, onQuery: (String) -> Unit, stage: Int, onStage: (Int) -> Unit,
                 listView: Int, onListView: (Int) -> Unit, progressView: Int, onProgressView: (Int) -> Unit, push: (String) -> Unit, pop: () -> Unit,
                 onEdit: (CustomEvent) -> Unit, onPlace: (Place) -> Unit, onNewList: () -> Unit,
                 onImport: () -> Unit, onExport: () -> Unit, onIcs: () -> Unit, onShare: () -> Unit, onTemplate: () -> Unit, onAi: () -> Unit) {
    val list = Modifier.fillMaxSize().padding(pad)
    val home = key == Place.Home.name
    val edge = PaddingValues(start = 16.dp, end = 16.dp, top = if (home) 0.dp else 8.dp, bottom = 32.dp)
    if (key.startsWith("uni:")) {
        val parts = key.split(':')
        t.uni(parts[1])?.let { UniPage(t, it, today, parts.getOrNull(2)?.toIntOrNull() ?: 0, list, edge) }
        return
    }
    LazyColumn(list, contentPadding = edge, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            key == "cal" -> item { CalendarSection(t, today, onOpenUni = { push("uni:$it:0") }, onEdit = onEdit) }
            key == "docs" -> docsPage(t)
            key == "dream" -> dreamPage(t)
            key == "settings" -> settingsPage(t, onImport = onImport, onExport = onExport, onIcs = onIcs, onShare = onShare, onTemplate = onTemplate, onAi = onAi)
            key.startsWith("list:") -> t.lists.firstOrNull { it.id == key.removePrefix("list:") }?.let { l -> listPage(l, onDeleted = pop) }
            key == Place.Unis.name -> uniList(t, today, query, onQuery, stage, onStage) { push("uni:$it:0") }
            key == Place.Lists.name -> checklists(t, listView, onListView, onDocs = { push("docs") }, onUni = { push("uni:$it:2") }, onList = { push("list:$it") }, onNew = onNewList)
            key == Place.Progress.name -> progressPage(t, progressView, onProgressView) { push("uni:$it:2") }
            else -> home(t, today, onCalendar = { push("cal") }, onOpen = { e -> e.custom?.let(onEdit) ?: e.uni?.let { push("uni:${it.id}:0") } },
                onPlace = onPlace, onDocs = { push("docs") })
        }
    }
}

/** A label on long-press (touch) or hover (mouse), with the keyboard shortcut where there is one. */
@Composable
private fun Hint(text: String, content: @Composable () -> Unit) =
    TooltipBox(TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below), tooltip = { PlainTooltip { Text(text) } }, state = rememberTooltipState(), content = content)

/** The + in the middle of the bar: turns into × while its sheet is open. Its shadow carries its own colour. */
@Composable
private fun RowScope.AddButton(open: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 45f else 0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "plus")
    val source = remember { MutableInteractionSource() }
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(48.dp).shadow(8.dp, CircleShape, ambientColor = Gold, spotColor = Gold).clip(CircleShape).background(Gold)
            .focusRing(source, CircleShape, 3.dp).clickable(source, ripple(), onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, contentDescription = if (open) "Close" else "Add", tint = Looks.look.onHighlight, modifier = Modifier.graphicsLayer { rotationZ = turn })
        }
    }
}

/** What + can add, in a sheet that swipes down to close. */
@Composable
private fun AddSheet(onDismiss: () -> Unit, onEvent: () -> Unit, onList: () -> Unit, onUni: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = io.github.luffy016.roottoreal.ui.Card) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add", style = MaterialTheme.typography.titleLarge)
            listOf(Triple(Icons.Filled.Event, "Calendar event", "A date to remember, with its own reminders") to onEvent,
                Triple(Icons.Filled.Checklist, "Checklist", "Your own list, like visa and funds") to onList,
                Triple(Icons.Filled.AccountBalance, "University", "One that isn't in your workbook") to onUni).forEachIndexed { i, (what, run) ->
                Tile(Modifier.fillMaxWidth().entrance(i), radius = Radius.Medium, onClick = { onDismiss(); run() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(what.first, null, tint = Gold)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(what.second, style = MaterialTheme.typography.titleSmall)
                            Text(what.third, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                }
            }
        }
    }
}

/** Type to jump anywhere or run an action. Enter opens the first match. */
@Composable
private fun CommandMenu(t: Tracker, onDismiss: () -> Unit, onRun: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val all = listOf("home" to "Home", "unis" to "Universities", "lists" to "Checklists", "progress" to "Progress", "cal" to "Calendar",
        "docs" to "Shared documents", "settings" to "Settings", "dream" to "Globe destinations", "event" to "New calendar event", "list" to "New checklist", "uni" to "Add a university",
        "import" to "Update from Excel", "template" to "Get the Excel template", "export" to "Export Excel", "ics" to "Add dates to the phone calendar", "share" to "Share today's reminders") +
        t.unis.map { "uni:${it.id}:0" to it.university } + t.lists.map { "list:${it.id}" to it.title }
    val hits = all.filter { q.isBlank() || it.second.contains(q.trim(), ignoreCase = true) }.take(8)
    AlertDialog(onDismissRequest = onDismiss, confirmButton = {}, title = null, text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("Go to or do…") },
                leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { hits.firstOrNull()?.let { onRun(it.first) } }))
            hits.forEachIndexed { i, (k, name) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(ContinuousShape(Radius.Small)).clickable { onRun(k) }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Ink, fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (i == 0) Text("Enter", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
            if (hits.isEmpty()) Text("Nothing matches.", color = Muted, modifier = Modifier.padding(8.dp))
            if (desktop) Text("Ctrl K or ⌘K opens this · Esc closes", style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
        }
    })
}

/** Home: Earth flying in to the destination, then the glass hero, the next dates in words, and shortcuts. */
private fun LazyListScope.home(t: Tracker, today: LocalDate, onCalendar: () -> Unit, onOpen: (Event) -> Unit, onPlace: (Place) -> Unit, onDocs: () -> Unit) {
    val events = t.events(today)
    val next = events.firstOrNull { it.state != EventState.DONE && it.date >= today }
    item { GlobeHero(t) }
    item { Hero(t, today, next) }
    item {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text("Coming up", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onCalendar) { Label("See all") }
        }
    }
    val soon = (events.filter { it.state == EventState.OVERDUE_MISSED } + events.filter { it.state != EventState.DONE && it.date >= today }).take(5)
    if (soon.isEmpty()) item { Text("No dates ahead. Add your own with +.", color = Muted, style = MaterialTheme.typography.bodyMedium) }
    items(soon, key = { "soon-" + it.key }) { e ->
        val d = daysBetween(today, e.date)
        Row(Modifier.fillMaxWidth().clip(ContinuousShape(Radius.Small)).clickable { onOpen(e) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(ContinuousShape(Radius.Small)).background(eventColor(e).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Event, null, tint = eventColor(e))
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(e.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(friendlyDate(e.date), style = MaterialTheme.typography.bodySmall, color = if (e.state == EventState.OVERDUE_MISSED) Crimson else Muted)
            }
            DayBadge(d)
        }
    }
    item { Text("Quick access", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Universities and Progress are on the bar already; these are the two places it doesn't reach.
            Shortcut(Modifier.weight(1f), Icons.Filled.Description, "Documents", onDocs)
            Shortcut(Modifier.weight(1f), Icons.Filled.CalendarMonth, "Calendar", onCalendar)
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

/**
 * The one loud thing on Home: edge to edge, a soft light drifting behind two sheets of glass. Pressing tilts the stack
 * toward the finger and the layers separate a little (an exploded view): the back sheet, the card, the ring and SWIGO.
 */
@Composable
private fun Hero(t: Tracker, today: LocalDate, next: Event?) {
    val (done, started, todo) = t.overall()
    val total = done + started + todo
    val active = t.unis.count { it.status != "SKIPPED" }
    val submitted = t.unis.count { it.submitted != null || it.status in setOf("SUBMITTED", "INTERVIEW_TEST", "ACTION_NEEDED", "ADMITTED") }
    val d = next?.let { daysBetween(today, it.date) }
    val pose = when { d == null -> if (t.unis.any { it.status == "ADMITTED" }) Res.drawable.swigo_celebrating else Res.drawable.swigo_proud
        d <= 3 -> Res.drawable.swigo_shocked; d <= 14 -> Res.drawable.swigo_focused; else -> Res.drawable.swigo_curious }
    val tilt = remember { Tilt() }
    val shape = ContinuousShape(Radius.Large)
    Box(Modifier.fullBleed(16.dp).fillMaxWidth()) {
        AmbientLight(Modifier.matchParentSize())
        Box(Modifier.padding(horizontal = 16.dp, vertical = 24.dp).tilt(tilt)) {
            Box(Modifier.matchParentSize().depth(tilt, -1.5f).graphicsLayer { translationY = 8.dp.toPx(); scaleX = 0.94f }.glass(shape, 0.5f))
            Column(Modifier.fillMaxWidth().glass(shape).padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.depth(tilt, 1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Ring(if (total == 0) 0f else done / total.toFloat(), 104.dp, if (total > 0 && done == total) Emerald else Gold)
                        Text("documents", style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.padding(top = 8.dp))
                    }
                    Column(Modifier.weight(1f).padding(start = 24.dp)) {
                        PopText("$submitted/$active", Numeral.copy(fontSize = 40.sp, lineHeight = 48.sp))
                        Text("submitted", style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                    Box(Modifier.depth(tilt, 2f)) { SwigoPortrait(pose, 64.dp, description = "SWIGO") }
                }
                if (next != null && d != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
                    DayBadge(d)
                    Text("  ${next.title}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Shortcut(modifier: Modifier, icon: ImageVector, name: String, onClick: () -> Unit) =
    Tile(modifier, radius = Radius.Medium, onClick = onClick) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Gold, modifier = Modifier.size(24.dp))
            Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        }
    }
