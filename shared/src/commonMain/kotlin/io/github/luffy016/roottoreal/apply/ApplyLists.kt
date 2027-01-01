package io.github.luffy016.roottoreal.apply

import io.github.luffy016.roottoreal.ui.shake
import io.github.luffy016.roottoreal.ui.ContinuousShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.Codes
import io.github.luffy016.apply.CustomEvent
import io.github.luffy016.apply.Doc
import io.github.luffy016.apply.ListItem
import io.github.luffy016.apply.MyList
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.expiryWarnings
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Ink
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.Tile

/** Every checklist in one place: the shared documents, each university's list and the user's own. */
internal fun LazyListScope.checklists(t: Tracker, view: Int, onView: (Int) -> Unit, onDocs: () -> Unit, onUni: (String) -> Unit, onList: (String) -> Unit, onNew: () -> Unit) {
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "By university", "My lists").forEachIndexed { i, name ->
                FilterChip(selected = view == i, onClick = { onView(i) }, label = { Text(name) },
                    leadingIcon = if (view == i) { { Icon(Icons.Filled.Check, null, Modifier.size(16.dp)) } } else null)
            }
        }
    }
    if (view != 1 && t.docs.isNotEmpty()) item {
        val ready = t.docs.count { it.status in Codes.COMPLETE }; val total = t.docs.count { it.status !in Codes.NOT_NEEDED }
        BucketCard(Icons.Filled.Description, null, "Shared documents", "Used by every university that needs them", ready, total, io.github.luffy016.roottoreal.ui.Gold, onDocs)
    }
    if (view != 2) items(t.unis.filter { it.status != "SKIPPED" }, key = { "b-" + it.id }) { u ->
        val (ready, total) = t.readiness(u.id)
        BucketCard(null, u.id to u.university, u.university, u.program, ready, total, uniColor(u.id)) { onUni(u.id) }
    }
    if (view != 1) items(t.lists, key = { "l-" + it.id }) { l ->
        BucketCard(Icons.Filled.Checklist, null, l.title, if (l.items.isEmpty()) "Empty" else "${l.items.size - l.done} to do", l.done, l.items.size, customColor(l.color)) { onList(l.id) }
    }
    if (view != 1) item {
        OutlinedButton(onClick = onNew, Modifier.fillMaxWidth().padding(top = 4.dp)) { Icon(Icons.Filled.Add, null); Label(" New checklist") }
    }
}

@Composable
private fun BucketCard(icon: ImageVector?, uni: Pair<String, String>?, title: String, sub: String, done: Int, total: Int, color: Color, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), radius = Radius.Medium, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (uni != null) UniBadge(uni.second, uni.first)
            else Box(Modifier.size(48.dp).clip(RoundedCornerShape(Radius.Small)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(icon!!, null, tint = color)
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("$done / $total", style = MaterialTheme.typography.labelLarge)
        }
        Bar(done, total, color = color, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

/** The shared documents: done above, still to do below, with a tick for each and the full status in its menu. */
internal fun LazyListScope.docsPage(t: Tracker) {
    val counted = t.docs.filter { it.status !in Codes.NOT_NEEDED }
    val ready = counted.count { it.status in Codes.COMPLETE }
    item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bar(ready, counted.size, modifier = Modifier.weight(1f))
            Text("  $ready / ${counted.size}", style = MaterialTheme.typography.titleSmall)
        }
    }
    item { VaultNote(t) }
    val warnings = t.expiryWarnings()
    if (warnings.isNotEmpty()) item {
        Tile(Modifier.fillMaxWidth(), accent = Crimson, radius = Radius.Medium) {
            Text("Expires too early", style = MaterialTheme.typography.titleSmall, color = Crimson)
            warnings.forEach { w -> Text("${w.doc.name}: ${w.doc.expiry?.let(::day)}; needs to last until ${day(w.needed)}.", style = MaterialTheme.typography.bodySmall) }
        }
    }
    val groups = t.docs.groupBy { when (it.status) { in Codes.COMPLETE -> 0; in Codes.NOT_NEEDED -> 2; else -> 1 } }
    listOf(0 to "Completed", 1 to "Pending", 2 to "Not needed").forEach { (g, name) ->
        val docs = groups[g].orEmpty()
        if (docs.isNotEmpty()) {
            item { Heading(name) }
            items(docs, key = { "doc-" + it.id }) { d -> DocRow(t, d) }
        }
    }
    if (t.docs.isEmpty()) item { Text("No shared documents yet. They come from the workbook's 2_Global_Docs_Bucket sheet.", color = Muted) }
}

@Composable
private fun DocRow(t: Tracker, d: Doc) {
    val done = d.status in Codes.COMPLETE
    Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TickCircle(done, d.name) { edit { it.withDocStatus(d.id, if (done) "IN_PROGRESS" else "READY") } }
        Column(Modifier.weight(1f)) {
            Text(d.name, style = MaterialTheme.typography.bodyMedium, color = if (d.status in Codes.NOT_NEEDED) Muted else Ink)
            val used = t.usedBy(d.id)
            Text(listOfNotNull(if (used > 0) "$used ${if (used == 1) "university" else "universities"}" else null, d.expiry?.let { "expires ${day(it)}" },
                d.notes.ifBlank { null }).joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        AttachButton("doc:${d.id}", d.name)
        StatusPicker(d.status, Codes.DOC) { s -> edit { it.withDocStatus(d.id, s) } }
    }
    VaultFiles("doc:${d.id}")
    }
}

/** One of the user's own checklists. */
internal fun LazyListScope.listPage(l: MyList, onDeleted: () -> Unit) {
    item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bar(l.done, l.items.size, color = customColor(l.color), modifier = Modifier.weight(1f))
            Text("  ${l.done} / ${l.items.size}", style = MaterialTheme.typography.titleSmall)
        }
    }
    items(l.items, key = { "it-" + it.id }) { i ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            TickCircle(i.done, i.text) { edit { it.withItems(l.id) { xs -> xs.map { x -> if (x.id == i.id) x.copy(done = !x.done) else x } } } }
            Text(i.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if (i.done) Muted else Ink,
                textDecoration = if (i.done) TextDecoration.LineThrough else null)
            val undo = LocalUndo.current
            IconButton(onClick = { undo("Removed \"${i.text}\"") { it.withItems(l.id) { xs -> xs.filter { x -> x.id != i.id } } } }) {
                Icon(Icons.Filled.Close, contentDescription = "Remove ${i.text}", tint = Muted)
            }
        }
    }
    item { AddItem(l) }
    item { ListActions(l, onDeleted) }
}

@Composable
private fun AddItem(l: MyList) {
    var text by remember(l.id) { mutableStateOf("") }
    fun add() {
        if (text.isBlank()) return
        val item = text.trim()
        edit { it.withItems(l.id) { xs -> xs + ListItem("I" + ((xs.mapNotNull { x -> x.id.removePrefix("I").toIntOrNull() }.maxOrNull() ?: 0) + 1), item) } }
        text = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Add an item") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
        IconButton(onClick = ::add, enabled = text.isNotBlank()) { Icon(Icons.Filled.Add, contentDescription = "Add item") }
    }
}

@Composable
private fun ListActions(l: MyList, onDeleted: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val undo = LocalUndo.current
    if (editing) ListDialog(l) { editing = false }
    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { editing = true }, Modifier.weight(1f)) { Label("Rename") }
        TextButton(onClick = { onDeleted(); undo("Deleted \"${l.title}\"") { it.withoutList(l.id) } }, Modifier.weight(1f)) { Label("Delete checklist", color = Crimson) }
    }
}

/** Name and colour of a checklist, new or existing. */
@Composable
internal fun ListDialog(start: MyList, onDone: (MyList?) -> Unit) {
    var title by remember { mutableStateOf(start.title) }
    var color by remember { mutableStateOf(start.color) }
    var tried by remember { mutableStateOf(0) }
    AlertDialog(onDismissRequest = { onDone(null) }, title = { Text(if (start.title.isEmpty()) "New checklist" else "Checklist") },
        confirmButton = { TextButton(onClick = {
            if (title.isBlank()) { tried++; return@TextButton }
            val l = start.copy(title = title.trim(), color = color)
            edit { it.withList(l) }; onDone(l)
        }) { Label("Save") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Label("Cancel") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Name, e.g. Visa and funds") }, singleLine = true, isError = tried > 0 && title.isBlank(),
                    modifier = Modifier.fillMaxWidth().shake(tried))
                Row(Modifier.fillMaxWidth()) {
                    CustomEvent.COLORS.forEach { name ->
                        // 32dp dot, the whole column around it is the 48dp-tall touch target
                        Box(Modifier.weight(1f).height(48.dp).clip(ContinuousShape(Radius.Small)).clickable { color = name }
                            .semantics { contentDescription = "$name${if (color == name) ", chosen" else ""}" }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(32.dp).clip(CircleShape).background(customColor(name)).then(if (color == name) Modifier.border(3.dp, Ink, CircleShape) else Modifier))
                        }
                    }
                }
            }
        })
}

/** Changes a checklist's items from the newest saved state, so two quick taps can't undo each other. */
private fun Tracker.withItems(listId: String, f: (List<ListItem>) -> List<ListItem>): Tracker =
    lists.firstOrNull { it.id == listId }?.let { withList(it.copy(items = f(it.items))) } ?: this
