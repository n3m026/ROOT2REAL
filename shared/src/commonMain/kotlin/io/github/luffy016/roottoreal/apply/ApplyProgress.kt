@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.Codes
import io.github.luffy016.apply.Profile
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.overall
import io.github.luffy016.roottoreal.ReminderPrefs
import io.github.luffy016.roottoreal.ui.Amber
import io.github.luffy016.roottoreal.ui.AppModePicker
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.Emerald
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.LookTiles
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.Tile

/** Where the applications stand: the overall ring, key numbers, then per university or per requirement. */
internal fun LazyListScope.progressPage(t: Tracker, view: Int, onView: (Int) -> Unit, onUni: (String) -> Unit) {
    val (done, started, todo) = t.overall()
    val total = done + started + todo
    item {
        Tile(Modifier.fillMaxWidth(), radius = Radius.Large) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Donut(listOf(done to Emerald, started to Amber, todo to Border), 124.dp, if (total == 0) "-" else "${done * 100 / total}%")
                Column(Modifier.padding(start = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Legend(Emerald, "Ready", done); Legend(Amber, "In progress", started); Legend(Border, "Not started", todo)
                }
            }
        }
    }
    item {
        val decided = t.unis.count { it.status == "ADMITTED" || it.status == "REJECTED" }
        val admitted = t.unis.count { it.status == "ADMITTED" }
        val submitted = t.unis.count { it.submitted != null || it.status in setOf("SUBMITTED", "INTERVIEW_TEST", "ACTION_NEEDED", "ADMITTED") }
        val fees = t.unis.filter { it.status != "SKIPPED" }.sumOf { it.feeEur ?: 0.0 }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric(Modifier.weight(1f), t.profile.bachelorsCgpa?.let { fmtNum(it) } ?: "-", "Bachelor's CGPA")
            Metric(Modifier.weight(1f), "$submitted / ${t.unis.count { it.status != "SKIPPED" }}", "Submitted")
            Metric(Modifier.weight(1f), if (decided == 0) "-" else "$admitted / $decided", "Admitted")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Metric(Modifier.weight(1f), "€" + fmtNum(fees), "Application fees")
            Metric(Modifier.weight(1f), "${t.docs.count { it.status in Codes.COMPLETE }} / ${t.docs.count { it.status !in Codes.NOT_NEEDED }}", "Shared docs ready")
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            listOf("By university", "By requirement").forEachIndexed { i, name ->
                FilterChip(selected = view == i, onClick = { onView(i) }, label = { Text(name) },
                    leadingIcon = if (view == i) { { Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) } } else null)
            }
        }
    }
    if (view == 0) items(t.unis.filter { it.status != "SKIPPED" }, key = { "p-" + it.id }) { u ->
        val (ready, n) = t.readiness(u.id)
        Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(Radius.Small)).clickable { onUni(u.id) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            UniBadge(u.university, u.id, 36.dp)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(u.university, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Bar(ready, n, color = uniColor(u.id), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
            Text(if (n == 0) "-" else "${ready * 100 / n}%", style = MaterialTheme.typography.labelLarge)
        }
    } else {
        // The same document across universities: how many of them have it ready.
        val rows = t.checklist.filter { c -> t.uni(c.uniId)?.status.let { it != "SKIPPED" && it != "REJECTED" } && c.mandatory == "YES" && t.status(c) !in Codes.NOT_NEEDED }
            .groupBy { c -> if (c.source == "GLOBAL_REUSE") t.doc(c.docId)?.name ?: c.requirement else c.requirement }
            .map { (name, cs) -> Triple(name, cs.count { t.status(it) in Codes.COMPLETE }, cs.size) }
            .sortedWith(compareBy({ it.second == it.third }, { -it.third }))
        items(rows, key = { "r-" + it.first }) { (name, ready, n) ->
            Column(Modifier.padding(vertical = 8.dp)) {
                Row {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$ready / $n", style = MaterialTheme.typography.labelLarge)
                }
                Bar(ready, n, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Legend(c: androidx.compose.ui.graphics.Color, name: String, n: Int) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(c))
    Text("  $name", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.weight(1f, fill = false))
    Text("  $n", style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun Metric(modifier: Modifier, value: String, name: String) = Tile(modifier, radius = Radius.Medium) {
    Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
    Text(name, style = MaterialTheme.typography.labelSmall, color = Muted)
}

private fun fmtNum(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else ((d * 100).toInt() / 100.0).toString()

/** The tracker's own settings: profile, reminders, look, data and what the app shows. No account: it all stays here. */
internal fun LazyListScope.settingsPage(t: Tracker, onImport: () -> Unit, onExport: () -> Unit, onIcs: () -> Unit, onShare: () -> Unit, onTemplate: () -> Unit, onAi: () -> Unit) {
    item { ProfileCard(t.profile) }
    item {
        Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
            var on by remember { mutableStateOf(ReminderPrefs.applyReminders()) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Deadline reminders", style = MaterialTheme.typography.titleSmall)
                    Text("9:00 am: portals, VPD, deadlines and your own events, until each is done. Days before a deadline: ${t.profile.nagCadenceDays.joinToString(", ")}.",
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Switch(checked = on, onCheckedChange = { on = it; ReminderPrefs.setFlag("apply", it); if (it) io.github.luffy016.roottoreal.Env.platform.requestNotificationPermission() })
            }
        }
    }
    item { Heading("Look") }
    item { LookTiles() }
    item { Heading("Your data") }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onImport, Modifier.fillMaxWidth()) { Label("Update from Excel") }
            OutlinedButton(onClick = onAi, Modifier.fillMaxWidth()) { Label("Update from any spreadsheet (with your AI)") }
            TextButton(onClick = onTemplate, Modifier.fillMaxWidth()) { Label("Get the Excel template") }
            OutlinedButton(onClick = onExport, Modifier.fillMaxWidth()) { Label("Export Excel") }
            OutlinedButton(onClick = onIcs, Modifier.fillMaxWidth()) { Label("Add dates to your phone calendar (.ics)") }
            OutlinedButton(onClick = onShare, Modifier.fillMaxWidth()) { Label("Share today's reminders") }
            Text("An Excel update keeps what you changed here: statuses, dates, your events, checklists and profile.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
    item { Heading("What this app shows") }
    item { AppModePicker() }
    item {
        Text("Works offline, with no account and no tracking. Your applications never leave this device.",
            style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun ProfileCard(p: Profile) {
    var editing by remember { mutableStateOf(false) }
    if (editing) ProfileDialog(p) { editing = false }
    Tile(Modifier.fillMaxWidth(), radius = Radius.Large, glow = true, onClick = { editing = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Gold), contentAlignment = Alignment.Center) {
                Text(p.studentName.trim().firstOrNull()?.uppercase() ?: "?", style = MaterialTheme.typography.titleLarge, color = io.github.luffy016.roottoreal.ui.Looks.look.onHighlight)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(p.studentName.ifBlank { "Your academic profile" }, style = MaterialTheme.typography.titleMedium)
                Text(listOf(p.targetIntake, p.targetCountry).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "Intake, grades, English test" },
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = "Edit profile", tint = Muted)
        }
    }
}

@Composable
private fun ProfileDialog(p: Profile, onDone: () -> Unit) {
    var name by remember { mutableStateOf(p.studentName) }
    var intake by remember { mutableStateOf(p.targetIntake) }
    var country by remember { mutableStateOf(p.targetCountry) }
    var start by remember { mutableStateOf(p.semesterStart) }
    var cgpa by remember { mutableStateOf(p.bachelorsCgpa?.toString().orEmpty()) }
    var german by remember { mutableStateOf(p.germanGrade?.toString().orEmpty()) }
    var ielts by remember { mutableStateOf(p.ieltsExamOrScore) }
    var cadence by remember { mutableStateOf(p.nagCadenceDays.joinToString(", ")) }
    var picking by remember { mutableStateOf(false) }
    if (picking) PickDate(start ?: io.github.luffy016.rtr.today(), onDismiss = { picking = false }) { start = it }
    val days = cadence.split(',', ' ').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..90 }.distinct().sortedDescending()
    AlertDialog(onDismissRequest = onDone, title = { Text("Academic profile") },
        confirmButton = { TextButton(onClick = {
            edit { it.withProfile(p.copy(studentName = name.trim(), targetIntake = intake.trim(), targetCountry = country.trim(), semesterStart = start,
                bachelorsCgpa = cgpa.replace(',', '.').toDoubleOrNull(), germanGrade = german.replace(',', '.').toDoubleOrNull(), ieltsExamOrScore = ielts.trim(),
                nagCadenceDays = days.ifEmpty { p.nagCadenceDays })) }
            onDone()
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDone) { Label("Cancel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name (only on this device)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(intake, { intake = it }, label = { Text("Intake") }, placeholder = { Text("WS 2027/28") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(country, { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) { Label(start?.let { "Semester starts ${day(it)}" } ?: "Semester start date") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(cgpa, { cgpa = it }, label = { Text("CGPA") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(german, { german = it }, label = { Text("German grade") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                OutlinedTextField(ielts, { ielts = it }, label = { Text("IELTS score or test date") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cadence, { cadence = it }, label = { Text("Deadline reminders, days before") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text(if (days.isEmpty()) "Numbers 1 to 90, for example 14, 7, 3, 1" else "Reminds ${days.joinToString(", ")} days before, then on the day") })
            }
        })
}
