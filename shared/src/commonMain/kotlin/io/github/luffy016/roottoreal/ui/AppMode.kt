package io.github.luffy016.roottoreal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Panorama
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_happy
import io.github.luffy016.roottoreal.store

/** What the app is for on this device: the roadmap game, the university tracker, or both. Chosen once, changeable in Settings. */
object AppMode {
    const val ROADMAP = "roadmap"
    const val APPLY = "apply"
    const val BOTH = "both"
    const val VISION = "vision"
    // Read once, on first use (the store needs the platform installed).
    private val state by lazy { mutableStateOf(store("ui").getString("mode", null)) }

    /** null until the user has chosen (or an existing install was set to both). */
    val mode: String? get() = state.value
    val roadmap get() = mode == ROADMAP || mode == BOTH || mode == null
    val apply get() = mode == APPLY || mode == BOTH || mode == null

    fun choose(m: String) { state.value = m; store("ui").edit().putString("mode", m).apply() }

    val options = listOf(
        Triple(ROADMAP, "Study roadmap", "Daily quests from your roadmap, played as a dungeon with SWIGO."),
        Triple(APPLY, "University applications", "Your shortlist, documents, deadlines and reminders."),
        Triple(BOTH, "Both", "The roadmap game, with applications one tap away."),
        Triple(VISION, "Vision board", "Your dreams, one per screen: a photo, why it matters, the days to go."),
    )
    internal fun icon(key: String): ImageVector = when (key) { ROADMAP -> Icons.Filled.Map; APPLY -> Icons.Filled.School; VISION -> Icons.Filled.Panorama; else -> Icons.Filled.Stars }
}

/** First launch: pick what the app is for. */
@Composable
fun ModeChooser() {
    Column(Modifier.fillMaxSize().background(Background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SwigoPortrait(Res.drawable.swigo_happy, 120.dp, description = "SWIGO")
        RevealText("What brings you here?", MaterialTheme.typography.headlineSmall)
        Text("Everything stays on this phone. You can change this any time in Settings.", style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
        AppMode.options.forEach { (key, title, body) -> ModeTile(key, title, body, selected = false) { AppMode.choose(key) } }
    }
}

/** The same choices inside Settings. */
@Composable
fun AppModePicker() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppMode.options.forEach { (key, title, body) -> ModeTile(key, title, body, selected = AppMode.mode == key) { AppMode.choose(key) } }
    }
}

@Composable
private fun ModeTile(key: String, title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), radius = Radius.Medium, accent = if (selected) Gold else null, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(Radius.Small)).background(Gold.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(AppMode.icon(key), null, tint = Gold)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            if (selected) Icon(Icons.Filled.Check, contentDescription = "In use", tint = Gold)
        }
    }
}
