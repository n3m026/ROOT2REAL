@file:OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.luffy016.roottoreal.apply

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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.apply.Tracker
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
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.compressImage
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    fun chooseCountries(codes: List<String>) { countries = codes; p.edit().putString("countries", codes.joinToString(",")).apply(); Env.platform.refreshWidget() }
    fun chooseLead(key: String) { lead = key; p.edit().putString("lead", key).apply(); Env.platform.refreshWidget() }

    /** Keeps a picture (already shrunk) in the app's private folder; returns its id. */
    fun savePhoto(bytes: ByteArray): String {
        val id = "p" + io.github.luffy016.roottoreal.nowMs()
        FileSystem.SYSTEM.createDirectories(dir)
        FileSystem.SYSTEM.write(dir / "$id.jpg") { write(bytes) }
        return id
    }
    fun deletePhoto(id: String) { runCatching { FileSystem.SYSTEM.delete(dir / "$id.jpg") } }
    fun bytes(id: String): ByteArray? = runCatching { FileSystem.SYSTEM.read(dir / "$id.jpg") { readByteArray() } }.getOrNull()
}

/** A saved photo, decoded off the main thread; null while it loads (or if the file is gone). */
@Composable
private fun ownBitmap(id: String): ImageBitmap? = produceState<ImageBitmap?>(null, id) {
    value = withContext(Dispatchers.Default) { Dream.bytes(id)?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
}.value

/** One picture: a bundled country photo or the user's own, cropped to fill. [thumb]: the small copy, for small prints; [gray]: colour drained out. */
@Composable
internal fun DreamImage(key: String, modifier: Modifier, thumb: Boolean = false, gray: Boolean = false) {
    val filter = if (gray) Drained else null
    if (key.startsWith("o:")) ownBitmap(key.removePrefix("o:"))?.let { Image(it, null, modifier, contentScale = ContentScale.Crop, colorFilter = filter) }
        ?: Box(modifier.background(Card))
    else DESTINATIONS.firstOrNull { it.code == key.removePrefix("c:") }?.let {
        Image(painterResource(if (thumb) it.thumb else it.photo), null, modifier, alignment = androidx.compose.ui.BiasAlignment(it.focus, 0f), contentScale = ContentScale.Crop, colorFilter = filter)
    }
}
private val Drained = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.2f) })

internal fun leadKey(t: Tracker?): String = Dream.lead?.takeIf { k ->
    k.startsWith("c:") && Dream.chosen(t).any { "c:${it.code}" == k } || k.startsWith("o:") && Dream.own.any { "o:${it.id}" == k }
} ?: "c:${Dream.chosen(t).first().code}"

/** The places the globe flies to (tap one to make it the destination), and the photo credits. */
internal fun LazyListScope.dreamPage(t: Tracker) {
    item { Destinations(t) }
    item {
        Text("Country photos: Wikimedia Commons. " + DESTINATIONS.filter { d -> Dream.chosen(t).any { it.code == d.code } }.joinToString(" · ") { "${it.place}: ${it.credit}" } +
            ". Earth: NASA Blue Marble (Reto Stöckli, NASA GSFC), public domain.",
            style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(top = 24.dp))
    }
}

internal fun dest(key: String) = DESTINATIONS.firstOrNull { "c:${it.code}" == key }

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
