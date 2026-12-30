@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.luffy016.roottoreal.apply

import io.github.luffy016.roottoreal.ui.shake
import io.github.luffy016.roottoreal.ui.ContinuousShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.CustomEvent
import io.github.luffy016.apply.Event
import io.github.luffy016.apply.EventState
import io.github.luffy016.apply.EventType
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.dateOf
import io.github.luffy016.apply.events
import io.github.luffy016.apply.plusDays
import io.github.luffy016.apply.withDate
import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.ui.Amber
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Ember
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Ink
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.Tile
import io.github.luffy016.roottoreal.ui.friendlyDate
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

/** Short names for the type filters. */
private val FILTERS = listOf(EventType.HARD_DEADLINE to "Deadlines", EventType.PORTAL_OPEN to "Portals", EventType.TARGET_APPLY to "Targets",
    EventType.VPD_ORDER to "VPD", EventType.ACTION_DUE to "Fixes", EventType.CUSTOM to "Mine")

/** Colour of an event: the user's pick for their own, a fixed one per type for the university dates. */
internal fun eventColor(e: Event): Color = e.custom?.let { customColor(it.color) } ?: when (e.type) {
    EventType.HARD_DEADLINE, EventType.ACTION_DUE -> Crimson; EventType.PORTAL_OPEN -> Gold; EventType.TARGET_APPLY -> Amber
    EventType.VPD_ORDER -> Ember; EventType.CUSTOM -> Gold
}

internal fun customColor(name: String) = when (name) {
    "green" -> Color(0xFF2E9E6A); "orange" -> Color(0xFFE08A2E); "red" -> Color(0xFFD9534F)
    "purple" -> Color(0xFF8E6BD1); "teal" -> Color(0xFF26A69A); else -> Color(0xFF4A86D9)
}

private const val DAY_MS = 86_400_000L

/** A month grid (Monday first), the chosen day's agenda and the rest of the month, with type filters kept between visits. */
@Composable
internal fun CalendarSection(t: Tracker, today: LocalDate, onOpenUni: (String) -> Unit, onEdit: (CustomEvent) -> Unit) {
    val prefs = remember { store("apply") }
    var hidden by remember { mutableStateOf(prefs.getStringSet("hidden", emptySet()).orEmpty()) }
    var month by rememberSaveable { mutableStateOf(today.year * 12 + today.month.number - 1) }
    var selected by rememberSaveable { mutableStateOf(today.toEpochDays()) }
    var moving by remember { mutableStateOf<Event?>(null) }
    val first = LocalDate(month / 12, month % 12 + 1, 1)
    val sel = LocalDate.fromEpochDays(selected)
    val events = t.events(today).filter { it.type.name !in hidden }
    val byDay = events.groupBy { it.date }
    fun go(delta: Int) { month += delta; selected = LocalDate(month / 12, month % 12 + 1, 1).let { if (it.year == today.year && it.month == today.month) today else it }.toEpochDays() }

    moving?.let { e -> PickDate(e.date, onDismiss = { moving = null }) { d -> e.uni?.let { u -> edit { it.withUniDates(u.id) { x -> x.withDate(e.type, d) } } } } }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile(Modifier.fillMaxWidth().pointerInput(Unit) {
            var dx = 0f
            detectHorizontalDragGestures(onDragEnd = { if (dx > 120) go(-1) else if (dx < -120) go(1); dx = 0f }) { _, d -> dx += d }
        }, radius = Radius.Large) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { go(-1) }) { Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month") }
                Text("${monthName(first)} ${first.year}", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                IconButton(onClick = { go(1) }) { Icon(Icons.Filled.ChevronRight, contentDescription = "Next month") }
            }
            if (sel != today || first.month != today.month || first.year != today.year)
                TextButton(onClick = { month = today.year * 12 + today.month.number - 1; selected = today.toEpochDays() }, Modifier.align(Alignment.CenterHorizontally)) { Label("Back to today") }
            Row(Modifier.padding(top = 4.dp)) {
                listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Muted, textAlign = TextAlign.Center) }
            }
            val start = first.minus(first.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
            val weeks = ((first.dayOfWeek.isoDayNumber - 1) + daysIn(first) + 6) / 7
            repeat(weeks) { w ->
                Row {
                    repeat(7) { i ->
                        val d = start.plusDays(w * 7 + i)
                        DayCell(d, inMonth = d.month == first.month, isToday = d == today, isSelected = d == sel, dots = byDay[d].orEmpty(), Modifier.weight(1f)) { selected = d.toEpochDays() }
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FILTERS.forEach { (type, name) ->
                FilterChip(selected = type.name !in hidden, label = { Text(name) }, leadingIcon = checkIf(type.name !in hidden), onClick = {
                    hidden = if (type.name in hidden) hidden - type.name else hidden + type.name
                    prefs.edit().putStringSet("hidden", hidden).apply()
                })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (sel == today) "Today · ${friendlyDate(sel)}" else day(sel), style = MaterialTheme.typography.titleMedium, color = Gold, modifier = Modifier.weight(1f))
            TextButton(onClick = { onEdit(CustomEvent(t.newCustomId(), "", sel)) }) { Icon(Icons.Filled.Add, null); Label(" Add event") }
        }
        val dayEvents = byDay[sel].orEmpty()
        if (dayEvents.isEmpty()) Text("Nothing on this day. Tap Add event to plan something: a mock interview, a document pickup, a call.", style = MaterialTheme.typography.bodySmall, color = Muted)
        dayEvents.forEach { e -> CalendarRow(e, today, onOpenUni, onEdit, onMove = { moving = e }) }
        val later = events.filter { it.date > sel && it.date.month == first.month && it.date.year == first.year }
        if (later.isNotEmpty()) {
            Text("Later in ${monthName(first)}", style = MaterialTheme.typography.titleSmall, color = Muted, modifier = Modifier.padding(top = 8.dp))
            later.forEach { e -> CalendarRow(e, today, onOpenUni, onEdit, onMove = { moving = e }) }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, inMonth: Boolean, isToday: Boolean, isSelected: Boolean, dots: List<Event>, modifier: Modifier, onClick: () -> Unit) {
    val ink = when { isSelected -> MaterialTheme.colorScheme.onPrimary; !inMonth -> Muted.copy(alpha = 0.5f); else -> Ink }
    Column(modifier.aspectRatio(0.9f).padding(2.dp).clip(RoundedCornerShape(Radius.Small))
        .background(if (isSelected) Gold else Color.Transparent)
        .then(if (isToday && !isSelected) Modifier.border(1.5.dp, Gold, RoundedCornerShape(Radius.Small)) else Modifier)
        .clickable(onClick = onClick)
        .semantics { contentDescription = friendlyDate(d) + if (dots.isEmpty()) "" else ", ${dots.size} ${if (dots.size == 1) "event" else "events"}" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(d.day.toString(), style = MaterialTheme.typography.bodyMedium, color = ink, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
        Row(Modifier.height(8.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            dots.take(3).forEach { e ->
                Box(Modifier.size(4.dp).background(if (isSelected) ink else eventColor(e).copy(alpha = if (e.state == EventState.DONE) 0.35f else 1f), CircleShape))
            }
        }
    }
}

@Composable
private fun CalendarRow(e: Event, today: LocalDate, onOpenUni: (String) -> Unit, onEdit: (CustomEvent) -> Unit, onMove: () -> Unit) {
    val c = e.custom
    val done = e.state == EventState.DONE
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Small)).clickable { if (c != null) onEdit(c) else e.uni?.let { onOpenUni(it.id) } }
        .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(40.dp).background(eventColor(e).copy(alpha = if (done) 0.35f else 1f), RoundedCornerShape(2.dp)))
        if (c != null) Checkbox(checked = c.done, onCheckedChange = { v -> edit { tr -> tr.custom.firstOrNull { it.id == c.id }?.let { tr.withCustom(it.copy(done = v)) } ?: tr } })
        Column(Modifier.weight(1f).padding(start = if (c != null) 0.dp else 12.dp)) {
            Text(if (c != null) c.title else "${e.type.label}: ${e.uni?.university.orEmpty()}", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textDecoration = if (done && c != null) TextDecoration.LineThrough else null, color = if (done) Muted else Ink)
            Text(relative(e, today) + (if (c != null && c.uniId != null) " · ${e.uni?.university.orEmpty()}" else ""), style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (c == null && e.uni != null) IconButton(onClick = onMove) { Icon(Icons.Filled.EditCalendar, contentDescription = "Change this date") }
    }
}

/** Add or change one of the user's own events. */
@Composable
internal fun EventEditor(t: Tracker, start: CustomEvent, onDone: () -> Unit) {
    val isNew = t.custom.none { it.id == start.id }
    val undo = LocalUndo.current
    var e by remember(start.id) { mutableStateOf(start) }
    var picking by remember { mutableStateOf(false) }
    var uniMenu by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(0) }
    if (picking) PickDate(e.date, onDismiss = { picking = false }) { e = e.copy(date = it) }
    AlertDialog(onDismissRequest = onDone, title = { Text(if (isNew) "New event" else "Edit event") },
        confirmButton = { TextButton(onClick = { if (e.title.isBlank()) tried++ else { edit { it.withCustom(e.copy(title = e.title.trim())) }; onDone() } }) { Label("Save") } },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = { undo("Deleted \"${start.title}\"") { it.withoutCustom(e.id) }; onDone() }) { Label("Delete", color = Crimson) }
                TextButton(onClick = onDone) { Label("Cancel") }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(e.title, { e = e.copy(title = it) }, label = { Text("What") }, singleLine = true, isError = tried > 0 && e.title.isBlank(),
                    modifier = Modifier.fillMaxWidth().shake(tried))
                OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) { Label("On ${day(e.date)}") }
                Box {
                    OutlinedButton(onClick = { uniMenu = true }, Modifier.fillMaxWidth()) {
                        Text(e.uniId?.let { t.uni(it)?.university } ?: "Not linked to a university", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = uniMenu, onDismissRequest = { uniMenu = false }) {
                        DropdownMenuItem(text = { Text("Not linked to a university") }, onClick = { e = e.copy(uniId = null); uniMenu = false })
                        t.unis.forEach { u -> DropdownMenuItem(text = { Text(u.university) }, onClick = { e = e.copy(uniId = u.id); uniMenu = false }) }
                    }
                }
                Text("Colour", style = MaterialTheme.typography.labelMedium, color = Muted)
                Row(Modifier.fillMaxWidth()) {
                    CustomEvent.COLORS.forEach { name ->
                        // 32dp dot, the whole column around it is the 48dp-tall touch target
                        Box(Modifier.weight(1f).height(48.dp).clip(ContinuousShape(Radius.Small)).clickable { e = e.copy(color = name) }
                            .semantics { contentDescription = "$name${if (e.color == name) ", chosen" else ""}" }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(32.dp).clip(CircleShape).background(customColor(name)).then(if (e.color == name) Modifier.border(3.dp, Ink, CircleShape) else Modifier))
                        }
                    }
                }
                Text("Remind me", style = MaterialTheme.typography.labelMedium, color = Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "On the day", 1 to "1 day before", 3 to "3 days", 7 to "1 week", 14 to "2 weeks").forEach { (n, name) ->
                        FilterChip(selected = n in e.remindDaysBefore, label = { Text(name) }, leadingIcon = checkIf(n in e.remindDaysBefore), onClick = {
                            e = e.copy(remindDaysBefore = (if (n in e.remindDaysBefore) e.remindDaysBefore - n else e.remindDaysBefore + n).sortedDescending())
                        })
                    }
                }
                OutlinedTextField(e.notes, { e = e.copy(notes = it) }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                if (!isNew) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = e.done, onCheckedChange = { e = e.copy(done = it) }); Text("Done")
                }
            }
        })
}

/** The platform date picker; dates travel as UTC midnight, so no time zone can shift the day. */
@Composable
internal fun PickDate(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDays() * DAY_MS)
    DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onPick(LocalDate.fromEpochDays(it / DAY_MS)) }; onDismiss() }) { Label("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Label("Cancel") } }) { DatePicker(state) }
}

/** A university date row in the detail screen; tap to change it (kept when the Excel is imported again). */
@Composable
internal fun EditableDate(name: String, u: io.github.luffy016.apply.Uni, type: EventType, suffix: String = "") {
    var picking by remember { mutableStateOf(false) }
    val d = u.dateOf(type)
    if (picking) PickDate(d ?: u.hardDeadline, onDismiss = { picking = false }) { v -> edit { it.withUniDates(u.id) { x -> x.withDate(type, v) } } }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Small)).clickable { picking = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
        Text(d?.let { day(it) + suffix } ?: "Add date", style = MaterialTheme.typography.bodySmall, color = if (d == null) Gold else Ink)
        Icon(Icons.Filled.EditCalendar, contentDescription = "Change $name", tint = Muted, modifier = Modifier.padding(start = 8.dp).size(16.dp))
    }
}

/** Selected chips get a tick: in some looks the selected fill matches the dialog behind it. */
internal fun checkIf(on: Boolean): (@Composable () -> Unit)? = if (on) { { Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) } } else null

/** The calendar row's title already names the type and the day sits above it: only how far away it is. */
private fun relative(e: Event, today: LocalDate): String {
    val d = io.github.luffy016.apply.daysBetween(today, e.date)
    return when { d == 0 -> "Today"; d > 0 -> "In $d ${if (d == 1) "day" else "days"}"; else -> "${-d} days ago" } +
        if (e.state == EventState.OVERDUE_MISSED) (if (e.type == EventType.CUSTOM) " · tick it when done" else " · update the status") else ""
}

internal fun monthName(d: LocalDate) = d.month.name.lowercase().replaceFirstChar { it.uppercase() }
private fun daysIn(first: LocalDate) = (first.plus(1, DateTimeUnit.MONTH).toEpochDays() - first.toEpochDays()).toInt()
