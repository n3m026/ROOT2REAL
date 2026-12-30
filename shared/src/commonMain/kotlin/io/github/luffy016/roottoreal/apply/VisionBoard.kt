package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.apply.overall
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.caveat
import io.github.luffy016.roottoreal.res.inter
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.carvedFamily
import io.github.luffy016.roottoreal.ui.fullBleed
import io.github.luffy016.roottoreal.ui.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.FontResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// The board is paper, whatever the look: cream sheet, blush scraps, gold foil, dark pencil.
private val Paper = Color(0xFFF4EDE2)
private val PaperEdge = Color(0xFFE2D5C1)
private val Pencil = Color(0xFF2E2A25)
private val Blush = Color(0xFFEBC7C1)
private val Sticky = Color(0xFFFBEFB8)
private val PhotoWhite = Color(0xFFFBFAF6)
private val Brown = Color(0xFF3B2A08)
private val Plum = Color(0xFF4A1029)
private val Leaf = Color(0xFF2E7D4F)
private val Foil = Brush.linearGradient(listOf(Color(0xFF8C6A2B), Color(0xFFE8CD86), Color(0xFFB48C3C), Color(0xFFF5E1A0), Color(0xFF9A7733)))
private val Tapes = listOf(Color(0xC8F3B5C1), Color(0xC8B9E0D2), Color(0xC8DCC6A0), Color(0xC8C9C3EE))
private val Stamps = listOf(Color(0xFFC8553D), Color(0xFF2F6690), Color(0xFF3A7D44), Color(0xFF9C6644), Color(0xFF6D597A))
private val Turns = listOf(-5f, 6f, 4f, -6f, -3f, 5f)

// Sticker words, one list per sticker; each day takes the next word from every list.
private val CircleWords = listOf("Dream big", "Keep going", "Bet on yourself", "Go far", "Be bold")
private val HeartWords = listOf("Doing this for me", "Proud of you", "Worth every form", "Believe it")
private val BlockWords = listOf("Fail again. Fail better.", "One form at a time", "Make them say yes", "Small steps, far places")
private val BubbleWords = listOf("You got this", "Future alumni", "Pack your bags", "Your future is calling")

/** Board units (the paper is 360 wide) and its typefaces. Type is sized in board units too, so the collage keeps its shape. */
private class Kit(val u: Dp, private val density: Density, private val handFont: FontFamily, private val carvedFont: FontFamily, private val heavyFont: FontFamily) {
    fun sp(n: Float) = with(density) { (u * n).toSp() }
    fun hand(size: Float, weight: Int = 600, color: Color = Pencil, align: TextAlign = TextAlign.Center) =
        TextStyle(fontFamily = handFont, fontWeight = FontWeight(weight), fontSize = sp(size), lineHeight = sp(size), color = color, textAlign = align)
    fun carved(size: Float, color: Color) = TextStyle(fontFamily = carvedFont, fontWeight = FontWeight(700), fontSize = sp(size), lineHeight = sp(size * 1.1f), color = color)
    fun heavy(size: Float, color: Color, track: Float = 0.4f) =
        TextStyle(fontFamily = heavyFont, fontWeight = FontWeight(900), fontSize = sp(size), lineHeight = sp(size * 1.15f), letterSpacing = sp(track), color = color, textAlign = TextAlign.Center)
    fun foil(size: Float, track: Float = 0f) = TextStyle(brush = Foil, fontFamily = carvedFont, fontWeight = FontWeight(800), fontSize = sp(size), lineHeight = sp(size * 1.02f),
        letterSpacing = sp(track), shadow = Shadow(Color(0x663D2A00), Offset(0f, 3f), 4f))
}

@Composable
private fun font(res: FontResource, weight: Int) = Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/**
 * The vision board under the globe: a collage on paper. A postcard from the lead destination, polaroids of the other
 * countries and the user's own photos, their "why" on a sticky note, the countdown on a gold starburst, documents on a
 * luggage tag, and stickers whose words change every day. Pieces slap onto the paper as they scroll into view.
 * Tapping does what it shows: a polaroid goes onto the postcard, the note edits the why, the starburst sets the date,
 * the tag opens the documents, the empty polaroid adds a photo, the postcard opens the board's settings.
 */
@Composable
internal fun VisionBoard(t: Tracker, today: LocalDate, onDocs: () -> Unit, onEdit: () -> Unit) {
    var dating by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf(false) }
    if (dating) PickDate(t.profile.semesterStart ?: today, onDismiss = { dating = false }) { d -> edit { it.withProfile(it.profile.copy(semesterStart = d)) } }
    if (why) WhyDialog { why = false }
    val lead = leadKey(t)
    // Everything but the postcard, then an empty polaroid that adds a photo.
    val slots: List<String?> = (Dream.chosen(t).map { "c:${it.code}" } + Dream.own.map { "o:${it.id}" }).filter { it != lead } + null
    val day = today.toEpochDays().toInt()
    fun words(l: List<String>, k: Int) = l[(day + k).mod(l.size)]
    val (done, started, todo) = t.overall()
    val docs = done + started + todo
    val submitted = t.unis.count { it.submitted != null || it.status in setOf("SUBMITTED", "INTERVIEW_TEST", "ACTION_NEEDED", "ADMITTED") }
    val days = t.profile.semesterStart?.let { daysBetween(today, it) }
    // The year it's all for: the semester start, else the intake ("WiSe 2027/28"), else this year.
    val year = t.profile.semesterStart?.year?.toString() ?: Regex("""\b20\d\d\b""").find(t.profile.targetIntake)?.value ?: today.year.toString()
    val hand = FontFamily(font(Res.font.caveat, 500), font(Res.font.caveat, 600), font(Res.font.caveat, 700))
    val heavy = FontFamily(font(Res.font.inter, 900))
    val carved = carvedFamily()
    val density = LocalDensity.current

    PhotoAdder { busy, add ->
        BoxWithConstraints(Modifier.fullBleed(16.dp).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val u = minOf(maxWidth, 480.dp) / 360f
            val k = Kit(u, density, hand, carved, heavy)
            val grid = 568f
            val end = grid + (slots.size + 1) / 2 * 214f
            Box(Modifier.width(u * 360f).height(u * (end + 236f)).clip(Torn(11, sides = false)).background(Brush.radialGradient(0.55f to Paper, 1f to PaperEdge))) {
                // Torn paper and gold foil under everything.
                Scrap(k, -12f, 30f, 262f, 112f, -3f, SolidColor(Blush), 1)
                Scrap(k, 300f, -16f, 100f, 44f, 34f, Foil, 2)
                Scrap(k, 214f, 430f, 170f, 120f, 5f, SolidColor(Blush.copy(alpha = 0.6f)), 3)
                Scrap(k, -26f, grid - 40f, 90f, 30f, -24f, Foil, 4)
                Scrap(k, 290f, end - 10f, 96f, 34f, 26f, Foil, 5)

                Column(Modifier.piece(k, 22f, 26f, 0f)) {
                    Text(year, style = k.foil(78f))
                    Text("VISION BOARD", style = k.foil(25f, track = 2f))
                }
                Sparkle(k, 204f, 34f, 22f); Sparkle(k, 190f, 122f, 14f); Sparkle(k, 10f, 146f, 12f)
                Box(Modifier.piece(k, 252f, 18f, 10f, 1).size(u * 94f).sticker(CircleShape, Foil, u * 3f), contentAlignment = Alignment.Center) {
                    Text(words(CircleWords, 0), style = k.hand(25f, 700, Brown), modifier = Modifier.padding(u * 8f))
                }

                Postcard(lead, k, Modifier.piece(k, 14f, 168f, -3f).size(u * 300f, u * 212f).clickable(onClickLabel = "Edit the board", onClick = onEdit))
                Tape(k, -22f, 165f, 80f, -35f, Tapes[0])
                Tape(k, 272f, 154f, 70f, 38f, Tapes[2])
                Box(Modifier.piece(k, 236f, 318f, 9f, 2).size(u * 110f)
                    .sticker(Starburst, Brush.radialGradient(listOf(Color(0xFFFFE58A), Color(0xFFE6A93A))), u * 3f, "Set the semester start") { dating = true },
                    contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        when {
                            days == null -> Text("Set your\nstart date", style = k.hand(18f, 700, Brown))
                            days > 0 -> { Text("$days", style = k.carved(28f, Brown)); Text(if (days == 1) "day to go" else "days to go", style = k.hand(16f, 700, Brown)) }
                            else -> Text(if (days == 0) "It's today!" else "You made it", style = k.hand(18f, 700, Brown))
                        }
                    }
                }

                Box(Modifier.piece(k, 22f, 410f, 2f).size(u * 230f, u * 126f).hardShadow(Torn(9), u * 3f).background(Sticky, Torn(9))
                    .clickable(onClickLabel = "Edit my why") { why = true }.padding(u * 14f), contentAlignment = Alignment.CenterStart) {
                    Text(Dream.why.ifBlank { "Why I'm doing this… tap to write it down." }, style = k.hand(23f, 600, if (Dream.why.isBlank()) Pencil.copy(alpha = 0.55f) else Pencil, TextAlign.Start),
                        maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                Tape(k, 96f, 398f, 72f, -5f, Tapes[1])
                Box(Modifier.piece(k, 262f, 452f, -10f, 1).size(u * 90f, u * 82f).sticker(Heart, Brush.linearGradient(listOf(Color(0xFFF9B4C4), Color(0xFFE7718F))), u * 3f),
                    contentAlignment = Alignment.Center) {
                    Text(words(HeartWords, 1), style = k.hand(17f, 700, Plum), modifier = Modifier.padding(start = u * 12f, end = u * 12f, bottom = u * 14f))
                }

                slots.forEachIndexed { i, key ->
                    val left = i % 2 == 0
                    val x = if (left) 14f else 186f
                    val y = grid + i / 2 * 214f + if (left) 0f else 28f
                    Polaroid(key, k, busy, Modifier.piece(k, x, y, Turns[i % Turns.size], i % 2).size(u * 160f, u * 194f), onClick = key?.let { { Dream.chooseLead(it) } } ?: add)
                    Tape(k, x + 48f, y - 11f, 64f, if (left) -8f else 9f, Tapes[i % Tapes.size])
                }
                // On the seam under the last row, or in the empty spot beside the last polaroid.
                val odd = slots.size % 2 == 1
                Box((if (odd) Modifier.piece(k, 194f, end - 150f, 5f, 1).width(u * 152f) else Modifier.piece(k, 80f, end - 34f, -4f, 1).width(u * 200f))
                    .sticker(RoundedCornerShape(u * 10f), Brush.linearGradient(listOf(Color(0xFF4B2A85), Color(0xFFC2185B))), u * 3f).padding(horizontal = u * 12f, vertical = u * 8f),
                    contentAlignment = Alignment.Center) {
                    Text(words(BlockWords, 2).uppercase(), style = k.heavy(17f, Color(0xFFFFE27A)))
                }

                val row = end + 40f
                Box(Modifier.piece(k, 18f, row, -7f).size(u * 160f, u * 78f).tagString(u)
                    .sticker(TagShape, Brush.linearGradient(listOf(Color(0xFFE2C59A), Color(0xFFC9A26E))), u * 3f, "Open documents", onDocs).padding(start = u * 34f, end = u * 8f),
                    contentAlignment = Alignment.CenterStart) {
                    Column {
                        Text(if (docs == 0) "Documents" else "$done/$docs", style = k.carved(if (docs == 0) 16f else 24f, Brown), maxLines = 1)
                        Text(if (docs == 0) "add yours" else "documents ready", style = k.hand(17f, 700, Brown, TextAlign.Start), maxLines = 1)
                    }
                }
                if (submitted > 0) Box(Modifier.piece(k, 212f, row - 8f, 8f, 1).size(u * 112f).drawBehind {
                    drawCircle(Leaf.copy(alpha = 0.85f), size.minDimension / 2 - 2.dp.toPx(), style = Stroke(3.dp.toPx()))
                    drawCircle(Leaf.copy(alpha = 0.85f), size.minDimension / 2 - 7.dp.toPx(), style = Stroke(1.2.dp.toPx()))
                }, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$submitted", style = k.carved(30f, Leaf))
                        Text("SUBMITTED", style = k.heavy(10f, Leaf, track = 1.4f))
                    }
                } else Box(Modifier.piece(k, 200f, row - 4f, 6f, 1).size(u * 140f, u * 90f).sticker(Bubble, SolidColor(Color.White), u * 3f), contentAlignment = Alignment.Center) {
                    Text(words(BubbleWords, 3), style = k.hand(22f, 700), modifier = Modifier.padding(start = u * 8f, end = u * 8f, bottom = u * 18f))
                }

                Column(Modifier.align(Alignment.BottomCenter).padding(bottom = u * 30f), horizontalAlignment = Alignment.CenterHorizontally) {
                    TextButton(onClick = onEdit) { Label("Edit board", color = Pencil) }
                    Text("Photos: Wikimedia Commons · Earth: NASA", style = MaterialTheme.typography.labelSmall, color = Pencil.copy(alpha = 0.6f))
                }
            }
        }
    }
}

/**
 * Puts a piece at (x, y) in board units, turned [rot] degrees. The first time it scrolls into view it slaps onto the
 * paper: in big and askew, settling with a little bounce. [order] staggers pieces that arrive together.
 */
@Composable
private fun Modifier.piece(k: Kit, x: Float, y: Float, rot: Float, order: Int = 0): Modifier {
    val still = rememberReducedMotion()
    val p = remember { Animatable(if (still) 1f else 0f) }
    var seen by remember { mutableStateOf(still) }
    val window = LocalWindowInfo.current
    LaunchedEffect(seen) { if (seen && p.value < 1f) { delay(70L * order); p.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 420f)) } }
    return offset(k.u * x, k.u * y)
        .onGloballyPositioned { if (!seen && it.positionInWindow().y < window.containerSize.height * 0.92f) seen = true }
        .graphicsLayer {
            val v = p.value
            alpha = v.coerceIn(0f, 1f); scaleX = 1f + (1f - v) * 0.4f; scaleY = scaleX; rotationZ = rot + (1f - v) * 12f
        }
}

@Composable
private fun Scrap(k: Kit, x: Float, y: Float, w: Float, h: Float, rot: Float, fill: Brush, seed: Int) =
    Box(Modifier.offset(k.u * x, k.u * y).size(k.u * w, k.u * h).graphicsLayer { rotationZ = rot }.background(fill, Torn(seed)))

@Composable
private fun Tape(k: Kit, x: Float, y: Float, w: Float, rot: Float, color: Color) =
    Box(Modifier.piece(k, x, y, rot).size(k.u * w, k.u * 22f).background(color, Zigzag))

/** A four-pointed glint of gold foil. */
@Composable
private fun Sparkle(k: Kit, x: Float, y: Float, s: Float) = Canvas(Modifier.offset(k.u * x, k.u * y).size(k.u * s)) {
    val c = center; val r = size.minDimension / 2; val q = r * 0.22f
    drawPath(Path().apply {
        moveTo(c.x, c.y - r); quadraticTo(c.x + q, c.y - q, c.x + r, c.y); quadraticTo(c.x + q, c.y + q, c.x, c.y + r)
        quadraticTo(c.x - q, c.y + q, c.x - r, c.y); quadraticTo(c.x - q, c.y - q, c.x, c.y - r); close()
    }, Foil)
}

/** The lead picture as a postcard: "Greetings from …", a stamp and a postmark. */
@Composable
private fun Postcard(key: String, k: Kit, modifier: Modifier) {
    val d = dest(key)
    Box(modifier.shadow(k.u * 6f, RectangleShape).background(PhotoWhite).padding(k.u * 7f)) {
        DreamImage(key, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = k.u * 12f, end = k.u * 60f, bottom = k.u * 4f)) {
            Text("Greetings from", style = k.hand(19f, 500, Color.White, TextAlign.Start))
            Text(d?.place?.substringBefore(" · ") ?: captionOf(key), style = k.hand(40f, 700, Color.White, TextAlign.Start), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val code = d?.code ?: "♥"
        Box(Modifier.align(Alignment.TopEnd).padding(k.u * 8f).size(k.u * 52f, k.u * 62f).background(PhotoWhite, Perforated).padding(k.u * 5f)
            .background(Stamps[code.hashCode().mod(Stamps.size)]), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(code, style = k.carved(19f, Color.White))
                Text("AIR MAIL", style = k.heavy(6.5f, Color.White.copy(alpha = 0.85f), track = 0.6f))
            }
        }
        Canvas(Modifier.align(Alignment.TopEnd).padding(top = k.u * 40f, end = k.u * 34f).size(k.u * 60f).graphicsLayer { rotationZ = -14f }) {
            val ink = Color(0xFF1E1E1E).copy(alpha = 0.5f); val line = Stroke(1.4.dp.toPx()); val r = size.minDimension / 2
            drawCircle(ink, r * 0.9f, style = line); drawCircle(ink, r * 0.62f, style = line)
            val step = 12.dp.toPx(); val bump = 4.dp.toPx()
            for (i in 0..2) {
                val y = size.height * (0.36f + 0.14f * i)
                drawPath(Path().apply {
                    var x = -size.width * 1.2f
                    moveTo(x, y)
                    while (x < -r * 0.2f) { quadraticTo(x + step / 2, y - bump, x + step, y); quadraticTo(x + step * 1.5f, y + bump, x + step * 2, y); x += step * 2 }
                }, ink, style = line)
            }
        }
    }
}

/** A polaroid: a country, one of the user's photos, or (null) an empty one that adds a photo. */
@Composable
private fun Polaroid(key: String?, k: Kit, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = key?.let { dest(it)?.place?.substringBefore(" · ") ?: captionOf(it) }
    Column(modifier.shadow(k.u * 5f, RectangleShape).background(PhotoWhite)
        .clickable(onClickLabel = if (name == null) "Add a photo" else "Put $name on the postcard", onClick = onClick)
        .padding(start = k.u * 8f, end = k.u * 8f, top = k.u * 8f)) {
        Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFFE9E4DA)), contentAlignment = Alignment.Center) {
            if (key != null) DreamImage(key, Modifier.fillMaxSize())
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.AddPhotoAlternate, null, tint = Pencil.copy(alpha = 0.6f), modifier = Modifier.size(k.u * 30f))
                Text(if (busy) "Adding…" else "Add a photo", style = k.hand(20f, 600, Pencil.copy(alpha = 0.7f)))
            }
        }
        Text(name.orEmpty(), style = k.hand(21f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(vertical = k.u * 6f))
    }
}

/** A small hard shadow under a shape, as if it sits on the paper. */
private fun Modifier.hardShadow(shape: Shape, by: Dp) = drawBehind {
    val o = shape.createOutline(size, layoutDirection, this)
    translate(by.toPx() * 0.6f, by.toPx()) { drawOutline(o, Color.Black.copy(alpha = 0.16f)) }
}

/** A die-cut sticker: the shape in [fill] inside a white edge, with a small shadow. Tappable when [onClick] is given. */
private fun Modifier.sticker(shape: Shape, fill: Brush, edge: Dp, onClickLabel: String? = null, onClick: (() -> Unit)? = null): Modifier =
    hardShadow(shape, edge).drawBehind { drawOutline(shape.createOutline(size, layoutDirection, this), Color.White) }
        .padding(edge).clip(shape).background(fill)
        .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)

/** The red string through the luggage tag's hole. */
private fun Modifier.tagString(u: Dp) = drawWithContent {
    drawContent()
    val hole = Offset(size.height * 0.27f, size.height / 2)
    drawPath(Path().apply { moveTo(hole.x, hole.y); cubicTo(hole.x - u.toPx() * 10f, hole.y - u.toPx() * 4f, -u.toPx() * 4f, -u.toPx() * 2f, -u.toPx() * 16f, -u.toPx() * 22f) },
        Color(0xFFB0413E), style = Stroke(1.6.dp.toPx()))
}

/** Paper torn by hand: jagged edges from a fixed seed, so a piece tears the same way every time. */
private data class Torn(val seed: Int, val sides: Boolean = true) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = Random(seed)
        val step = with(density) { 7.dp.toPx() }; val amp = with(density) { 2.5.dp.toPx() }
        val w = size.width; val h = size.height
        fun jag() = r.nextFloat() * amp
        fun next() = step * (0.5f + r.nextFloat())
        val p = Path()
        var x = 0f; var y = 0f
        p.moveTo(0f, jag())
        while (x < w) { x = min(w, x + next()); p.lineTo(x, jag()) }
        while (y < h) { y = min(h, y + next()); p.lineTo(if (sides) w - jag() else w, y) }
        while (x > 0f) { x = max(0f, x - next()); p.lineTo(x, h - jag()) }
        while (y > 0f) { y = max(0f, y - next()); p.lineTo(if (sides) jag() else 0f, y) }
        p.close()
        return Outline.Generic(p)
    }
}

private object Starburst : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = Offset(size.width / 2, size.height / 2); val outer = size.minDimension / 2; val inner = outer * 0.82f; val n = 18
        val p = Path()
        for (i in 0 until n * 2) {
            val a = PI.toFloat() * i / n - PI.toFloat() / 2; val r = if (i % 2 == 0) outer else inner
            if (i == 0) p.moveTo(c.x + cos(a) * r, c.y + sin(a) * r) else p.lineTo(c.x + cos(a) * r, c.y + sin(a) * r)
        }
        p.close()
        return Outline.Generic(p)
    }
}

private object Heart : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height
        return Outline.Generic(Path().apply {
            moveTo(0.5f * w, 0.3f * h)
            cubicTo(0.5f * w, 0.15f * h, 0.38f * w, 0.02f * h, 0.25f * w, 0.02f * h)
            cubicTo(0.1f * w, 0.02f * h, 0f, 0.14f * h, 0f, 0.3f * h)
            cubicTo(0f, 0.55f * h, 0.25f * w, 0.72f * h, 0.5f * w, 0.98f * h)
            cubicTo(0.75f * w, 0.72f * h, w, 0.55f * h, w, 0.3f * h)
            cubicTo(w, 0.14f * h, 0.9f * w, 0.02f * h, 0.75f * w, 0.02f * h)
            cubicTo(0.62f * w, 0.02f * h, 0.5f * w, 0.15f * h, 0.5f * w, 0.3f * h)
            close()
        })
    }
}

/** Washi tape: a strip with zigzag ends. */
private object Zigzag : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height; val t = h / 6; val d = h * 0.14f
        return Outline.Generic(Path().apply {
            moveTo(0f, 0f); lineTo(w, 0f)
            for (i in 0 until 6) lineTo(if (i % 2 == 0) w - d else w, t * (i + 1))
            lineTo(0f, h)
            for (i in 5 downTo 0) lineTo(if (i % 2 == 0) d else 0f, t * i)
            close()
        })
    }
}

/** A postage stamp's perforated edge. */
private object Perforated : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val hole = with(density) { 2.2.dp.toPx() }; val gap = hole * 2.6f
        val holes = Path()
        var x = gap / 2
        while (x < size.width) { holes.addOval(Rect(Offset(x, 0f), hole)); holes.addOval(Rect(Offset(x, size.height), hole)); x += gap }
        var y = gap / 2
        while (y < size.height) { holes.addOval(Rect(Offset(0f, y), hole)); holes.addOval(Rect(Offset(size.width, y), hole)); y += gap }
        return Outline.Generic(Path().apply { op(Path().apply { addRect(Rect(Offset.Zero, size)) }, holes, PathOperation.Difference) })
    }
}

/** A luggage tag: clipped corners on the left and a hole for the string. */
private object TagShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height; val c = h * 0.32f
        val body = Path().apply { moveTo(c, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(c, h); lineTo(0f, h - c); lineTo(0f, c); close() }
        val hole = Path().apply { addOval(Rect(Offset(c * 0.8f, h / 2), h * 0.09f)) }
        return Outline.Generic(Path().apply { op(body, hole, PathOperation.Difference) })
    }
}

/** A speech bubble with its tail at the bottom left. */
private object Bubble : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height * 0.8f
        val round = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(h * 0.4f))) }
        val tail = Path().apply { moveTo(w * 0.2f, h - 2f); lineTo(w * 0.12f, size.height); lineTo(w * 0.38f, h - 2f); close() }
        return Outline.Generic(Path().apply { op(round, tail, PathOperation.Union) })
    }
}
