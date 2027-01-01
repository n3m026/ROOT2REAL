package io.github.luffy016.roottoreal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.AlertDialog
import kotlinx.datetime.LocalDate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.AppViewModel
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.TodayUi

/** Everything that isn't daily use lives here, so the main tabs stay simple. */
@Composable
fun SettingsScreen(vm: AppViewModel, today: TodayUi?, modifier: Modifier, onTour: () -> Unit = {}, onClose: () -> Unit) {
    val files = rememberFileActions(vm)
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Label("Done") }
        }
        LookPicker()
        HorizontalDivider()
        Section("What this app shows", "The roadmap game, your university applications, or both.")
        AppModePicker()
        HorizontalDivider()
        Section("Reminders", "SWIGO reminds you when you usually start, then at 8:30 pm and 10 pm if nothing is done yet. At most 3 a day, never at night. After a week away he stops.")
        ReminderRow()
        NotifyToggle("Streak guard", "8:30 pm and 10 pm: a nudge if nothing is done yet, or a heads-up before a boss gate.", io.github.luffy016.roottoreal.ReminderPrefs.streakGuard()) {
            io.github.luffy016.roottoreal.ReminderPrefs.setFlag("streakGuard", it) }
        NotifyToggle("Weekly report", "Sunday evening: your week in numbers.", io.github.luffy016.roottoreal.ReminderPrefs.weekly()) {
            io.github.luffy016.roottoreal.ReminderPrefs.setFlag("weekly", it) }
        NotifyToggle("Application deadlines", "9:00 am: VPD, portal and deadline reminders from your university tracker, until each one is submitted.",
            io.github.luffy016.roottoreal.ReminderPrefs.applyReminders()) { io.github.luffy016.roottoreal.ReminderPrefs.setFlag("apply", it) }
        if (today != null) OutlinedButton(onClick = vm::previewNotifications, Modifier.fillMaxWidth()) { Label("Preview notifications") }
        NotifyToggle("Autoplay next quest", "After you finish a quest, the next one opens by itself in 5 seconds. You can cancel it.",
            io.github.luffy016.roottoreal.store("ui").getBoolean("autoplay", true)) { io.github.luffy016.roottoreal.store("ui").edit().putBoolean("autoplay", it).apply() }
        HorizontalDivider()
        if (Env.platform.hasWidget) {
            Section("Home-screen widget", "SWIGO keeps you company: today's day, missions, streak and XP. Resize it for the small, medium or large layout. Tap SWIGO for a head pat.")
            OutlinedButton(onClick = { Env.platform.pinWidget() }, Modifier.fillMaxWidth()) { Text("Add widget to home screen") }
        }
        if (today != null) OutlinedButton(onClick = onTour, Modifier.fillMaxWidth()) { Label("Replay SWIGO's tour") }
        SwigoSettings()
        HorizontalDivider()
        Section("Your data", "Everything stays on this device. Save a backup file now and then, especially before changing devices.")
        NotifyToggle("Automatic weekly backup", "Every Sunday to ${Env.platform.backupPlace} (keeps the last four)." +
            (io.github.luffy016.roottoreal.ReminderPrefs.lastBackup()?.let { " Last: $it." } ?: ""), io.github.luffy016.roottoreal.ReminderPrefs.autoBackup()) {
            io.github.luffy016.roottoreal.ReminderPrefs.setFlag("autoBackup", it) }
        OutlinedButton(onClick = vm::backupNow, Modifier.fillMaxWidth()) { Label("Back up now") }
        OutlinedButton(onClick = files.backup, Modifier.fillMaxWidth()) { Label("Save a backup somewhere else") }
        OutlinedButton(onClick = files.restore, Modifier.fillMaxWidth()) { Label("Restore from a backup") }
        HorizontalDivider()
        Section("Roadmap", today?.let { "Current: ${it.active.roadmap.roadmap!!.title}. Adding a newer version of the same roadmap keeps your progress." }
            ?: "No roadmap yet.")
        OutlinedButton(onClick = files.paste, Modifier.fillMaxWidth()) { Label("Paste roadmap from AI chat") }
        OutlinedButton(onClick = files.import, Modifier.fillMaxWidth()) { Label(if (today == null) "Choose roadmap file(s)" else "Add or update from file(s)") }
        if (today != null) RestartOn(vm, today)
        HorizontalDivider()
        Text("ROOT//TO//REAL works offline and has no internet access. No accounts, no tracking. Your data never leaves this device.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Fell behind? Day 1 moves to a date you pick; the old run stays in the history. Asks before doing it. */
@Composable
private fun RestartOn(vm: AppViewModel, today: TodayUi) {
    var picking by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf<LocalDate?>(null) }
    OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) { Label("Start again on a date") }
    if (picking) io.github.luffy016.roottoreal.apply.PickDate(today.active.today(), onDismiss = { picking = false }) { date = it }
    date?.let { d ->
        AlertDialog(onDismissRequest = { date = null },
            title = { Text("Start again on ${friendlyDate(d)}?") },
            text = { Text("Day 1 of ${today.active.roadmap.roadmap!!.title} moves to ${friendlyDate(d)} and today's progress starts fresh. This run stays in your history, and nothing before that date counts as missed.") },
            confirmButton = { TextButton(onClick = { vm.restartOn(d); date = null }) { Label("Start again") } },
            dismissButton = { TextButton(onClick = { date = null }) { Label("Cancel") } })
    }
}

@Composable
private fun Section(title: String, body: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** SWIGO's voice: mood (automatic by default), language, intensity, profanity. Changes show on the widget at once. */
@Composable
private fun SwigoSettings() {
    var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    fun set(key: String, v: Any) { io.github.luffy016.roottoreal.widget.Swigo.set(key, v); tick++; Env.platform.refreshWidget() }
    val s = io.github.luffy016.roottoreal.widget.Swigo
    key(tick) {
        Text("SWIGO's mood", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        Choices(listOf("auto" to "Automatic") + s.MOODS.values.map { it.key to it.label.substringBefore(" ·") }, s.moodOverride()) { set("mood", it) }
        Text(if (s.moodOverride() == "auto") "Automatic: curious in the morning, happy once you start, angry at 6 pm and furious at 9 pm if nothing is done, proud when the day is clear, sleepy after 11 pm."
            else "Fixed mood. Choose Automatic to let SWIGO react to your day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Language", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        Choices(listOf("mx" to "Mixed EN + JP", "en" to "English", "jp" to "Japanese (romaji)"), s.lang()) { set("lang", it) }
        Text("Intensity", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        Choices(listOf("calm" to "Calm", "normal" to "Normal", "chaotic" to "CHAOTIC"), s.intensity()) { set("inten", it) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Profanity", style = MaterialTheme.typography.labelLarge)
                Text("Off uses the clean version of rude lines.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.Switch(checked = s.profanity(), onCheckedChange = { set("prof", it) })
        }
        Text("Head pats so far: ${s.pats()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Choices(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (k, label) ->
            androidx.compose.material3.FilterChip(selected = k == selected, onClick = { onPick(k) }, label = { Text(label) })
        }
    }
}

/** Three looks with a live preview each, plus text size. Tapping applies at once, so you can compare on real screens. */
@Composable
private fun LookPicker() {
    val current = Looks.look
    Section("Look", "Pick the one that feels calm to you. You can switch any time.")
    LookTiles()
    Text(current.blurb, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
    Text("Text size", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp))
    Choices(Looks.textScales.map { (scale, label) -> scale.toString() to label }, Looks.textScale.toString()) { Looks.choose(scale = it.toFloat()) }
}

/** The six looks as live preview tiles; tapping one applies it at once (Settings and SWIGO's tour). */
@Composable
fun LookTiles() {
    val current = Looks.look
    Column {
    (Looks.all + io.github.luffy016.roottoreal.hooks.ownedLooks()).chunked(3).forEach { rowLooks -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        rowLooks.forEach { l ->
            val selected = l == current
            Column(Modifier.weight(1f).fillMaxHeight()
                .border(if (selected) 2.dp else 1.dp, if (selected) l.highlight else Border, ContinuousShape(Radius.Medium))
                .clip(ContinuousShape(Radius.Medium))
                .selectable(selected, role = androidx.compose.ui.semantics.Role.RadioButton) { Looks.choose(l = l) }
                .background(l.bg).padding(8.dp)) {
                // Mini screen: a panel, a highlight bar and a line of text in the look's own colours.
                Column(Modifier.fillMaxWidth().background(l.card, ContinuousShape(Radius.Small)).padding(8.dp)) {
                    Text("Floor 63", color = l.ink, style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).background(l.border, androidx.compose.foundation.shape.RoundedCornerShape(2.dp))) {
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(0.6f).height(4.dp).background(l.highlight, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                    }
                    Text("+120 XP", color = l.highlight, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                }
                Text(l.name, color = l.ink, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Text(if (selected) "In use" else "Tap to try", color = l.muted, style = MaterialTheme.typography.labelMedium)
            }
        }
    } }
    }
}

@Composable
private fun NotifyToggle(title: String, body: String, initial: Boolean, onChange: (Boolean) -> Unit) {
    var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(initial) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = on, onCheckedChange = { on = it; onChange(it) })
    }
}
