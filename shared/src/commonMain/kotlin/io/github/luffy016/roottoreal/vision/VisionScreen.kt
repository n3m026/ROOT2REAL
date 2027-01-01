@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package io.github.luffy016.roottoreal.vision

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.apply.DESTINATIONS
import io.github.luffy016.roottoreal.apply.Dream
import io.github.luffy016.roottoreal.apply.DreamImage
import io.github.luffy016.roottoreal.apply.PickDate
import io.github.luffy016.roottoreal.apply.TrackerStore
import io.github.luffy016.roottoreal.apply.hudFont
import io.github.luffy016.roottoreal.apply.leadKey
import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.ui.AppModePicker
import androidx.compose.ui.backhandler.BackHandler
import io.github.luffy016.roottoreal.ui.Card
import io.github.luffy016.roottoreal.ui.ContinuousShape
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.friendlyDate
import io.github.luffy016.rtr.today
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.compressImage
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getDrawableResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import kotlin.math.absoluteValue

/** One dream on the vision board: what it is, why it matters, the day it should come true, and its photo ("c:DE" bundled, "o:<id>" the user's own). */
@Serializable
internal data class DreamCard(val id: String, val title: String, val why: String = "", val date: LocalDate? = null, val photo: String = "")

/** The vision board's dreams, first one first (it's also the widget's), saved on this device. */
internal object Vision {
    private val json = Json { ignoreUnknownKeys = true }
    private val list = ListSerializer(DreamCard.serializer())
    private val p get() = store("vision")

    var cards by mutableStateOf(p.getString("cards", null)?.let { runCatching { json.decodeFromString(list, it) }.getOrNull() } ?: seed()); private set

    /** Before the user has touched it: the study dream already on the phone (countries, own photos, why, semester start), if there is one. */
    private fun seed(): List<DreamCard> {
        val t = TrackerStore.load()
        if (t == null && Dream.countries == null && Dream.own.isEmpty() && Dream.why.isBlank()) return emptyList()
        val lead = leadKey(t)
        val date = t?.profile?.semesterStart
        val places = Dream.chosen(t).map { DreamCard("c${it.code}", it.country, date = date, photo = "c:${it.code}") } +
            Dream.own.map { DreamCard(it.id, it.caption.ifBlank { "My dream" }, photo = "o:${it.id}") }
        return places.sortedBy { if (it.photo == lead) 0 else 1 }.mapIndexed { i, c -> if (i == 0) c.copy(why = Dream.why) else c }
    }

    fun put(c: DreamCard) = save(if (cards.any { it.id == c.id }) cards.map { if (it.id == c.id) c else it } else cards + c)
    fun toFront(id: String) = save(cards.sortedBy { if (it.id == id) 0 else 1 })
    fun remove(id: String) {
        val gone = cards.firstOrNull { it.id == id } ?: return
        save(cards - gone)
        // The photo file goes too, unless something else still shows it.
        val photo = gone.photo.removePrefix("o:").takeIf { gone.photo.startsWith("o:") } ?: return
        if (cards.none { it.photo == gone.photo } && Dream.own.none { it.id == photo }) Dream.deletePhoto(photo)
    }
    private fun save(l: List<DreamCard>) { cards = l; p.edit().putString("cards", json.encodeToString(list, l)).apply(); Env.platform.refreshWidget() }
}

/** Days from [from] to the dream's date, or null without one. */
internal fun DreamCard.daysLeft(from: LocalDate): Int? = date?.let { daysBetween(from, it) }

/** "214 DAYS TO GO", "1 DAY TO GO", "TODAY", "DONE", or null without a date. */
fun countdown(days: Int?): String? = when {
    days == null -> null
    days > 1 -> "$days DAYS TO GO"
    days == 1 -> "1 DAY TO GO"
    days == 0 -> "TODAY"
    else -> "DONE"
}

/** What the board widget shows: the first dream's title, the days to go, the why and the photo (an encoded image). */
class BoardCard(val title: String, val days: Int?, val why: String, val photo: ByteArray?)

/** The board widget's card, from what's saved on this device; null when the board is empty. */
suspend fun boardCard(): BoardCard? {
    val c = Vision.cards.firstOrNull() ?: return null
    val photo = when {
        c.photo.startsWith("o:") -> Dream.bytes(c.photo.removePrefix("o:"))
        else -> DESTINATIONS.firstOrNull { "c:${it.code}" == c.photo }?.let { runCatching { getDrawableResourceBytes(getSystemResourceEnvironment(), it.photo) }.getOrNull() }
    }
    return BoardCard(c.title, c.daysLeft(today()), c.why, photo)
}

/**
 * The vision board: its own space, one dream per screen. The photo edge to edge, drifting a little as you swipe,
 * the days to go, the dream in big letters and why it matters. Tap a dream to change it; + adds one.
 * [onClose] is null when the vision board is the whole app.
 */
@Composable
fun VisionScreen(modifier: Modifier, onClose: (() -> Unit)?) {
    val cards = Vision.cards
    var editing by remember { mutableStateOf<DreamCard?>(null) }
    var menu by remember { mutableStateOf(false) }
    var modes by remember { mutableStateOf(false) }
    val pager = rememberPagerState { cards.size }
    val today = today()
    // Show what was just saved, once the pager has the new list (it otherwise stays on the dream it was showing).
    var show by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(show, cards) { show?.let { id -> cards.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { pager.scrollToPage(it); show = null } } }
    if (onClose != null) BackHandler(onBack = onClose)
    editing?.let { c ->
        EditDream(c, onDismiss = { editing = null }) { saved, first ->
            Vision.put(saved)
            if (first) Vision.toFront(saved.id)
            show = saved.id
        }
    }
    if (modes) AlertDialog(onDismissRequest = { modes = false }, confirmButton = { TextButton(onClick = { modes = false }) { Label("Done") } },
        title = { Text("What's the app for?") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { AppModePicker() } })
    fun new() { editing = DreamCard("d" + io.github.luffy016.roottoreal.nowMs(), "") }

    // Touches stop here: this sits on top of the roadmap or the tracker.
    Box(modifier.background(Color.Black).pointerInput(Unit) {}) {
        if (cards.isEmpty()) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("YOUR VISION BOARD", style = hud(28f), color = Color.White)
            Text("One dream per screen: a photo, why it matters, and the days to go.", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyLarge)
            Button(onClick = ::new, Modifier.padding(top = 8.dp)) { Label("Add a dream") }
        }
        else HorizontalPager(pager, Modifier.fillMaxSize(), key = { cards.getOrNull(it)?.id ?: it }) { i ->
            val c = cards.getOrNull(i) ?: return@HorizontalPager
            val shift = pager.currentPage - i + pager.currentPageOffsetFraction
            DreamPage(c, today, shift, Modifier.clickable(onClickLabel = "Change this dream") { editing = c })
        }

        // Page dots.
        if (cards.size > 1) Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cards.indices.forEach { i ->
                val on = i == pager.currentPage
                Box(Modifier.size(if (on) 18.dp else 6.dp, 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.95f else 0.4f)))
            }
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = ::new) { Icon(Icons.Filled.Add, contentDescription = "Add a dream", tint = Color.White) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Color.White) }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    cards.getOrNull(pager.currentPage)?.let { c -> DropdownMenuItem(text = { Text("Change this dream") }, onClick = { menu = false; editing = c }) }
                    if (Env.platform.hasWidget) DropdownMenuItem(text = { Text("Put on the home screen") }, onClick = { menu = false; Env.platform.pinWidget(io.github.luffy016.roottoreal.Platform.Widget.Board) })
                    DropdownMenuItem(text = { Text("What's the app for?") }, onClick = { menu = false; modes = true })
                }
            }
        }
    }
}

/** One dream, full screen. [shift]: how far the page is from the middle (-1 to 1), for the photo's drift. */
@Composable
private fun DreamPage(c: DreamCard, today: LocalDate, shift: Float, modifier: Modifier) = Box(modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().graphicsLayer {
        // The photo lags behind the swipe and settles in slightly zoomed out.
        translationX = shift * size.width * 0.35f
        val z = 1.12f - 0.06f * (1f - shift.absoluteValue.coerceAtMost(1f)); scaleX = z; scaleY = z
    }) {
        if (c.photo.isBlank()) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2333), Color(0xFF05070C)))))
        else DreamImage(c.photo, Modifier.fillMaxSize())
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.18f to Color.Transparent, 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.88f))))
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 48.dp)) {
        val days = c.daysLeft(today)
        if (days != null && days > 0) {
            Text("$days", style = hud(72f), color = Gold)
            Text(if (days == 1) "DAY TO GO" else "DAYS TO GO", style = hud(14f, 500).copy(letterSpacing = 4.sp), color = Color.White.copy(alpha = 0.8f))
        } else countdown(days)?.let { Text(it, style = hud(20f), color = Gold) }
        Text(c.title.uppercase(), style = hud(40f), color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp))
        if (c.why.isNotBlank()) Text("“${c.why}”", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 4,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
        c.date?.let { Text(friendlyDate(it), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(top = 12.dp)) }
    }
}

@Composable
private fun hud(size: Float, weight: Int = 700) = TextStyle(fontFamily = FontFamily(hudFont(weight)), fontSize = size.sp, lineHeight = (size * 1.05f).sp,
    shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 12f))

/** Adds or changes a dream: its photo (from the phone, or one of the places that come with the app), words, date. [onSave] also says "show it first". */
@Composable
private fun EditDream(c: DreamCard, onDismiss: () -> Unit, onSave: (DreamCard, Boolean) -> Unit) {
    var title by remember { mutableStateOf(c.title) }
    var why by remember { mutableStateOf(c.why) }
    var date by remember { mutableStateOf(c.date) }
    var photo by remember { mutableStateOf(c.photo) }
    var dating by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val fresh = Vision.cards.none { it.id == c.id }
    val picker = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        file ?: return@rememberFilePickerLauncher
        scope.launch {
            busy = true
            // Phone photos are huge: shrink to at most 1600 px before keeping them.
            runCatching { FileKit.compressImage(file.readBytes(), quality = 82, maxWidth = 1600, maxHeight = 1600) }.getOrNull()?.let { photo = "o:" + Dream.savePhoto(it) }
            busy = false
        }
    }
    if (dating) PickDate(date ?: today(), onDismiss = { dating = false }) { date = it }
    fun save(first: Boolean) { onSave(c.copy(title = title.trim(), why = why.trim(), date = date, photo = photo), first); onDismiss() }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Card) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (fresh) "Add a dream" else "Change this dream", style = MaterialTheme.typography.titleLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Box(Modifier.width(72.dp).aspectRatio(0.75f).clip(ContinuousShape(Radius.Small)).background(Gold.copy(alpha = 0.14f))
                        .clickable(onClickLabel = "Choose a photo from the phone") { if (!busy) picker.launch() }, contentAlignment = Alignment.Center) {
                        if (photo.startsWith("o:")) DreamImage(photo, Modifier.fillMaxSize())
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = if (busy) "Adding the photo" else "My own photo", tint = if (photo.startsWith("o:")) Color.White else Gold)
                    }
                }
                items(DESTINATIONS, key = { it.code }) { d ->
                    val key = "c:${d.code}"
                    val shape = ContinuousShape(Radius.Small)
                    Box(Modifier.width(72.dp).aspectRatio(0.75f).clip(shape).then(if (photo == key) Modifier.border(3.dp, Gold, shape) else Modifier)
                        .clickable(onClickLabel = "Use the photo of ${d.country}") { photo = key; if (title.isBlank()) title = d.country }) {
                        DreamImage(key, Modifier.fillMaxSize(), thumb = true)
                    }
                }
            }
            OutlinedTextField(title, { title = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("The dream") }, placeholder = { Text("Study in Germany") }, singleLine = true)
            OutlinedTextField(why, { why = it.take(200) }, Modifier.fillMaxWidth(), label = { Text("Why it matters") }, placeholder = { Text("For the days it gets hard") }, minLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { dating = true }, Modifier.weight(1f)) { Label(date?.let { "By ${friendlyDate(it)}" } ?: "Set a date to count down to") }
                if (date != null) TextButton(onClick = { date = null }) { Label("No date") }
            }
            Text("The first dream is also the one on the home-screen widget.", style = MaterialTheme.typography.bodySmall, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!fresh) TextButton(onClick = { Vision.remove(c.id); onDismiss() }) { Label("Delete") }
                Spacer(Modifier.weight(1f))
                if (Vision.cards.firstOrNull()?.id != c.id) TextButton(enabled = title.isNotBlank(), onClick = { save(true) }) { Label("Save, show first") }
                Button(enabled = title.isNotBlank(), onClick = { save(false) }) { Label("Save") }
            }
        }
    }
}
