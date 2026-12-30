package io.github.luffy016.roottoreal.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Motion and surface effects. Everything here is drawn in the layer/draw phase (no recomposition per frame),
// keeps to one hue per look, and stands still when the system asks for reduced motion.

/**
 * Continuous ("squircle") corners: the curve eases into the straight edge instead of meeting it at a hard tangent.
 * [radius] is the visual size, matching a rounded corner of the same radius.
 */
data class ContinuousShape(val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height
        val p = min(with(density) { radius.toPx() } * 1.28f, min(w, h) / 2)
        val k = 0.33f * p // control points sit closer to the corner than a circle's: smoother start, same visual size
        val path = Path().apply {
            moveTo(p, 0f); lineTo(w - p, 0f); cubicTo(w - k, 0f, w, k, w, p)
            lineTo(w, h - p); cubicTo(w, h - k, w - k, h, w - p, h)
            lineTo(p, h); cubicTo(k, h, 0f, h - k, 0f, h - p)
            lineTo(0f, p); cubicTo(0f, k, k, 0f, p, 0f); close()
        }
        return Outline.Generic(path)
    }
}

/** A visible ring while keyboard focus is here (desktop, keyboards, switch access); touch never shows it. */
fun Modifier.focusRing(source: MutableInteractionSource, shape: Shape, width: Dp = 2.dp): Modifier = composed {
    val focused by source.collectIsFocusedAsState()
    if (focused) border(width, Gold, shape) else this
}

/**
 * Tilts toward the finger in 3D and springs back on release; [depth] layers (0 = back, 1 = front) slide apart a little,
 * so stacked glass separates like an exploded view. Doesn't consume touches, so scrolling still works.
 */
class Tilt { internal val x = Animatable(0f); internal val y = Animatable(0f) }

fun Modifier.tilt(t: Tilt, maxDegrees: Float = 8f): Modifier = composed {
    val still = rememberReducedMotion()
    if (still) return@composed this
    pointerInput(t) {
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                fun aim(o: Offset) = launch {
                    launch { t.x.animateTo(((o.x / size.width) - 0.5f) * 2f, spring(stiffness = Spring.StiffnessMediumLow)) }
                    t.y.animateTo(((o.y / size.height) - 0.5f) * 2f, spring(stiffness = Spring.StiffnessMediumLow))
                }
                aim(down.position)
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull() ?: break
                    if (!c.pressed) break
                    aim(c.position)
                }
                launch { t.x.animateTo(0f, spring(dampingRatio = 0.5f)) }
                launch { t.y.animateTo(0f, spring(dampingRatio = 0.5f)) }
            }
        }
    }.graphicsLayer {
        rotationY = t.x.value * maxDegrees; rotationX = -t.y.value * maxDegrees; cameraDistance = 12f * density
    }
}

/** One layer of a tilted stack: moves with the tilt by [depth] (negative = behind, positive = in front). */
fun Modifier.depth(t: Tilt, depth: Float): Modifier = graphicsLayer {
    translationX = t.x.value * depth * 10.dp.toPx(); translationY = t.y.value * depth * 10.dp.toPx()
}

/** Shakes sideways once each time [trigger] goes up: "something's missing here". */
fun Modifier.shake(trigger: Int): Modifier = composed {
    val x = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) for (v in listOf(12f, -10f, 8f, -6f, 3f, 0f)) x.animateTo(v, tween(45))
    }
    graphicsLayer { translationX = x.value.dp.toPx() }
}

/** Content scrolling sideways fades out at the edges instead of being cut off. */
fun Modifier.fadeEdges(width: Dp = 24.dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val f = width.toPx() / size.width
    drawRect(Brush.horizontalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** Breaks out of the list's side padding to reach the screen edges. */
fun Modifier.fullBleed(side: Dp): Modifier = layout { m, c ->
    val extra = (side * 2).roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

/** A soft light that drifts slowly behind a hero, in the look's own hue. */
@Composable
fun AmbientLight(modifier: Modifier) {
    val still = rememberReducedMotion()
    val drift = if (still) null else rememberInfiniteTransition(label = "ambient").animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    val hue = Gold; val bg = Background
    Canvas(modifier) {
        val d = drift?.value ?: 0.5f
        drawRect(Brush.verticalGradient(listOf(hue.copy(alpha = 0.16f), bg)))
        drawRect(Brush.radialGradient(listOf(hue.copy(alpha = 0.32f), Color.Transparent), Offset(size.width * (0.2f + 0.5f * d), size.height * 0.15f), size.width * 0.7f))
        drawRect(Brush.radialGradient(listOf(hue.copy(alpha = 0.14f), Color.Transparent), Offset(size.width * (0.9f - 0.4f * d), size.height * 0.85f), size.width * 0.5f))
    }
}

/** Frosted glass on a coloured background: translucent fill, a light top edge and a hairline border. */
fun Modifier.glass(shape: Shape, strength: Float = 1f): Modifier = composed {
    val light = !Looks.look.dark
    clip(shape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = (if (light) 0.72f else 0.10f) * strength), Color.White.copy(alpha = (if (light) 0.48f else 0.04f) * strength))))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (light) 0.9f else 0.22f), Color.White.copy(alpha = if (light) 0.4f else 0.04f))), shape)
}

/** The moving sheen of a placeholder. */
@Composable
fun shimmer(): Brush {
    val still = rememberReducedMotion()
    val x = if (still) null else rememberInfiniteTransition(label = "shimmer").animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "sheen")
    val base = Border.copy(alpha = 0.6f); val hi = Border.copy(alpha = 1f)
    val p = (x?.value ?: 0.5f) * 800f
    return Brush.linearGradient(listOf(base, hi, base), start = Offset(p - 300f, 0f), end = Offset(p, 120f))
}

/** Grey shapes in the layout's place while it loads, so the screen doesn't jump when it arrives. */
@Composable
fun SkeletonList(modifier: Modifier, rows: Int = 5) {
    val b = shimmer()
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Box(Modifier.fillMaxWidth().height(160.dp).clip(ContinuousShape(Radius.Large)).background(b))
        repeat(rows) {
            Box(Modifier.padding(top = 16.dp).fillMaxWidth(0.55f).height(16.dp).clip(ContinuousShape(Radius.Small)).background(b))
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(48.dp).clip(ContinuousShape(Radius.Medium)).background(b))
        }
    }
}

/** A number (or short text) that pops in from below when it changes. */
@Composable
fun PopText(text: String, style: TextStyle, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    AnimatedContent(text, modifier, transitionSpec = {
        (slideInVertically(spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)) { it / 2 } + fadeIn(tween(160))) togetherWith
            (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(120)))
    }, label = "pop") { Text(it, style = style, color = color, maxLines = 1) }
}

/** A heading whose words rise in one after another, once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RevealText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion()
    FlowRow(modifier, horizontalArrangement = Arrangement.Center) {
        text.split(' ').forEachIndexed { i, w ->
            val p = remember { Animatable(if (still) 1f else 0f) }
            LaunchedEffect(Unit) { if (!still) { delay(80L * i); p.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)) } }
            Text("$w ", style = style, modifier = Modifier.graphicsLayer { alpha = p.value.coerceIn(0f, 1f); translationY = (1f - p.value) * 12.dp.toPx() })
        }
    }
}

/** Button text: always one line; long labels end in "…" instead of wrapping. */
@Composable
fun Label(text: String, color: Color = Color.Unspecified) = Text(text, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)

/** A short confetti burst from the top centre each time [burst] goes up, in shades of the look's highlight. */
@Composable
fun Confetti(burst: Int, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion()
    val p = remember { Animatable(1f) }
    LaunchedEffect(burst) { if (burst > 0 && !still) { p.snapTo(0f); p.animateTo(1f, tween(1400, easing = LinearEasing)) } }
    if (p.value >= 1f) return
    val hue = Gold; val done = Emerald
    val bits = remember(burst) { val r = Random(burst); List(70) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    Canvas(modifier.fillMaxSize()) {
        val t = p.value
        bits.forEachIndexed { i, (a, s, c) ->
            val angle = (-PI / 2 + (a - 0.5) * PI * 0.9).toFloat()
            val speed = size.height * (0.55f + 0.6f * s)
            val x = size.width / 2 + cos(angle) * speed * t
            val y = size.height * 0.12f + sin(angle) * speed * t + 1.1f * size.height * t * t
            val color = (if (i % 4 == 0) done else hue).copy(alpha = (1f - t) * (0.6f + 0.4f * c))
            drawRect(color, Offset(x, y), Size(6.dp.toPx(), (4 + 6 * c).dp.toPx()))
        }
    }
}
