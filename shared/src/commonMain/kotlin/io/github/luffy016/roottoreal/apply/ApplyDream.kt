@file:OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.ui.Card
import io.github.luffy016.roottoreal.ui.ContinuousShape
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Numeral
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.Tile
import io.github.luffy016.roottoreal.ui.Tilt
import io.github.luffy016.roottoreal.ui.fullBleed
import io.github.luffy016.roottoreal.ui.glass
import io.github.luffy016.roottoreal.ui.rememberReducedMotion
import io.github.luffy016.roottoreal.ui.tilt
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.compressImage
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.painterResource

@Serializable
internal data class OwnPhoto(val id: String, val caption: String = "")

/**
 * The dream board's own state: the countries on it, which picture leads, the user's "why", and their own photos.
 * Kept in the "dream" store; the user's photos are files in the app's private folder (shrunk on the way in).
 */
internal object Dream {
    private val json = Json { ignoreUnknownKeys = true }
    private val p get() = store("dream")
    private val dir get() = Env.platform.dataDir.toPath() / "dream"

    var countries by mutableStateOf(p.getString("countries", null)?.split(',')?.filter { c -> DESTINATIONS.any { it.code == c } })
        private set
    /** "c:DE" for a country, "o:<id>" for one of the user's photos; null = the first country. */
    var lead by mutableStateOf(p.getString("lead", null)); private set
    var why by mutableStateOf(p.getString("why", "").orEmpty()); private set
    var own by mutableStateOf(runCatching { json.decodeFromString(ListSerializer(OwnPhoto.serializer()), p.getString("own", "[]")!!) }.getOrDefault(emptyList()))
        private set

    /** Countries on the board; before the user picks, the one from their profile (or Germany). */
    fun chosen(t: Tracker?): List<Destination> = (countries ?: listOfNotNull(DESTINATIONS.firstOrNull { it.country.equals(t?.profile?.targetCountry, true) }?.code)
        .ifEmpty { listOf("DE") }).mapNotNull { c -> DESTINATIONS.firstOrNull { it.code == c } }

    fun chooseCountries(codes: List<String>) { countries = codes; p.edit().putString("countries", codes.joinToString(",")).apply() }
    fun chooseLead(key: String) { lead = key; p.edit().putString("lead", key).apply() }
    fun chooseWhy(text: String) { why = text.trim(); p.edit().putString("why", why).apply() }
    private fun saveOwn(list: List<OwnPhoto>) { own = list; p.edit().putString("own", json.encodeToString(ListSerializer(OwnPhoto.serializer()), list)).apply() }

    /** Saves a picture (already shrunk) and puts it on the board; returns its id. */
    fun addPhoto(bytes: ByteArray, caption: String): String {
        val id = "p" + io.github.luffy016.roottoreal.nowMs()
        FileSystem.SYSTEM.createDirectories(dir)
        FileSystem.SYSTEM.write(dir / "$id.jpg") { write(bytes) }
        saveOwn(own + OwnPhoto(id, caption.trim()))
        return id
    }
    /** Takes a picture off the board; its file stays until [forget], so Undo can bring it back. */
    fun removePhoto(ph: OwnPhoto) { saveOwn(own - ph); if (lead == "o:${ph.id}") chooseLead("") }
    fun restorePhoto(ph: OwnPhoto) { if (own.none { it.id == ph.id }) saveOwn(own + ph) }
    /** Files of pictures no longer on the board (after the undo window) are deleted. */
    fun forget(ph: OwnPhoto) { if (own.none { it.id == ph.id }) runCatching { FileSystem.SYSTEM.delete(dir / "${ph.id}.jpg") } }
    fun bytes(id: String): ByteArray? = runCatching { FileSystem.SYSTEM.read(dir / "$id.jpg") { readByteArray() } }.getOrNull()
}

/** A saved photo, decoded off the main thread; null while it loads (or if the file is gone). */
@Composable
private fun ownBitmap(id: String): ImageBitmap? = produceState<ImageBitmap?>(null, id) {
    value = withContext(Dispatchers.Default) { Dream.bytes(id)?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
}.value

/** One picture: a bundled country photo or the user's own, cropped to fill. */
@Composable
private fun DreamImage(key: String, modifier: Modifier) {
    if (key.startsWith("o:")) ownBitmap(key.removePrefix("o:"))?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
        ?: Box(modifier.background(Card))
    else DESTINATIONS.firstOrNull { it.code == key.removePrefix("c:") }?.let { Image(painterResource(it.photo), null, modifier, alignment = androidx.compose.ui.BiasAlignment(it.focus, 0f), contentScale = ContentScale.Crop) }
}

private fun leadKey(t: Tracker?): String = Dream.lead?.takeIf { k ->
    k.startsWith("c:") && Dream.chosen(t).any { "c:${it.code}" == k } || k.startsWith("o:") && Dream.own.any { "o:${it.id}" == k }
} ?: "c:${Dream.chosen(t).first().code}"

/** "274 days to go" until the semester starts, if the profile has the date. */
private fun countdown(t: Tracker?, today: LocalDate): String? = t?.profile?.semesterStart?.let { d ->
    val n = daysBetween(today, d)
    when { n > 1 -> "$n days to go"; n == 1 -> "Tomorrow"; n == 0 -> "Today"; else -> "You made it" }
}

/** Home: a strip of the dream, every day, one tap from the board. */
@Composable
internal fun DreamStrip(t: Tracker, today: LocalDate, onOpen: () -> Unit) {
    val key = leadKey(t)
    val shape = ContinuousShape(Radius.Large)
    Box(Modifier.fillMaxWidth().height(144.dp).clip(shape).clickable(onClickLabel = "Open the dream board", onClick = onOpen)) {
        DreamImage(key, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent))))
        Column(Modifier.align(Alignment.CenterStart).padding(24.dp)) {
            Text(captionOf(key), style = Numeral.copy(fontSize = 28.sp, lineHeight = 32.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(countdown(t, today) ?: "Your dream board", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

private fun captionOf(key: String): String =
    if (key.startsWith("o:")) Dream.own.firstOrNull { "o:${it.id}" == key }?.caption?.ifBlank { null } ?: "My dream"
    else DESTINATIONS.firstOrNull { "c:${it.code}" == key }?.country.orEmpty()

/**
 * The dream board: the lead picture edge to edge (slowly drifting, tilting under the finger), the countdown to the
 * semester, the user's own "why", their countries and their own pictures. Tap any picture to make it lead.
 */
internal fun LazyListScope.dreamPage(t: Tracker, today: LocalDate) {
    item { DreamHero(t, today) }
    item { WhyCard() }
    item { Text("Destinations", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp)) }
    item { Destinations(t) }
    item { Text("My pictures", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp)) }
    item { OwnPictures() }
    item {
        Text("Country photos: Wikimedia Commons. " + DESTINATIONS.filter { d -> Dream.chosen(t).any { it.code == d.code } }.joinToString(" · ") { "${it.place}: ${it.credit}" },
            style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 24.dp))
    }
}

@Composable
private fun DreamHero(t: Tracker, today: LocalDate) {
    val key = leadKey(t)
    val still = rememberReducedMotion()
    // A slow drift on the photo: alive, never busy (still under reduced motion).
    val zoom = if (still) null else rememberInfiniteTransition(label = "drift").animateFloat(1f, 1.08f, infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Reverse), label = "zoom")
    val tilt = remember { Tilt() }
    var picking by remember { mutableStateOf(false) }
    if (picking) PickDate(t.profile.semesterStart ?: today, onDismiss = { picking = false }) { d -> edit { it.withProfile(it.profile.copy(semesterStart = d)) } }
    Box(Modifier.fullBleed(16.dp).fillMaxWidth().height(420.dp).tilt(tilt, 4f).clip(ContinuousShape(0.dp))) {
        Crossfade(key, label = "lead") { k ->
            DreamImage(k, Modifier.fillMaxSize().graphicsLayer { val z = zoom?.value ?: 1f; scaleX = z; scaleY = z })
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.3f to Color.Transparent, 0.55f to Color.Black.copy(alpha = 0.35f), 1f to Color.Black.copy(alpha = 0.85f))))
        Column(Modifier.align(Alignment.BottomStart).padding(24.dp)) {
            val dest = DESTINATIONS.firstOrNull { "c:${it.code}" == key }
            dest?.let { Text(it.place, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f)) }
            Text(captionOf(key), style = Numeral.copy(fontSize = 44.sp, lineHeight = 52.sp), color = Color.White, maxLines = 2)
            dest?.let { Text(it.line, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f)) }
            Row(Modifier.padding(top = 16.dp).clip(ContinuousShape(Radius.Small)).glass(ContinuousShape(Radius.Small), 0.6f)
                .clickable(onClickLabel = "Set the semester start") { picking = true }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FlightTakeoff, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text("  " + (countdown(t, today)?.let { "$it · ${day(t.profile.semesterStart!!)}" } ?: "Set your start date"),
                    style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
        dest(key)?.let { Text(it.credit, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) }
    }
}

private fun dest(key: String) = DESTINATIONS.firstOrNull { "c:${it.code}" == key }

/** The user's own reason, in their words, for the days it gets hard. */
@Composable
private fun WhyCard() {
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        var text by remember { mutableStateOf(Dream.why) }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text("Why are you doing this?") },
            confirmButton = { TextButton(onClick = { Dream.chooseWhy(text); editing = false }) { Label("Save") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Label("Cancel") } },
            text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), placeholder = { Text("For the days it gets hard. Only you see this.") }, minLines = 3) })
    }
    Tile(Modifier.fillMaxWidth().padding(top = 16.dp), radius = Radius.Medium, onClick = { editing = true }) {
        Row {
            Text("\u201C", style = Numeral.copy(fontSize = 48.sp, lineHeight = 48.sp), color = Gold)
            Column(Modifier.weight(1f).padding(start = 8.dp, top = 8.dp)) {
                Text(Dream.why.ifBlank { "Write down why you want this." }, style = MaterialTheme.typography.titleMedium,
                    color = if (Dream.why.isBlank()) Muted else MaterialTheme.colorScheme.onSurface)
                Text("My why", style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.padding(top = 8.dp))
            }
            Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = Muted, modifier = Modifier.size(16.dp))
        }
    }
}

/** The countries on the board as photo cards; the last card adds more. */
@Composable
private fun Destinations(t: Tracker) {
    var adding by remember { mutableStateOf(false) }
    val chosen = Dream.chosen(t)
    val lead = leadKey(t)
    if (adding) {
        var pick by remember { mutableStateOf(chosen.map { it.code }) }
        AlertDialog(onDismissRequest = { adding = false }, title = { Text("Where do you dream of studying?") },
            confirmButton = { TextButton(onClick = { if (pick.isNotEmpty()) Dream.chooseCountries(pick); adding = false }) { Label("Done") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Label("Cancel") } },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DESTINATIONS.forEach { d ->
                        val on = d.code in pick
                        FilterChip(on, onClick = { pick = if (on) pick - d.code else pick + d.code }, label = { Text(d.country) }, leadingIcon = checkIf(on))
                    }
                }
            })
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        items(chosen, key = { it.code }) { d ->
            PhotoCard("c:${d.code}", d.country, selected = lead == "c:${d.code}", width = 136.dp, onClick = { Dream.chooseLead("c:${d.code}") },
                onRemove = if (chosen.size > 1) ({ Dream.chooseCountries(chosen.map { it.code } - d.code) }) else null)
        }
        item {
            Tile(Modifier.width(136.dp).aspectRatio(0.75f), radius = Radius.Medium, onClick = { adding = true }) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Public, null, tint = Gold)
                        Text("Countries", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

/** A photo card; the chosen lead has a highlight ring. A small × takes it off the board. */
@Composable
private fun PhotoCard(key: String, name: String, selected: Boolean, width: Dp, onClick: () -> Unit, onRemove: (() -> Unit)?) {
    val shape = ContinuousShape(Radius.Medium)
    Box(Modifier.width(width).aspectRatio(0.75f).clip(shape).clickable(onClickLabel = "Show $name on top", onClick = onClick)
        .then(if (selected) Modifier.background(Gold).padding(3.dp).clip(shape) else Modifier)) {
        DreamImage(key, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
        Text(name, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
        onRemove?.let {
            IconButton(onClick = it, modifier = Modifier.align(Alignment.TopEnd)) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove $name", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/** The user's own pictures (an offer letter, a campus, a street they want to walk): picked from the phone, kept on it. */
@Composable
private fun OwnPictures() {
    val onUndo = LocalToast.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        file ?: return@rememberFilePickerLauncher
        scope.launch {
            busy = true
            // Phone photos are huge: shrink to at most 1600 px before keeping them.
            pending = runCatching { FileKit.compressImage(file.readBytes(), quality = 82, maxWidth = 1600, maxHeight = 1600) }.getOrNull()
            busy = false
        }
    }
    pending?.let { bytes ->
        var caption by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Add to my board") },
            confirmButton = { TextButton(onClick = { Dream.chooseLead("o:" + Dream.addPhoto(bytes, caption)); pending = null }) { Label("Add") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Label("Cancel") } },
            text = { OutlinedTextField(caption, { caption = it }, Modifier.fillMaxWidth(), label = { Text("Caption (optional)") }, singleLine = true) })
    }
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
        Dream.own.forEach { ph ->
            PhotoCard("o:${ph.id}", ph.caption, selected = Dream.lead == "o:${ph.id}", width = 104.dp, onClick = { Dream.chooseLead("o:${ph.id}") }, onRemove = {
                Dream.removePhoto(ph)
                onUndo("Picture removed", { Dream.restorePhoto(ph) }, { Dream.forget(ph) })
            })
        }
        Tile(Modifier.width(104.dp).aspectRatio(0.75f), radius = Radius.Medium, onClick = { if (!busy) picker.launch() }) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.AddPhotoAlternate, null, tint = Gold)
                    Text(if (busy) "Adding…" else "Add", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
