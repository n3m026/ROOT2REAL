@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.Card
import io.github.luffy016.roottoreal.ui.ContinuousShape
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.Tile
import io.github.luffy016.roottoreal.ui.entrance
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getDrawableResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment

/** How the user placed a piece: moved [dx], [dy] wall units from where it starts, grown [scale] times, turned [rot] degrees more. */
@Serializable
internal data class Move(val dx: Float = 0f, val dy: Float = 0f, val scale: Float = 1f, val rot: Float = 0f)

/** The user's own writing on the wall, first put at ([x], [y]) in wall units. A [quote] is written big. */
@Serializable
internal data class Note(val id: String, val text: String, val quote: Boolean, val x: Float, val y: Float)

/** Parts of the wall the user can take down. */
internal val Sections = listOf("count" to "Countdown", "why" to "My why", "docs" to "Documents", "more" to "More places", "quote" to "Daily quotes")

/** The wall as the user set it up, saved on this device. */
internal object Board {
    private val json = Json { ignoreUnknownKeys = true }
    private val moveMap = MapSerializer(String.serializer(), Move.serializer())
    private val noteList = ListSerializer(Note.serializer())
    private val p get() = store("board")

    var wall by mutableStateOf(Wall.entries.firstOrNull { it.name == p.getString("wall", null) } ?: Wall.Chalkboard); private set
    var hidden by mutableStateOf(p.getStringSet("hidden", null).orEmpty()); private set
    var moves by mutableStateOf(runCatching { json.decodeFromString(moveMap, p.getString("moves", "{}")!!) }.getOrDefault(emptyMap())); private set
    var notes by mutableStateOf(runCatching { json.decodeFromString(noteList, p.getString("notes", "[]")!!) }.getOrDefault(emptyList())); private set
    /** Pieces follow the finger instead of opening things. Not saved: the board always opens as a board. */
    var arranging by mutableStateOf(false)
    var customising by mutableStateOf(false)

    fun move(id: String) = moves[id] ?: Move()
    fun chooseWall(w: Wall) { wall = w; p.edit().putString("wall", w.name).apply() }
    fun show(section: String, on: Boolean) { hidden = if (on) hidden - section else hidden + section; p.edit().putStringSet("hidden", hidden).apply() }

    /** One step of a finger: pan [dx], [dy] wall units, pinch [zoom], twist [turn] degrees. Written down by [save] when the finger lifts. */
    fun nudge(id: String, dx: Float, dy: Float, zoom: Float, turn: Float) {
        val m = move(id)
        moves = moves + (id to m.copy(dx = m.dx + dx, dy = m.dy + dy, scale = (m.scale * zoom).coerceIn(0.4f, 3f), rot = m.rot + turn))
    }
    fun save() = p.edit().putString("moves", json.encodeToString(moveMap, moves)).apply()
    fun resetLayout() { moves = emptyMap(); save() }

    fun putNote(n: Note) = saveNotes(if (notes.any { it.id == n.id }) notes.map { if (it.id == n.id) n else it } else notes + n)
    fun deleteNote(id: String) { moves = moves - "n:$id"; save(); saveNotes(notes.filter { it.id != id }) }
    private fun saveNotes(list: List<Note>) { notes = list; p.edit().putString("notes", json.encodeToString(noteList, list)).apply() }
}

/** What the board widget shows: the lead dream's photo (encoded image), its place and country, the days to the semester start, and the why. */
class BoardCard(val place: String, val country: String, val days: Int?, val why: String, val photo: ByteArray?)

/** The board widget's card, from what's saved on this device. */
suspend fun boardCard(today: LocalDate): BoardCard {
    val t = TrackerStore.load()
    val key = leadKey(t)
    val d = dest(key)
    val photo = if (key.startsWith("o:")) Dream.bytes(key.removePrefix("o:"))
        else d?.let { runCatching { getDrawableResourceBytes(getSystemResourceEnvironment(), it.photo) }.getOrNull() }
    return BoardCard(nameOf(key), d?.country.orEmpty(), t?.profile?.semesterStart?.let { daysBetween(today, it) }, Dream.why, photo)
}

/** Everything about the wall in one sheet: arrange it, write on it, pick what it's made of and what hangs on it. */
@Composable
internal fun CustomiseSheet(onEdit: () -> Unit, onNote: (quote: Boolean) -> Unit) {
    val close = { Board.customising = false }
    ModalBottomSheet(onDismissRequest = close, containerColor = Card) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Customise the board", style = MaterialTheme.typography.titleLarge)
            listOf(Triple(Icons.Filled.OpenWith, "Move and resize", "Drag things around, pinch to resize and turn") to { Board.arranging = true },
                Triple(Icons.Filled.EditNote, "Add a note", "Your own words in chalk, anywhere on the wall") to { onNote(false) },
                Triple(Icons.Filled.FormatQuote, "Add a quote", "Big letters, like the daily quote") to { onNote(true) },
                Triple(Icons.Filled.PhotoLibrary, "Photos, places and why", "Change what's pinned up") to onEdit).forEachIndexed { i, (what, run) ->
                Tile(Modifier.fillMaxWidth().entrance(i), radius = Radius.Medium, onClick = { close(); run() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(what.first, null, tint = Gold)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(what.second, style = MaterialTheme.typography.titleSmall)
                            Text(what.third, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                }
            }
            Text("Wall", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Wall.entries.forEach { w ->
                    FilterChip(Board.wall == w, onClick = { Board.chooseWall(w) }, label = { Text(w.label) },
                        leadingIcon = { Box(Modifier.size(16.dp).clip(CircleShape).background(w.top).border(1.dp, Border, CircleShape)) })
                }
            }
            Text("On the wall", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Sections.forEach { (key, name) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(key !in Board.hidden, onCheckedChange = { Board.show(key, it) })
                }
            }
            if (Env.platform.hasWidget) OutlinedButton(onClick = { Env.platform.pinWidget(board = true) }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Label("Put the board on the home screen")
            }
        }
    }
}

/** Writes a new note or quote on the wall, or changes or rubs out one that's there. */
@Composable
internal fun NoteDialog(n: Note, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(n.text) }
    var quote by remember { mutableStateOf(n.quote) }
    val fresh = Board.notes.none { it.id == n.id }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (!fresh) "Edit" else if (n.quote) "Add a quote" else "Add a note") },
        // A new note goes up mid-screen, maybe over a photo: straight into arranging, to put it where it belongs.
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { Board.putNote(n.copy(text = text.trim(), quote = quote)); if (fresh) Board.arranging = true; onDismiss() }) { Label("Save") } },
        dismissButton = {
            Row {
                if (!fresh) TextButton(onClick = { Board.deleteNote(n.id); onDismiss() }) { Label("Rub out") }
                TextButton(onClick = onDismiss) { Label("Cancel") }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it.take(140) }, Modifier.fillMaxWidth(), placeholder = { Text(if (quote) "Stay hungry" else "Call the embassy on Monday") }, minLines = 2)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Big letters", Modifier.weight(1f))
                    Switch(quote, onCheckedChange = { quote = it })
                }
            }
        })
}

/** Takes the place of the tracker's bar while the wall is being arranged. */
@Composable
internal fun ArrangeBar() {
    val shape = ContinuousShape(32.dp)
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(horizontal = 16.dp, vertical = 8.dp).height(64.dp).clip(shape).background(Card).border(1.dp, Border, shape).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("Drag to move. Two fingers resize and turn.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 2)
        TextButton(onClick = Board::resetLayout) { Label("Reset") }
        Button(onClick = { Board.arranging = false }) { Label("Done") }
    }
}
