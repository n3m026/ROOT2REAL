@file:OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.apply.Tracker
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.oxanium
import io.github.luffy016.roottoreal.ui.Background
import io.github.luffy016.roottoreal.ui.fullBleed
import io.github.luffy016.roottoreal.ui.grouped
import io.github.luffy016.roottoreal.ui.rememberReducedMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Each opening of the tracker gets a new number, and the globe flies in once per number: on launch, on switching to
 * the tracker, and on coming back to the app after a while. Moving between the tracker's own tabs doesn't replay it.
 */
internal object Intro {
    private var n = 0
    fun next() = ++n
    /** The number the globe last flew in for. */
    var played = 0
    /** When the app last went to the background; 0 once that's been counted. */
    var away = 0L
}
internal val LocalIntro = compositionLocalOf { 0 }

private const val LON = 64
private const val LAT = 32
private const val DEG = (PI / 180).toFloat()
/** How far the globe leans to bring the pin up; less than the full latitude, so the pin sits a little above centre. */
private const val LEAN = 0.8f
/** The camera starts at the Moon's distance (in Earth radii) and ends close enough for Earth to fill the frame. */
private const val FAR = 61.34f
private const val NEAR = 2.35f
private const val EARTH_KM = 6371f
/** The sun swings from behind the planet (a sunrise on the way in) to over the viewer's left shoulder. */
private const val SUN_START = -160f
private const val SUN_END = -40f
private const val SUN_UP = 20f
private const val HERO = 520f
private const val CENTRE = 240f

private val Space = Color(0xFF04060D)
private val NightSide = Color(0xFF03040A)
private val Air = Color(0xFF6FB2FF)
private val Hud = Color(0xFF7FE9FF)
private val Locked = Color(0xFFFFC14D)
internal val PinRed = Color(0xFFE5484D)
/** Fast start, long glide: turns that settle rather than stop. */
private val Glide = CubicBezierEasing(0.12f, 0.62f, 0.18f, 1f)
/** The approach: hangs back a moment after the warp, rushes in, then eases into orbit. */
private val Rush = CubicBezierEasing(0.5f, 0f, 0.1f, 1f)
private val stars = Random(7).let { r -> List(150) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.4f + r.nextFloat(), 0.25f + 0.65f * r.nextFloat()) } }

/** A unit sphere as a grid (x east, y north, z towards the viewer at longitude 0), with where each point sits on both maps. */
private class Sphere(dayW: Int, dayH: Int, nightW: Int, nightH: Int) {
    val n = (LON + 1) * (LAT + 1)
    val x = FloatArray(n)
    val y = FloatArray(n)
    val z = FloatArray(n)
    val day = List(n) { k ->
        val i = k / (LON + 1); val j = k % (LON + 1)
        val lat = (90f - 180f * i / LAT) * DEG; val lon = (-180f + 360f * j / LON) * DEG
        x[k] = cos(lat) * sin(lon); y[k] = sin(lat); z[k] = cos(lat) * cos(lon)
        Offset(dayW * j / LON.toFloat(), dayH * i / LAT.toFloat())
    }
    val night = List(n) { k -> Offset(nightW * (k % (LON + 1)) / LON.toFloat(), nightH * (k / (LON + 1)) / LAT.toFloat()) }
}

/** The camera: [lon]/[lat] (degrees) face it from [dist] Earth radii away, through a lens of focal length [f] px, centred on [c]. */
private class Camera(lon: Float, lat: Float, val dist: Float, val f: Float, val c: Offset) {
    val ca = cos(lon * DEG); val sa = -sin(lon * DEG); val cb = cos(lat * DEG); val sb = sin(lat * DEG)
    /** Earth's outline on screen. */
    val radius = f / sqrt(dist * dist - 1f)
    /** Points with z above this are on the near side of the horizon. */
    val horizon = 1f / dist
    inline fun <T> turn(x: Float, y: Float, z: Float, out: (Float, Float, Float) -> T): T {
        val x1 = x * ca + z * sa
        val z1 = -x * sa + z * ca
        return out(x1, y * cb - z1 * sb, y * sb + z1 * cb)
    }
    inline fun <T> turnLatLon(lat: Float, lon: Float, out: (Float, Float, Float) -> T): T =
        turn(cos(lat * DEG) * sin(lon * DEG), sin(lat * DEG), cos(lat * DEG) * cos(lon * DEG), out)
    fun screen(x: Float, y: Float, z: Float): Offset { val k = f / (dist - z); return Offset(c.x + x * k, c.y - y * k) }
}

/** Everything that moves in the shot. */
private class Shot(play: Boolean, d: Destination) {
    val dist = Animatable(ln(if (play) FAR else NEAR)) // log distance, so the zoom feels even all the way in
    val yaw = Animatable(if (play) d.lon + 400f else d.lon)
    val pitch = Animatable(if (play) 12f else d.lat * LEAN)
    val sun = Animatable(if (play) SUN_START else SUN_END)
    val warp = Animatable(if (play) 1f else 0f)
    val scan = Animatable(0f)
    val lock = Animatable(if (play) 0f else 1f)
    val drop = Animatable(if (play) 1f else 0f)
    val ripple = Animatable(1f)
    val title = Animatable(if (play) 0f else 1f)
    /** The destination on screen; it changes only once the old one's pin and title are out of sight. */
    var shown by mutableStateOf(d)

    suspend fun land(d: Destination) {
        shown = d
        dist.snapTo(ln(NEAR)); yaw.snapTo(d.lon); pitch.snapTo(d.lat * LEAN); sun.snapTo(SUN_END); warp.snapTo(0f)
        scan.snapTo(0f); lock.snapTo(1f); drop.snapTo(0f); ripple.snapTo(1f); title.snapTo(1f)
    }

    /** From the Moon's distance: out of warp, rush in while the planet turns and the sun comes up, lock on, drop the pin. */
    suspend fun approach(d: Destination) {
        hide(); shown = d
        dist.snapTo(ln(FAR)); yaw.snapTo(d.lon + 400f); pitch.snapTo(12f); sun.snapTo(SUN_START); warp.snapTo(1f)
        coroutineScope {
            launch { warp.animateTo(0f, tween(1100, easing = LinearOutSlowInEasing)) }
            launch { dist.animateTo(ln(NEAR), tween(3000, easing = Rush)) }
            launch { yaw.animateTo(d.lon, tween(2900, easing = Glide)) }
            launch { pitch.animateTo(d.lat * LEAN, tween(2900, easing = Glide)) }
            launch { delay(200); sun.animateTo(SUN_END, tween(2500, easing = FastOutSlowInEasing)) }
            launch { delay(1100); scan.animateTo(1f, tween(900, easing = LinearEasing)) }
            delay(2200)
            lock.animateTo(1f, tween(650, easing = LinearOutSlowInEasing))
            touchDown()
        }
    }

    /** To another destination: pull back, swing round the shorter way, push in, lock on. */
    suspend fun hop(d: Destination) {
        hide(); shown = d
        val turn = ((d.lon - yaw.value) % 360f + 540f) % 360f - 180f
        coroutineScope {
            launch { warp.animateTo(0f, tween(400)) }
            launch { sun.animateTo(SUN_END, tween(1700, easing = FastOutSlowInEasing)) }
            launch { dist.animateTo(ln(4.4f), tween(700, easing = FastOutSlowInEasing)); dist.animateTo(ln(NEAR), tween(1000, easing = FastOutSlowInEasing)) }
            launch { yaw.animateTo(yaw.value + turn, tween(1700, easing = FastOutSlowInEasing)) }
            launch { pitch.animateTo(d.lat * LEAN, tween(1700, easing = FastOutSlowInEasing)) }
            launch { delay(500); scan.animateTo(1f, tween(800, easing = LinearEasing)) }
            delay(1150)
            lock.animateTo(1f, tween(550, easing = LinearOutSlowInEasing))
            touchDown()
        }
    }

    private suspend fun hide() { scan.snapTo(0f); lock.snapTo(0f); drop.snapTo(1f); ripple.snapTo(1f); title.snapTo(0f) }

    private suspend fun CoroutineScope.touchDown() {
        launch { drop.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 380f)) }
        delay(260)
        launch { ripple.snapTo(0f); ripple.animateTo(1f, tween(1000, easing = LinearOutSlowInEasing)) }
        title.animateTo(1f, tween(700, easing = LinearOutSlowInEasing))
    }
}

private var mapsCache: Pair<ImageBitmap, ImageBitmap>? = null

/** NASA's Blue Marble (day) and Earth at Night (city lights), both public domain; decoded once, off the main thread. */
@Composable
private fun earthMaps(): Pair<ImageBitmap, ImageBitmap>? = produceState(mapsCache) {
    if (value == null) value = withContext(Dispatchers.Default) {
        runCatching { Res.readBytes("files/earth.webp").decodeToImageBitmap() to Res.readBytes("files/earth_night.webp").decodeToImageBitmap() }.getOrNull()
    }?.also { mapsCache = it }
}.value

/**
 * The tracker opens like a film: out of warp at the Moon's distance, the camera rushes at Earth while it turns and the
 * sun rises over it (city lights on the night side), a scan sweeps the surface, a reticle locks onto the destination
 * and a pin drops on it. A HUD reads out the altitude and the coordinates. Tapping flies to the next country on the
 * board. Already landed under reduced motion.
 */
@Composable
internal fun GlobeHero(t: Tracker) {
    val chosen = Dream.chosen(t)
    val lead = leadKey(t)
    var at by remember(chosen.joinToString { it.code }, lead) { mutableIntStateOf(chosen.indexOfFirst { "c:${it.code}" == lead }.coerceAtLeast(0)) }
    val dest = chosen[at.coerceIn(chosen.indices)]
    val maps = earthMaps()
    val still = rememberReducedMotion()
    val intro = LocalIntro.current
    val shot = remember { Shot(!still && Intro.played != intro, dest) }
    var flights by remember { mutableIntStateOf(0) }
    var handled by remember { mutableIntStateOf(0) }

    LaunchedEffect(intro, flights, dest.code, maps != null) {
        if (maps == null) return@LaunchedEffect // fly only once there's a planet to see
        val fresh = Intro.played != intro
        Intro.played = intro
        val tapped = flights != handled
        handled = flights
        when {
            still || !fresh && !tapped -> shot.land(dest)
            fresh -> shot.approach(dest)
            else -> shot.hop(dest)
        }
    }

    val sphere = remember(maps) { maps?.let { (d, n) -> Sphere(d.width, d.height, n.width, n.height) } }
    val paints = remember(maps) {
        maps?.let { (d, n) -> Paint().apply { shader = ImageShader(d); isAntiAlias = true } to Paint().apply { shader = ImageShader(n); blendMode = BlendMode.Plus } }
    }
    val ox = FontFamily(hudFont(500), hudFont(700))
    val hud = TextStyle(fontFamily = ox, fontWeight = FontWeight(500), fontSize = 11.sp, letterSpacing = 1.5.sp, color = Hud)
    val measurer = rememberTextMeasurer()
    val bg = Background
    Box(Modifier.fullBleed(16.dp).fillMaxWidth().height(HERO.dp)
        .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = if (chosen.size > 1) "Fly to your next destination" else "Fly in again") {
            at = (at + 1) % chosen.size; flights++
        }) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Earth, zooming in on ${dest.place}, ${dest.country}" }) {
            val d = shot.shown
            val c = Offset(size.width / 2, CENTRE.dp.toPx())
            val near = min(size.width * 0.44f, 190.dp.toPx())
            val cam = Camera(shot.yaw.value, shot.pitch.value, exp(shot.dist.value), near * sqrt(NEAR * NEAR - 1f), c)
            val s = shot.sun.value * DEG; val e = SUN_UP * DEG
            val lx = sin(s) * cos(e); val ly = sin(e); val lz = cos(s) * cos(e)
            val closeness = ((ln(FAR) - shot.dist.value) / (ln(FAR) - ln(NEAR))).coerceIn(0f, 1f)

            // Deep space, fading into the page only at the very top and bottom so the HUD always sits on black.
            drawRect(Brush.verticalGradient(0f to bg, 0.07f to Space, 0.93f to Space, 1f to bg))
            starfield(c, shot.warp.value, closeness)
            if (sphere != null && paints != null) {
                val r = cam.radius
                drawCircle(Brush.radialGradient(0f to Color.Transparent, 0.83f to Air.copy(alpha = 0.45f), 1f to Color.Transparent, center = c, radius = r * 1.2f), r * 1.2f, c)
                drawCircle(NightSide, r, c)
                earth(sphere, paints.first, paints.second, cam, lx, ly, lz)
                drawCircle(Brush.radialGradient(0.75f to Color.Transparent, 1f to Air.copy(alpha = 0.3f), center = c, radius = r), r, c)
                if (lz > 0f) drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.13f * lz), Color.Transparent), center = c + Offset(lx, -ly) * (0.45f * r), radius = 0.7f * r), r, c)
                grid(cam, 0.16f - 0.11f * shot.lock.value)
                scanLine(c, r, shot.scan.value)
                flare(c, r, lx, ly, lz)
                cam.turnLatLon(d.lat, d.lon) { px, py, pz ->
                    if (pz > cam.horizon) {
                        val tip = cam.screen(px, py, pz)
                        val rp = shot.ripple.value
                        if (rp < 1f) {
                            val rad = (10f + 40f * rp).dp.toPx(); val flat = max(0.25f, pz)
                            drawOval(Locked.copy(alpha = 0.8f * (1f - rp)), Offset(tip.x - rad, tip.y - rad * flat), Size(rad * 2, rad * 2 * flat), style = Stroke(2.dp.toPx()))
                        }
                        reticle(tip, shot.lock.value, rp, measurer, hud)
                        if (shot.drop.value < 0.999f) pin(tip, shot.drop.value)
                    }
                }
            }
            readouts(measurer, hud, exp(shot.dist.value), d, shot.lock.value)
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 46.dp).graphicsLayer {
            alpha = shot.title.value; translationY = (1f - shot.title.value) * 10.dp.toPx()
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(shot.shown.place.uppercase(), style = hud.copy(letterSpacing = 3.sp), maxLines = 1)
            Text(shot.shown.country.uppercase(), style = TextStyle(fontFamily = ox, fontWeight = FontWeight(700), fontSize = 28.sp, letterSpacing = 5.sp, color = Color.White,
                shadow = Shadow(Hud.copy(alpha = 0.55f), blurRadius = 18f)), maxLines = 1)
            if (chosen.size > 1) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                chosen.indices.forEach { i -> Box(Modifier.size(14.dp, 2.dp).background(Hud.copy(alpha = if (i == at) 0.95f else 0.3f))) }
            }
        }
    }
}

@Composable
private fun hudFont(weight: Int) = Font(Res.font.oxanium, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Stars; coming out of warp they're streaks that shrink to points, and they drift outward as the camera closes in. */
private fun DrawScope.starfield(c: Offset, warp: Float, closeness: Float) {
    stars.forEach { (x, y, r, a) ->
        val d = Offset(x * size.width, (0.04f + y * 0.9f) * size.height) - c
        val p = c + d * (1f + 0.06f * closeness)
        val fade = a * (1f - y * 0.4f)
        if (warp > 0.02f) drawLine(Color.White.copy(alpha = fade), p - d * (0.5f * warp), p, strokeWidth = r.dp.toPx())
        else drawCircle(Color.White.copy(alpha = fade), r.dp.toPx(), p)
    }
}

/** The day map wrapped round the sphere and lit by the sun, then the city lights added where the sun has set. */
private fun DrawScope.earth(s: Sphere, day: Paint, night: Paint, cam: Camera, lx: Float, ly: Float, lz: Float) {
    val pos = ArrayList<Offset>(s.n)
    val lit = ArrayList<Color>(s.n)
    val dark = ArrayList<Color>(s.n)
    for (k in 0 until s.n) cam.turn(s.x[k], s.y[k], s.z[k]) { x, y, z ->
        pos += cam.screen(x, y, z)
        val d = x * lx + y * ly + z * lz
        val l = min(1f, 0.05f + max(0f, d) * 1.05f)
        lit += Color(l, l, l)
        val n = ((0.12f - d) / 0.3f).coerceIn(0f, 1f) // the lights come on across the twilight band
        dark += Color(n, n, n)
    }
    val idx = ArrayList<Int>(LON * LAT * 3)
    // This winding runs anticlockwise on screen when a triangle faces the camera; the far side is never drawn.
    fun tri(a: Int, b: Int, d: Int) {
        val p = pos[a]; val q = pos[b]; val w = pos[d]
        if ((q.x - p.x) * (w.y - p.y) - (q.y - p.y) * (w.x - p.x) < 0f) { idx += a; idx += b; idx += d }
    }
    for (i in 0 until LAT) for (j in 0 until LON) {
        val k = i * (LON + 1) + j
        tri(k, k + LON + 1, k + 1); tri(k + 1, k + LON + 1, k + LON + 2)
    }
    if (idx.isEmpty()) return
    drawIntoCanvas {
        it.drawVertices(Vertices(VertexMode.Triangles, pos, s.day, lit, idx), BlendMode.Modulate, day)
        it.drawVertices(Vertices(VertexMode.Triangles, pos, s.night, dark, idx), BlendMode.Modulate, night)
    }
}

/** A faint latitude/longitude grid on the near side: the HUD's read of the planet. */
private fun DrawScope.grid(cam: Camera, alpha: Float) {
    if (alpha <= 0.01f) return
    val color = Hud.copy(alpha = alpha); val line = Stroke(1.dp.toPx())
    fun trace(steps: Int, at: (Int) -> Offset) {
        val p = Path(); var pen = false
        for (i in 0..steps) {
            val (lat, lon) = at(i)
            cam.turnLatLon(lat, lon) { x, y, z ->
                if (z > cam.horizon) { val o = cam.screen(x, y, z); if (pen) p.lineTo(o.x, o.y) else p.moveTo(o.x, o.y); pen = true } else pen = false
            }
        }
        drawPath(p, color, style = line)
    }
    for (lat in -75..75 step 15) trace(72) { Offset(lat.toFloat(), -180f + it * 5f) }
    for (lon in -180 until 180 step 15) trace(36) { Offset(-90f + it * 5f, lon.toFloat()) }
}

/** One sweep of a scanning line down the planet. */
private fun DrawScope.scanLine(c: Offset, r: Float, scan: Float) {
    if (scan <= 0f || scan >= 1f) return
    val y = c.y - r + 2 * r * scan
    val half = sqrt(max(0f, r * r - (y - c.y) * (y - c.y)))
    val band = 44.dp.toPx()
    clipPath(Path().apply { addOval(Rect(c, r)) }) {
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Hud.copy(alpha = 0.18f)), startY = y - band, endY = y), Offset(c.x - r, y - band), Size(2 * r, band))
    }
    drawLine(Hud.copy(alpha = 0.75f), Offset(c.x - half, y), Offset(c.x + half, y), 1.5.dp.toPx())
}

/** The sun breaking over the edge of the planet: a glow, an anamorphic streak and a few lens ghosts. Gone once it's behind the camera. */
private fun DrawScope.flare(c: Offset, r: Float, lx: Float, ly: Float, lz: Float) {
    val k = ((0.25f - lz) / 0.9f).coerceIn(0f, 1f)
    if (k <= 0f) return
    val dir = Offset(lx, -ly).let { it / max(1e-3f, it.getDistance()) }
    val sun = c + dir * r
    val glow = 40.dp.toPx() + r * 0.35f
    drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = 0.95f * k), 0.25f to Color(0xFFBFE3FF).copy(alpha = 0.35f * k), 1f to Color.Transparent, center = sun, radius = glow), glow, sun)
    val w = size.width * 1.1f; val h = 3.dp.toPx()
    drawOval(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF9FD4FF).copy(alpha = 0.6f * k), Color.Transparent), startX = sun.x - w / 2, endX = sun.x + w / 2),
        Offset(sun.x - w / 2, sun.y - h / 2), Size(w, h))
    listOf(0.55f to 18f, 1.2f to 30f, 1.55f to 11f).forEach { (along, rad) ->
        drawCircle(Color(0xFF8FD0FF).copy(alpha = 0.07f * k), rad.dp.toPx(), sun + (c - sun) * along)
    }
}

/** Corner brackets closing in on the target; amber once locked, with a blinking "LOCKED" while the ripple spreads. */
private fun DrawScope.reticle(at: Offset, lock: Float, ripple: Float, measurer: TextMeasurer, style: TextStyle) {
    if (lock <= 0f) return
    val color = if (lock >= 1f) Locked else Hud.copy(alpha = 0.5f + 0.5f * lock)
    val half = (90f - 66f * lock).dp.toPx(); val arm = 9.dp.toPx(); val w = 2.dp.toPx()
    for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
        val corner = at + Offset(sx * half, sy * half)
        drawLine(color, corner, corner - Offset(sx * arm, 0f), w)
        drawLine(color, corner, corner - Offset(0f, sy * arm), w)
    }
    drawCircle(color.copy(alpha = 0.6f), half * 1.3f, at, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()), lock * 60.dp.toPx())))
    if (lock >= 1f && ripple < 1f && (ripple * 8).toInt() % 2 == 0) drawText(measurer, "LOCKED", at + Offset(half + 6.dp.toPx(), half - 6.dp.toPx()), style.copy(color = Locked))
}

/** Viewfinder corners, the altitude counting down to the planet, and the target's coordinates typing in once it's locked. */
private fun DrawScope.readouts(measurer: TextMeasurer, style: TextStyle, dist: Float, d: Destination, lock: Float) {
    val side = 14.dp.toPx(); val top = 40.dp.toPx(); val bottom = size.height - 40.dp.toPx()
    val arm = 18.dp.toPx(); val w = 1.5.dp.toPx(); val color = Hud.copy(alpha = 0.55f)
    for (right in listOf(false, true)) for (low in listOf(false, true)) {
        val corner = Offset(if (right) size.width - side else side, if (low) bottom else top)
        drawLine(color, corner, corner + Offset(if (right) -arm else arm, 0f), w)
        drawLine(color, corner, corner + Offset(0f, if (low) -arm else arm), w)
    }
    val y = top + 6.dp.toPx()
    drawText(measurer, "ALT ${grouped(((dist - 1f) * EARTH_KM).roundToInt())} KM", Offset(side + 8.dp.toPx(), y), style)
    val coords = "${degrees(d.lat, 'N', 'S')}  ${degrees(d.lon, 'E', 'W')}"
    val typed = if (lock < 0.3f) "--.--°  --.--°" else coords.take((coords.length * (lock - 0.3f) / 0.7f).roundToInt().coerceIn(1, coords.length))
    val text = measurer.measure(typed, style)
    drawText(text, topLeft = Offset(size.width - side - 8.dp.toPx() - text.size.width, y))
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

/** 52.52, 'N', 'S' -> "52.52°N"; -74.01, 'E', 'W' -> "74.01°W". */
internal fun degrees(v: Float, pos: Char, neg: Char): String {
    val c = (abs(v) * 100).roundToInt()
    return "${c / 100}.${(c % 100).toString().padStart(2, '0')}°${if (v >= 0) pos else neg}"
}
