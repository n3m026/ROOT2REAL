package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.Env

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.cinzel
import io.github.luffy016.roottoreal.res.inter

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import org.jetbrains.compose.resources.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A look: palette plus heading style. Three are offered in Settings (Quiet Dungeon, Starlight, Daylight).
 * Semantic roles stay the same in every look: highlight = XP / you / next, done = cleared, boss = gates, flame = streak.
 * Contrast on the background is >= 4.5:1 for ink, muted, highlight, done, warn and boss in all three.
 */
data class Look(
    val key: String, val name: String, val blurb: String, val dark: Boolean,
    val bg: Color, val card: Color, val raised: Color, val border: Color, val ink: Color, val muted: Color,
    val highlight: Color, val onHighlight: Color, val flame: Color, val done: Color, val warn: Color, val boss: Color,
    val glow: Color, val doneSurface: Color,
    /** Carved display face on the floor title and big moments; plain headings otherwise. */
    val carved: Boolean,
)

object Looks {
    val Quiet = Look("quiet", "Quiet Dungeon", "The dungeon, toned down: softer gold, calmer colours, carved type only on floor titles.", true,
        bg = Color(0xFF0F0E14), card = Color(0xFF17151D), raised = Color(0xFF1F1C27), border = Color(0xFF2E2A38),
        ink = Color(0xFFEEE9DF), muted = Color(0xFFA39DB0), highlight = Color(0xFFD9B062), onHighlight = Color(0xFF1A1206),
        flame = Color(0xFFE58A4E), done = Color(0xFF52C496), warn = Color(0xFFD9B860), boss = Color(0xFFE3667A),
        glow = Color(0xFF221D2B), doneSurface = Color(0xFF12241C), carved = true)
    val Starlight = Look("starlight", "Starlight", "SWIGO's colours: calm midnight blue with a soft teal accent and plain headings.", true,
        bg = Color(0xFF10131F), card = Color(0xFF171B2C), raised = Color(0xFF1F2438), border = Color(0xFF2C3350),
        ink = Color(0xFFE7E8F2), muted = Color(0xFF9FA6C6), highlight = Color(0xFF7FD6D8), onHighlight = Color(0xFF0C1A1F),
        flame = Color(0xFFF2A35E), done = Color(0xFF6FD1A8), warn = Color(0xFFE9C46A), boss = Color(0xFFEF7389),
        glow = Color(0xFF1D2340), doneSurface = Color(0xFF12262A), carved = false)
    val Daylight = Look("daylight", "Daylight", "Light and airy: ink on soft white with an indigo accent. Easiest on the eyes by day.", false,
        bg = Color(0xFFF3F4F8), card = Color(0xFFFFFFFF), raised = Color(0xFFEEF0F6), border = Color(0xFFD9DCE6),
        ink = Color(0xFF1C2033), muted = Color(0xFF586078), highlight = Color(0xFF4652A8), onHighlight = Color(0xFFFFFFFF),
        flame = Color(0xFFC85A22), done = Color(0xFF1B7F57), warn = Color(0xFF946200), boss = Color(0xFFBE2F4A),
        glow = Color(0xFFE9ECF7), doneSurface = Color(0xFFE3F3EC), carved = false)
    val Forest = Look("forest", "Forest Camp", "Deep forest green with lantern gold and carved headings: the most game-like.", true,
        bg = Color(0xFF0F1512), card = Color(0xFF161E19), raised = Color(0xFF1D2721), border = Color(0xFF2B3830),
        ink = Color(0xFFE7EDE5), muted = Color(0xFF9FB0A4), highlight = Color(0xFFE6B565), onHighlight = Color(0xFF1C1405),
        flame = Color(0xFFF08A5D), done = Color(0xFF74D3A6), warn = Color(0xFFE5C76B), boss = Color(0xFFEE7A86),
        glow = Color(0xFF1C2A22), doneSurface = Color(0xFF132A1F), carved = true)
    val Dusk = Look("dusk", "Dusk", "Soft plum evening with SWIGO's lavender. Warm and gentle.", true,
        bg = Color(0xFF15111B), card = Color(0xFF1D1724), raised = Color(0xFF261E2F), border = Color(0xFF3A2F45),
        ink = Color(0xFFF0EAF2), muted = Color(0xFFB2A6BC), highlight = Color(0xFFC9B8F0), onHighlight = Color(0xFF1B1530),
        flame = Color(0xFFF4A07A), done = Color(0xFF7FD3B0), warn = Color(0xFFE8C77A), boss = Color(0xFFF08080),
        glow = Color(0xFF2A2038), doneSurface = Color(0xFF16282A), carved = false)
    val Graphite = Look("graphite", "Graphite", "Almost no colour: grey and white, colour only where it means something. The calmest.", true,
        bg = Color(0xFF141518), card = Color(0xFF1B1D21), raised = Color(0xFF23262B), border = Color(0xFF33373E),
        ink = Color(0xFFECEEF1), muted = Color(0xFFA3A8B1), highlight = Color(0xFFE8EAED), onHighlight = Color(0xFF141518),
        flame = Color(0xFFE7A26B), done = Color(0xFF8FD3A8), warn = Color(0xFFE2C77F), boss = Color(0xFFF08A8A),
        glow = Color(0xFF1F2227), doneSurface = Color(0xFF17251E), carved = false)
    val Midnight = Look("midnight", "Midnight", "Deep navy with a clear blue accent and green for done. Crisp and focused.", true,
        bg = Color(0xFF0B1220), card = Color(0xFF131D33), raised = Color(0xFF1A2742), border = Color(0xFF26375A),
        ink = Color(0xFFE8EEF9), muted = Color(0xFF9AA8C4), highlight = Color(0xFF5B9BFF), onHighlight = Color(0xFF07101F),
        flame = Color(0xFFFF9F5A), done = Color(0xFF3FCB84), warn = Color(0xFFF2C14E), boss = Color(0xFFFF6B7D),
        glow = Color(0xFF16244A), doneSurface = Color(0xFF10291F), carved = false)
    /** Graphite first: the owner's pick and the calmest, so it's the default. */
    val all = listOf(Graphite, Quiet, Starlight, Daylight, Forest, Dusk, Midnight)

    /** Bought with coins in the shop (hooks.Rewards.LOOKS); listed in Settings once owned. */
    val SakuraNight = Look("sakuranight", "Sakura Night", "Plum night with blossom pink and carved headings. From the shop.", true,
        bg = Color(0xFF1A1218), card = Color(0xFF231820), raised = Color(0xFF2D1F29), border = Color(0xFF45303F),
        ink = Color(0xFFF7ECF1), muted = Color(0xFFC2A9B6), highlight = Color(0xFFFF9EC4), onHighlight = Color(0xFF2A0F1C),
        flame = Color(0xFFFFA26B), done = Color(0xFF8EDCB5), warn = Color(0xFFF0CB7A), boss = Color(0xFFFF7A8A),
        glow = Color(0xFF33202D), doneSurface = Color(0xFF1A2A24), carved = true)
    val Arcade = Look("arcade", "Neon Arcade", "Black glass, cyan light and a magenta flame. From the shop.", true,
        bg = Color(0xFF0A0A14), card = Color(0xFF121226), raised = Color(0xFF1A1A36), border = Color(0xFF2C2C5A),
        ink = Color(0xFFEDEBFF), muted = Color(0xFFA6A3D1), highlight = Color(0xFF3BF0FF), onHighlight = Color(0xFF041418),
        flame = Color(0xFFFF4FD8), done = Color(0xFF5CFF9D), warn = Color(0xFFFFE066), boss = Color(0xFFFF5370),
        glow = Color(0xFF1B1245), doneSurface = Color(0xFF0F2A1F), carved = false)
    val shop = listOf(SakuraNight, Arcade)

    /** Text size choices, applied on top of the phone's own font size. */
    val textScales = listOf(0.9f to "Smaller", 1f to "Default", 1.12f to "Larger")

    var look by mutableStateOf(Graphite)
    var textScale by mutableFloatStateOf(1f)

    fun load() {
        val p = store("ui")
        look = (all + shop).firstOrNull { it.key == p.getString("look", null) } ?: Graphite
        textScale = p.getFloat("textScale", 1f)
    }

    fun choose(l: Look? = null, scale: Float? = null) {
        l?.let { look = it }; scale?.let { textScale = it }
        store("ui").edit().putString("look", look.key).putFloat("textScale", textScale).apply()
        Env.platform.refreshWidget() // the widget wears the look too
        Env.platform.onLookChanged(look.dark)
    }
}

// Colour roles read the current look (snapshot state), so every screen follows a change at once.
val Background: Color get() = Looks.look.bg
val Card: Color get() = Looks.look.card
val CardRaised: Color get() = Looks.look.raised
val Border: Color get() = Looks.look.border
val Ink: Color get() = Looks.look.ink
val Muted: Color get() = Looks.look.muted
val Gold: Color get() = Looks.look.highlight      // highlight: XP, level, you, next
val Ember: Color get() = Looks.look.flame         // streak flame
val Emerald: Color get() = Looks.look.done        // cleared / done
val Amber: Color get() = Looks.look.warn          // left over / attention
val Crimson: Color get() = Looks.look.boss        // boss gate / danger
val Signal: Color get() = Emerald
val Glow: Color get() = Looks.look.glow
val DoneSurface: Color get() = Looks.look.doneSurface

/** Corner radii, one per level of hierarchy: controls and chips, cards and rows, the one hero panel per screen. */
object Radius { val Small = 10.dp; val Medium = 16.dp; val Large = 24.dp }

/** Subtle glow behind the hero panel. */
val TorchGlow: Brush get() = Brush.verticalGradient(listOf(Looks.look.glow, Looks.look.card))

private fun scheme(l: Look) = if (l.dark) darkColorScheme(
    primary = l.highlight, onPrimary = l.onHighlight, primaryContainer = l.raised, onPrimaryContainer = l.highlight,
    secondary = l.highlight, secondaryContainer = l.raised, onSecondaryContainer = l.highlight, tertiary = l.flame,
    background = l.bg, onBackground = l.ink, surface = l.bg, onSurface = l.ink, surfaceVariant = l.raised, onSurfaceVariant = l.muted,
    surfaceContainerLowest = l.bg, surfaceContainerLow = l.card, surfaceContainer = l.card, surfaceContainerHigh = l.raised,
    // Must differ from surfaceVariant: contentColorFor() matches by value and would pick the muted text colour.
    surfaceContainerHighest = l.raised.copy(red = (l.raised.red + 0.01f).coerceAtMost(1f)),
    outline = l.border, outlineVariant = l.border, error = l.boss, onError = Color.White,
) else lightColorScheme(
    primary = l.highlight, onPrimary = l.onHighlight, primaryContainer = l.raised, onPrimaryContainer = l.highlight,
    secondary = l.highlight, secondaryContainer = l.raised, onSecondaryContainer = l.highlight, tertiary = l.flame,
    background = l.bg, onBackground = l.ink, surface = l.bg, onSurface = l.ink, surfaceVariant = l.raised, onSurfaceVariant = l.muted,
    surfaceContainerLowest = l.card, surfaceContainerLow = l.card, surfaceContainer = l.card, surfaceContainerHigh = l.raised,
    surfaceContainerHighest = l.raised.copy(red = (l.raised.red - 0.01f).coerceAtLeast(0f)),
    outline = l.border, outlineVariant = l.border, error = l.boss, onError = Color.White,
)

// Compose Multiplatform loads fonts from resources inside composition.
@Composable private fun inter(weight: Int) = Font(Res.font.inter, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
@Composable private fun cinzel(weight: Int) = Font(Res.font.cinzel, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
@Composable private fun interFamily() = FontFamily(inter(400), inter(500), inter(600), inter(700))
/** Carved-stone display face for headings only; body text stays in Inter for readability. */
@Composable fun carvedFamily() = FontFamily(cinzel(600), cinzel(700), cinzel(800))

// Tabular digits everywhere, so counts and dates don't jitter as they change; headings wrap into balanced lines.
private fun t(family: FontFamily, size: Int, weight: Int, line: Int, track: Double = 0.0, heading: Boolean = false) =
    TextStyle(fontFamily = family, fontSize = size.sp, fontWeight = FontWeight(weight), lineHeight = line.sp, letterSpacing = track.sp,
        fontFeatureSettings = "tnum", lineBreak = if (heading) LineBreak.Heading else LineBreak.Simple)

/** One type scale for the whole app; screens use MaterialTheme.typography, never raw sp. Calmer looks use plain headings. */
@Composable private fun type(carved: Boolean): Typography {
    val Inter = interFamily()
    val head = if (carved) carvedFamily() else Inter
    return Typography(
        displaySmall = t(head, if (carved) 32 else 30, if (carved) 800 else 700, 40, heading = true),
        headlineMedium = t(head, if (carved) 24 else 24, 700, 32, heading = true),
        headlineSmall = t(Inter, 20, 600, 28, heading = true),
        titleLarge = t(Inter, 18, 600, 24, heading = true),
        titleMedium = t(Inter, 16, 600, 22),
        titleSmall = t(Inter, 14, 600, 20),
        bodyLarge = t(Inter, 16, 400, 24),
        bodyMedium = t(Inter, 15, 400, 22),
        bodySmall = t(Inter, 13, 400, 18),
        labelLarge = t(Inter, 14, 600, 20, 0.1),
        labelMedium = t(Inter, 13, 500, 18, 0.2),
        labelSmall = t(Inter, 12, 600, 16, 0.4),
    )
}

/** Big numbers wear the carved face in every look: the app's signature. Small numbers stay in the body face. */
val Numeral: TextStyle @Composable get() = TextStyle(fontFamily = carvedFamily(), fontWeight = FontWeight(700), fontSize = 32.sp, lineHeight = 40.sp,
    fontFeatureSettings = "tnum, lnum")

/** Numbers (day counters, timers, points) use tabular monospace digits so they don't jitter. */
val DataStyle = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp, fontFeatureSettings = "tnum, zero")

@Composable
fun RtrTheme(content: @Composable () -> Unit) {
    val l = Looks.look
    val d = LocalDensity.current
    MaterialTheme(colorScheme = scheme(l), typography = type(l.carved)) {
        // Text outside a Surface (first-run chooser, overlays) defaults to the look's ink, never black on dark.
        CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * Looks.textScale), androidx.compose.material3.LocalContentColor provides l.ink, content = content)
    }
}
