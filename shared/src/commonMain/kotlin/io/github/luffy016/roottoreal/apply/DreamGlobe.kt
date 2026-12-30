@file:OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.apply.Tracker
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.ui.Background
import io.github.luffy016.roottoreal.ui.Numeral
import io.github.luffy016.roottoreal.ui.fullBleed
import io.github.luffy016.roottoreal.ui.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Each opening of the tracker gets a new number, and the globe spins once per number: on launch, on switching to the
 * tracker, and on coming back to the app after a while. Moving between the tracker's own tabs doesn't replay it.
 */
internal object Intro {
    private var n = 0
    fun next() = ++n
    /** The number the globe last spun for. */
    var played = 0
    /** When the app last went to the background; 0 once that's been counted. */
    var away = 0L
}
internal val LocalIntro = compositionLocalOf { 0 }

private const val LON = 48
private const val LAT = 24
private const val DEG = (PI / 180).toFloat()
/** How far the globe leans to bring the pin up; less than the full latitude, so the pin sits a little above centre. */
private const val LEAN = 0.75f
// Sunlight from the upper left, a little in front of the globe (a unit vector).
private const val LX = -0.35f
private const val LY = 0.35f
private const val LZ = 0.87f
private val Space = Color(0xFF060814)
private val Ocean = Color(0xFF0B0A32)
private val Air = Color(0xFF7DB4FF)
private val PinRed = Color(0xFFE5484D)
/** Fast start, long glide: a spin that settles rather than stops. */
private val Spin = CubicBezierEasing(0.12f, 0.62f, 0.18f, 1f)
private val stars = Random(7).let { r -> List(130) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.4f + r.nextFloat(), 0.25f + 0.65f * r.nextFloat()) } }

/** A unit sphere as a grid (x east, y north, z towards the viewer at longitude 0), with where each point sits on the map. */
private class Sphere(texW: Int, texH: Int) {
    val n = (LON + 1) * (LAT + 1)
    val x = FloatArray(n)
    val y = FloatArray(n)
    val z = FloatArray(n)
    val tex = List(n) { k ->
        val i = k / (LON + 1); val j = k % (LON + 1)
        val lat = (90f - 180f * i / LAT) * DEG; val lon = (-180f + 360f * j / LON) * DEG
        x[k] = cos(lat) * sin(lon); y[k] = sin(lat); z[k] = cos(lat) * cos(lon)
        Offset(texW * j / LON.toFloat(), texH * i / LAT.toFloat())
    }
}

/** The globe turned so [lon]/[lat] (degrees) faces the viewer: a point becomes (x right, y up, z towards the viewer). */
private class View(lon: Float, lat: Float) {
    val ca = cos(lon * DEG); val sa = -sin(lon * DEG); val cb = cos(lat * DEG); val sb = sin(lat * DEG)
    inline fun <T> turn(x: Float, y: Float, z: Float, out: (Float, Float, Float) -> T): T {
        val x1 = x * ca + z * sa
        val z1 = -x * sa + z * ca
        return out(x1, y * cb - z1 * sb, y * sb + z1 * cb)
    }
    fun turnLatLon(lat: Float, lon: Float) = turn(cos(lat * DEG) * sin(lon * DEG), sin(lat * DEG), cos(lat * DEG) * cos(lon * DEG)) { x, y, z -> floatArrayOf(x, y, z) }
}

private var earthCache: ImageBitmap? = null

/** The NASA Blue Marble map (public domain), decoded once, off the main thread. */
@Composable
private fun earthTexture(): ImageBitmap? = produceState(earthCache) {
    if (value == null) value = withContext(Dispatchers.Default) { runCatching { Res.readBytes("files/earth.webp").decodeToImageBitmap() }.getOrNull() }?.also { earthCache = it }
}.value

/**
 * The tracker opens on Earth: it spins in, slows down over the user's destination and a pin drops onto it.
 * Tapping the globe flies to the next country on the dream board. Already landed under reduced motion.
 */
@Composable
internal fun GlobeHero(t: Tracker) {
    val chosen = Dream.chosen(t)
    val lead = leadKey(t)
    var at by remember(chosen.joinToString { it.code }) { mutableIntStateOf(chosen.indexOfFirst { "c:${it.code}" == lead }.coerceAtLeast(0)) }
    val dest = chosen[at.coerceIn(chosen.indices)]
    val earth = earthTexture()
    val still = rememberReducedMotion()
    val intro = LocalIntro.current
    val play = remember { !still && Intro.played != intro }
    val yaw = remember { Animatable(if (play) dest.lon + 450f else dest.lon) }
    val pitch = remember { Animatable(if (play) 10f else dest.lat * LEAN) }
    val drop = remember { Animatable(if (play) 1f else 0f) }
    val ripple = remember { Animatable(1f) }
    val grow = remember { Animatable(if (play) 0f else 1f) }
    var flights by remember { mutableIntStateOf(0) }
    var handled by remember { mutableIntStateOf(0) }

    LaunchedEffect(intro, flights, dest.code, earth != null) {
        if (earth == null) return@LaunchedEffect // spin only once there's a planet to see
        val fresh = Intro.played != intro
        Intro.played = intro
        val tapped = flights != handled
        handled = flights
        if (still || !fresh && !tapped) {
            yaw.snapTo(dest.lon); pitch.snapTo(dest.lat * LEAN); drop.snapTo(0f); ripple.snapTo(1f); grow.snapTo(1f)
            return@LaunchedEffect
        }
        coroutineScope {
            // Always most of a turn, west to east like the real Earth, ending on the destination.
            var end = dest.lon
            while (end > yaw.value - 270f) end -= 360f
            drop.snapTo(1f); ripple.snapTo(1f)
            launch { grow.animateTo(1f, tween(900, easing = LinearOutSlowInEasing)) }
            launch { pitch.animateTo(dest.lat * LEAN, tween(2100, easing = Spin)) }
            launch { yaw.animateTo(end, tween(2100, easing = Spin)) }
            delay(1650)
            launch { drop.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 380f)) }
            delay(260)
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(900, easing = LinearOutSlowInEasing))
        }
    }

    val paint = remember(earth) { earth?.let { Paint().apply { shader = ImageShader(it); isAntiAlias = true } } }
    val sphere = remember(earth) { earth?.let { Sphere(it.width, it.height) } }
    val bg = Background
    Box(Modifier.fullBleed(16.dp).fillMaxWidth().height(470.dp)
        .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = if (chosen.size > 1) "Fly to your next destination" else "Spin the globe") {
            at = (at + 1) % chosen.size; flights++
        }) {
        // Deep space that fades into the page above and below, with a fixed scatter of stars.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(0f to bg, 0.14f to Space, 0.72f to Space, 1f to bg))
            stars.forEach { (x, y, r, a) -> drawCircle(Color.White.copy(alpha = a * (1f - y * 0.6f)), r.dp.toPx(), Offset(x * size.width, (0.06f + y * 0.7f) * size.height)) }
        }
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Globe with a pin on ${dest.place}, ${dest.country}" }.graphicsLayer {
            val g = grow.value; alpha = g; scaleX = 0.86f + 0.14f * g; scaleY = scaleX; transformOrigin = TransformOrigin(0.5f, 200f / 470f)
        }) {
            if (paint == null || sphere == null) return@Canvas
            val c = Offset(size.width / 2, 200.dp.toPx())
            val r = min(size.width * 0.4f, 156.dp.toPx())
            val view = View(yaw.value, pitch.value)
            // The air: a glow round the edge, then the planet, its rim and the sun's glint on the oceans.
            drawCircle(Brush.radialGradient(0f to Color.Transparent, 0.8f to Air.copy(alpha = 0.42f), 1f to Color.Transparent, center = c, radius = r * 1.25f), r * 1.25f, c)
            drawCircle(Ocean, r, c)
            earth(sphere, paint, view, c, r)
            drawCircle(Brush.radialGradient(0.72f to Color.Transparent, 1f to Air.copy(alpha = 0.38f), center = c, radius = r), r, c)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent), center = c + Offset(-0.35f * r, -0.4f * r), radius = 0.7f * r), r, c)
            val (px, py, pz) = view.turnLatLon(dest.lat, dest.lon)
            if (pz > 0f) {
                val tip = Offset(c.x + px * r, c.y - py * r)
                val rp = ripple.value
                if (rp < 1f) {
                    val rad = (10f + 36f * rp).dp.toPx(); val flat = max(0.25f, pz)
                    drawOval(Color.White.copy(alpha = 0.75f * (1f - rp)), Offset(tip.x - rad, tip.y - rad * flat), Size(rad * 2, rad * 2 * flat), style = Stroke(2.dp.toPx()))
                }
                pin(tip, drop.value)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).graphicsLayer { alpha = 1f - drop.value.coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally) {
            Crossfade(dest, label = "destination") { d ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d.place, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                    Text(d.country, style = Numeral.copy(fontSize = 40.sp, lineHeight = 48.sp), color = Color.White, maxLines = 1)
                }
            }
            if (chosen.size > 1) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chosen.indices.forEach { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == at) 0.95f else 0.3f))) }
            }
        }
    }
}

/** The map wrapped round the sphere: only the triangles facing the viewer, shaded by the sun at each corner. */
private fun DrawScope.earth(s: Sphere, paint: Paint, view: View, c: Offset, r: Float) {
    val pos = ArrayList<Offset>(s.n)
    val shade = ArrayList<Color>(s.n)
    for (k in 0 until s.n) view.turn(s.x[k], s.y[k], s.z[k]) { x, y, z ->
        pos += Offset(c.x + x * r, c.y - y * r)
        val l = min(1f, 0.16f + 0.95f * max(0f, x * LX + y * LY + z * LZ))
        shade += Color(l, l, l)
    }
    val idx = ArrayList<Int>(LON * LAT * 3)
    // This winding runs anticlockwise on screen when a triangle faces the viewer; the far side is never drawn.
    fun tri(a: Int, b: Int, d: Int) {
        val p = pos[a]; val q = pos[b]; val w = pos[d]
        if ((q.x - p.x) * (w.y - p.y) - (q.y - p.y) * (w.x - p.x) < 0f) { idx += a; idx += b; idx += d }
    }
    for (i in 0 until LAT) for (j in 0 until LON) {
        val k = i * (LON + 1) + j
        tri(k, k + LON + 1, k + 1); tri(k + 1, k + LON + 1, k + LON + 2)
    }
    if (idx.isEmpty()) return
    drawIntoCanvas { it.drawVertices(Vertices(VertexMode.Triangles, pos, s.tex, shade, idx), BlendMode.Modulate, paint) }
}

/** A map pin standing on [tip]. [drop]: 1 = high above, 0 = landed, below 0 = squashed as it hits (the spring's overshoot). */
private fun DrawScope.pin(tip: Offset, drop: Float) {
    val h = 34.dp.toPx(); val rr = h * 0.31f
    val near = 1f - drop.coerceIn(0f, 1f)
    drawOval(Color.Black.copy(alpha = 0.45f * near), Offset(tip.x - rr * 0.9f, tip.y - rr * 0.28f), Size(rr * 1.8f, rr * 0.56f))
    val squash = min(0f, drop)
    val lift = max(0f, drop) * 180.dp.toPx()
    withTransform({ translate(0f, -lift); scale(1f - squash * 0.6f, 1f + squash * 0.9f, tip) }) {
        val cy = tip.y - h + rr
        val body = Path().apply {
            moveTo(tip.x, tip.y)
            cubicTo(tip.x - rr * 0.25f, tip.y - h * 0.22f, tip.x - rr, cy + rr * 0.75f, tip.x - rr, cy)
            arcTo(Rect(tip.x - rr, cy - rr, tip.x + rr, cy + rr), 180f, 180f, false)
            cubicTo(tip.x + rr, cy + rr * 0.75f, tip.x + rr * 0.25f, tip.y - h * 0.22f, tip.x, tip.y)
            close()
        }
        drawPath(body, Brush.linearGradient(listOf(Color(0xFFFF8589), PinRed, Color(0xFFA8222A)), Offset(tip.x - rr, cy - rr), Offset(tip.x + rr, tip.y)))
        drawCircle(Color.White, rr * 0.38f, Offset(tip.x, cy))
        drawCircle(Color.White.copy(alpha = 0.35f), rr * 0.2f, Offset(tip.x - rr * 0.5f, cy - rr * 0.5f))
    }
}
