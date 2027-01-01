package io.github.luffy016.roottoreal

import io.github.luffy016.roottoreal.ui.SkeletonList
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Panorama
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.ui.AppMode
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.ChampionshipScreen
import io.github.luffy016.roottoreal.ui.ModeChooser
import io.github.luffy016.roottoreal.ui.GameOverlays
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.JournalScreen
import io.github.luffy016.roottoreal.ui.ProgressScreen
import io.github.luffy016.roottoreal.ui.ReciteScreen
import io.github.luffy016.roottoreal.ui.RoadmapScreen
import io.github.luffy016.roottoreal.ui.RtrTheme
import io.github.luffy016.roottoreal.ui.SettingsScreen
import io.github.luffy016.roottoreal.ui.SwigoTour
import io.github.luffy016.roottoreal.ui.TodayScreen
import io.github.luffy016.roottoreal.ui.WeekReportSheet
import io.github.luffy016.roottoreal.ui.Welcome
import io.github.luffy016.roottoreal.ui.rememberFileActions
import io.github.luffy016.rtr.systemZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlinx.datetime.minus

enum class Tab(val label: String, val icon: ImageVector) {
    Today("Quests", Icons.Filled.Flag),
    Recite("Training", Icons.Filled.FitnessCenter),
    Championship("Hero", Icons.Filled.EmojiEvents),
    Roadmap("Map", Icons.Filled.Map),
    Progress("Log", Icons.Filled.AutoStories),
}

/** The data layer, for screens that read history directly. */
val LocalRepo = staticCompositionLocalOf<Repo> { error("No Repo provided") }

/** Requests from outside the UI: the widget's buttons, a notification tap. */
class Launch {
    /** "Start session" on the widget. */
    val focus: MutableState<Boolean> = mutableStateOf(false)
    /** A quest's instance key, from tapping its title on the widget. */
    val quest: MutableState<String?> = mutableStateOf(null)
    /** An application-reminder notification. */
    val apply: MutableState<Boolean> = mutableStateOf(false)
    /** The weekly report notification, or the Log tab. */
    val report: MutableState<Boolean> = mutableStateOf(false)
    /** The vision board widget. */
    val vision: MutableState<Boolean> = mutableStateOf(false)
    /** "Start 5 min" on a reminder or the F*CK//DISTRACTIONS gate: a 5-minute sprint on the next quest. */
    val sprint: MutableState<Boolean> = mutableStateOf(false)
    /** The Monthly Wrapped notification. */
    val wrapped: MutableState<Boolean> = mutableStateOf(false)
}

/** The whole app, the same on Android, iOS and desktop. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App(vm: AppViewModel, launch: Launch = remember { Launch() }) = CompositionLocalProvider(LocalRepo provides vm.repo) {
    RtrTheme {
        var tab by rememberSaveable { mutableStateOf(Tab.Today) }
        var focus by rememberSaveable { mutableStateOf(false) }
        var settings by rememberSaveable { mutableStateOf(false) }
        var journal by rememberSaveable { mutableStateOf(false) }
        var apply by rememberSaveable { mutableStateOf(false) }
        var vision by rememberSaveable { mutableStateOf(false) }
        // Full-screen pages over the tabs: "shop", "story", "wrapped" (month in wrappedAt), "sprint", "screen" (screen time); "" = none.
        var page by rememberSaveable { mutableStateOf("") }
        var wrappedAt by rememberSaveable { mutableStateOf(0) }
        // SWIGO's tour: -1 = not showing; runs once after the first roadmap, replayable from Settings.
        val uiPrefs = remember { store("ui") }
        var tour by rememberSaveable { mutableStateOf(-1) }
        fun endTour() { tour = -1; uiPrefs.edit().putBoolean("tourDone", true).apply() }
        // One screen at a time: a tab, a top-bar button or a notification closes whatever was open, so every tap lands.
        // (Each of these screens returns early below, so one left open would hide the one just asked for.)
        fun clear() {
            if (focus || page != "") vm.refresh() // what happened there (focus XP, a sprint) shows on Quests
            focus = false; settings = false; journal = false; page = ""
        }
        // Tapping the tab that's already open starts it fresh: closes the Trophy Hall, back to the top.
        var reselect by remember { mutableStateOf(0) }
        LaunchedEffect(launch.focus.value) { if (launch.focus.value) { clear(); focus = true; launch.focus.value = false } }
        LaunchedEffect(launch.apply.value) { if (launch.apply.value) { apply = true; launch.apply.value = false } }
        LaunchedEffect(launch.vision.value) { if (launch.vision.value) { vision = true; launch.vision.value = false } }
        LaunchedEffect(launch.quest.value) { if (launch.quest.value != null) { tab = Tab.Today; clear() } }
        LaunchedEffect(launch.sprint.value) { if (launch.sprint.value) { clear(); page = "sprint"; apply = false; launch.sprint.value = false } }
        LaunchedEffect(launch.wrapped.value) {
            if (launch.wrapped.value) {
                val last = vm.today.value?.active?.today()?.let { it.minus(1, kotlinx.datetime.DateTimeUnit.MONTH) }
                if (last != null) { wrappedAt = last.year * 12 + last.month.ordinal; clear(); page = "wrapped" }
                launch.wrapped.value = false
            }
        }
        val importState by vm.import.collectAsState()
        val reciteState by vm.recite.collectAsState()
        // Back steps out of whatever is open, then returns to Today; only Back on Today leaves the app.
        BackHandler(enabled = !apply && (importState != ImportUi.Idle || page != "" || focus || settings || journal || reciteState != null || tab != Tab.Today)) {
            when {
                importState != ImportUi.Idle -> vm.cancelImport()
                page != "" -> { page = ""; vm.refresh() }
                focus -> { focus = false; vm.refresh() }
                settings -> settings = false
                journal -> journal = false
                reciteState != null -> vm.endRecite()
                else -> tab = Tab.Today
            }
        }
        val snack = remember { SnackbarHostState() }
        val message by vm.message.collectAsState()
        LaunchedEffect(message) { message?.let { snack.showSnackbar(it); vm.clearMessage() } }
        val pendingRestore by vm.restore.collectAsState()
        pendingRestore?.let { a ->
            val date = Instant.fromEpochMilliseconds(a.exportedAt).toLocalDateTime(systemZone()).date
            // Irreversible for the current data (a safety copy is still taken first), so ask in full.
            AlertDialog(
                onDismissRequest = vm::cancelRestore,
                title = { Text("Replace all data?") },
                text = { Text("This replaces everything on this device with the backup from $date: ${a.days.size} closed days, ${a.attempts.size} answers, ${a.xp.sumOf { it.amount }} XP. Your current data is copied to a safety backup first.") },
                confirmButton = { TextButton(onClick = vm::confirmRestore) { Label("Replace") } },
                dismissButton = { TextButton(onClick = vm::cancelRestore) { Label("Cancel") } },
            )
        }
        // What the app is for (roadmap, applications or both): asked once on a fresh install; existing installs keep both.
        val mode = AppMode.mode
        val loadedTop by vm.loaded.collectAsState()
        val todayTop by vm.today.collectAsState()
        val trackerTop by io.github.luffy016.roottoreal.apply.TrackerStore.tracker.collectAsState()
        LaunchedEffect(mode, loadedTop, todayTop != null, trackerTop != null) {
            if (mode == null && loadedTop && (todayTop != null || trackerTop != null)) AppMode.choose(AppMode.BOTH)
        }
        if (mode == null) { if (loadedTop && todayTop == null && trackerTop == null) ModeChooser(); return@RtrTheme }
        // The vision board is its own space: the whole app, or opened over the roadmap or the tracker.
        if (mode == AppMode.VISION) { io.github.luffy016.roottoreal.vision.VisionScreen(Modifier.fillMaxSize(), onClose = null); return@RtrTheme }
        // Applications are their own space: the game's bars step aside while it's open, or it's the whole app.
        if (mode == AppMode.APPLY) io.github.luffy016.roottoreal.apply.ApplyScreen(Modifier.fillMaxSize(), onVision = { vision = true }, onClose = null)
        else if (apply && AppMode.apply) io.github.luffy016.roottoreal.apply.ApplyScreen(Modifier.fillMaxSize(), onVision = { vision = true }) { apply = false }
        else Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
            if (!focus && !settings && !journal) Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    // One line always: on large text sizes the wordmark shrinks instead of breaking onto two lines.
                    androidx.compose.foundation.text.BasicText(androidx.compose.ui.text.buildAnnotatedString {
                        listOf("ROOT", "TO", "REAL").forEachIndexed { i, w ->
                            if (i > 0) withStyle(androidx.compose.ui.text.SpanStyle(color = io.github.luffy016.roottoreal.ui.Muted.copy(alpha = 0.6f))) { append("//") }
                            append(w)
                        }
                    }, style = io.github.luffy016.roottoreal.ui.Numeral.copy(fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = 1.sp, color = Gold), maxLines = 1, softWrap = false,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 20.sp), modifier = Modifier.weight(1f))
                    if (AppMode.apply) IconButton(onClick = { apply = true; journal = false; settings = false }) { Icon(Icons.Filled.School, contentDescription = "Applications") }
                    IconButton(onClick = { vision = true }) { Icon(Icons.Filled.Panorama, contentDescription = "Vision board") }
                    IconButton(onClick = { clear(); journal = true }) { Icon(Icons.Filled.EditNote, contentDescription = "Journal") }
                    IconButton(onClick = { clear(); settings = true }) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                }
                todayTop?.let { io.github.luffy016.roottoreal.ui.Hud(vm.repo, it, onLevel = { clear(); tab = Tab.Championship }, onCoins = { clear(); page = "shop" }) }
            }
        }, bottomBar = {
            io.github.luffy016.roottoreal.ui.FloatingBar(Tab.entries.map { it.icon to it.label }, tab.ordinal, onSelect = { i ->
                val t = Tab.entries[i]
                if (t == tab && !focus && !settings && !journal && page == "" && importState == ImportUi.Idle) reselect++
                // An import lives on the Map tab; leaving for another tab drops it, as Back does.
                if (importState != ImportUi.Idle && t != Tab.Roadmap) vm.cancelImport()
                clear(); tab = t
            })
        }) { pad ->
            val today by vm.today.collectAsState()
            val loaded by vm.loaded.collectAsState()
            val importUi by vm.import.collectAsState()
            val recite by vm.recite.collectAsState()
            val ready by vm.ready.collectAsState()
            // Day closing catches up whenever the app comes back (RTR §16.5); no background job needed.
            LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose { } }
            val m = Modifier.padding(pad)
            if (!loaded) return@Scaffold SkeletonList(m)
            if (focus) return@Scaffold Env.platform.FocusScreen(m) { focus = false; vm.refresh() }
            // An import started from Settings shows its check and preview on top of everything.
            if (importUi != ImportUi.Idle) return@Scaffold RoadmapScreen(vm, importUi, today, m)
            LaunchedEffect(today != null) { if (today != null && tour < 0 && !uiPrefs.getBoolean("tourDone", false)) tour = 0 }
            // Reminders are on by default; ask the OS once, when there's a plan to remind about.
            LaunchedEffect(today != null) {
                if (today != null && !uiPrefs.getBoolean("notifyAsked", false)) {
                    uiPrefs.edit().putBoolean("notifyAsked", true).apply()
                    if (ReminderPrefs.enabled()) Env.platform.requestNotificationPermission()
                }
            }
            today?.let { t ->
                when (page) {
                    "shop" -> return@Scaffold io.github.luffy016.roottoreal.hooks.ShopScreen(m) { page = "" }
                    "screen" -> return@Scaffold Env.platform.ScreenTimeScreen(m) { page = "" }
                    "story" -> return@Scaffold io.github.luffy016.roottoreal.hooks.StoryScreen(vm.repo, t, m) { page = "" }
                    "wrapped" -> return@Scaffold io.github.luffy016.roottoreal.hooks.WrappedScreen(vm.repo, t.active, wrappedAt / 12,
                        kotlinx.datetime.Month.entries[wrappedAt % 12], m) { page = "" }
                    "sprint" -> {
                        val next = t.mission.items.firstOrNull { !it.done && it.task.priority == "required" && it.state != io.github.luffy016.rtr.TaskState.SKIPPED && it.state != io.github.luffy016.rtr.TaskState.LOCKED }
                            ?: t.mission.items.firstOrNull { !it.done && it.state != io.github.luffy016.rtr.TaskState.SKIPPED && it.state != io.github.luffy016.rtr.TaskState.LOCKED }
                        return@Scaffold io.github.luffy016.roottoreal.hooks.SprintScreen(next, m, onKeep = vm::keepDay,
                            onQuestDone = { next?.let { vm.setState(it, io.github.luffy016.rtr.TaskState.COMPLETED) } }) { page = ""; vm.refresh() }
                    }
                }
            }
            LaunchedEffect(tour >= 0) { if (tour >= 0) clear() }
            if (journal) return@Scaffold JournalScreen(vm.repo, today, m, onSave = vm::saveJournal) { journal = false }
            if (settings) return@Scaffold SettingsScreen(vm, today, m, onTour = { settings = false; tour = 0 }) { settings = false }
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (fadeIn(tween(180)) + slideInHorizontally(tween(240)) { direction * it / 16 }) togetherWith
                        (fadeOut(tween(120)) + slideOutHorizontally(tween(180)) { -direction * it / 16 })
                },
                label = "tab transition",
            ) { visibleTab -> key(reselect) {
                when (visibleTab) {
                    Tab.Today -> today?.let {
                        TodayScreen(it, vm.repo, m, vm::setState, vm::toggleCheck, onFocus = { focus = true },
                            openQuest = launch.quest.value, onQuestOpened = { launch.quest.value = null },
                            onJournal = vm::saveJournal, onCamp = vm::makeCamp, onBreakCamp = vm::breakCamp, onApply = { apply = true },
                            onShop = { page = "shop" }, onSprint = { page = "sprint" }, onRestart = { vm.restartOn(it.active.today()) },
                            onScreenTime = { page = "screen" })
                    } ?: Welcome(m, rememberFileActions(vm))
                    Tab.Recite -> ReciteScreen(vm, recite, today != null, ready, m)
                    Tab.Championship -> ChampionshipScreen(vm.repo, today, m, onShop = { page = "shop" }, onStory = { page = "story" })
                    Tab.Roadmap -> RoadmapScreen(vm, importUi, today, m)
                    Tab.Progress -> ProgressScreen(vm.repo, today, m, onReport = { launch.report.value = true },
                        onWrapped = { y, mo -> wrappedAt = y * 12 + mo.ordinal; page = "wrapped" })
                }
            } }
            today?.let { GameOverlays(vm.repo, it) }
            io.github.luffy016.roottoreal.hooks.ChestOverlay(Modifier.padding(bottom = 72.dp))
            if (launch.report.value) today?.let { WeekReportSheet(vm.repo, it) { launch.report.value = false } }
            if (tour >= 0) SwigoTour(tour, m, onTab = { tab = it }, onStep = { tour = it }, onDone = ::endTour)
        }
        if (vision) io.github.luffy016.roottoreal.vision.VisionScreen(Modifier.fillMaxSize()) { vision = false }
    }
}
