package io.github.luffy016.roottoreal.apply

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.daysBetween
import io.github.luffy016.apply.overall
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.chalk
import io.github.luffy016.roottoreal.ui.fullBleed
import io.github.luffy016.roottoreal.ui.rememberReducedMotion
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.Font
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// A slate wall, whatever the look: chalk on it, prints pinned to it, lamps over it.
private val Slate = Color(0xFF1F2528)
private val SlateLow = Color(0xFF121618)
private val Chalk = Color(0xFFF2F1EC)
private val Beam = Color(0xFFFFF1D6)
private val PrintWhite = Color(0xFFF3F1EA)
private val Can = Color(0xFF0A0B0C)

/** What the wall is made of: its colour top to bottom, what's written on it ([glow]: chalk dust glows, marker doesn't), and how dark it gets away from the lamps. */
internal enum class Wall(val label: String, val top: Color, val bottom: Color, val ink: Color, val glow: Boolean, val dark: Float) {
    Chalkboard("Chalkboard", Slate, SlateLow, Chalk, true, 0.5f),
    Cork("Cork board", Color(0xFFB08458), Color(0xFF8A6238), Color(0xFF1C1712), false, 0.32f),
    Concrete("Concrete", Color(0xFF55585B), Color(0xFF36393B), Chalk, true, 0.45f),
    Brick("Brick", Color(0xFF7A3426), Color(0xFF4E2119), Chalk, true, 0.45f),
}
private val Tilts = listOf(-2f, 1.5f, 1f, -1.5f, 2f, -1f)
// Chalked up fresh every day: one at the top of the wall, another at the bottom.
private val Quotes = listOf("NO EXCUSES", "ONE FORM AT A TIME", "FAIL AGAIN. FAIL BETTER.", "THE WORLD IS WAITING", "KEEP MOVING", "BET ON YOURSELF", "MAKE THEM SAY YES", "GO FURTHER")
/** A lamp switching on: a couple of stutters, then it holds. */
private val Flicker = keyframes<Float> { durationMillis = 900; 0.7f at 70; 0.05f at 140; 0.9f at 220; 0.2f at 330; 0.85f at 420; 1f at 900 }

/** Wall units (the wall is 360 wide) and the chalk. Type is sized in wall units too, so the wall keeps its layout on any screen. */
private class Kit(val u: Dp, private val density: Density, private val font: FontFamily, val wall: Wall) {
    val ink = wall.ink
    fun sp(n: Float) = with(density) { (u * n).toSp() }
    fun px(n: Float) = with(density) { (u * n).toPx() }
    fun chalk(size: Float, alpha: Float = 0.92f, align: TextAlign = TextAlign.Start) = TextStyle(fontFamily = font, fontSize = sp(size), lineHeight = sp(size * 1.15f),
        letterSpacing = sp(size * 0.05f), color = ink.copy(alpha = alpha), textAlign = align, shadow = if (wall.glow) Shadow(ink.copy(alpha = 0.3f * alpha), blurRadius = px(2.5f)) else null)
}

/** A stretch of wall lit by its own lamps: [top] to [bottom] in wall units, lamps at [lamps] (x), its pool of light centred at [pool]. */
private class Spot(val top: Float, val bottom: Float, val lamps: List<Float>, val pool: Float)

/**
 * The vision board, a tab of its own: a dark wall with the dream pinned to it and chalked up like a travel wall.
 * The lead destination as a big print under the year, the other places and the user's own photos as smaller prints,
 * more places in grey, and the why, the countdown and the documents in chalk. Each stretch of wall has its own lamps,
 * which flicker on as it scrolls into view. Tapping does what it shows: a print moves to the top, a grey print joins the
 * board, the why and the countdown open their editors, the documents open, the big print opens the photos and places.
 * The user makes it theirs ([Board]): what the wall is made of, what hangs on it, their own notes, and where everything sits.
 */
@Composable
internal fun VisionBoard(t: Tracker, today: LocalDate, onDocs: () -> Unit, onEdit: () -> Unit) {
    var dating by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Note?>(null) }
    if (dating) PickDate(t.profile.semesterStart ?: today, onDismiss = { dating = false }) { d -> edit { it.withProfile(it.profile.copy(semesterStart = d)) } }
    if (why) WhyDialog { why = false }
    note?.let { NoteDialog(it) { note = null } }
    val chosen = Dream.chosen(t)
    val lead = leadKey(t)
    val hidden = Board.hidden
    // Everything but the big print, then an empty frame that adds a photo.
    val prints: List<String?> = (chosen.map { "c:${it.code}" } + Dream.own.map { "o:${it.id}" }).filter { it != lead } + null
    val more = if ("more" in hidden) emptyList() else DESTINATIONS.filter { d -> chosen.none { it.code == d.code } }.take(6)
    val day = today.toEpochDays().toInt()
    val (done, started, todo) = t.overall()
    val docs = done + started + todo
    val (ticked, boxes) = ticks(done, docs)
    val sent = t.unis.count { it.submitted != null || it.status in setOf("SUBMITTED", "INTERVIEW_TEST", "ACTION_NEEDED", "ADMITTED") }
    val days = t.profile.semesterStart?.let { daysBetween(today, it) }
    // The year it's all for: the semester start, else the intake ("WiSe 2027/28"), else this year.
    val year = t.profile.semesterStart?.year?.toString() ?: Regex("""\b20\d\d\b""").find(t.profile.targetIntake)?.value ?: today.year.toString()

    // Wall units, top to bottom: the lead, the prints and more places, then the documents and the last word.
    val s2 = 480f
    val gridTop = s2 + 64f
    val gridEnd = gridTop + (prints.size + 1) / 2 * 178f
    val moreTop = gridEnd + 8f
    val moreH = 44f + (more.size + 2) / 3 * 118f
    val s3 = (if (more.isEmpty()) gridEnd else moreTop + moreH) + 24f
    val end = s3 + 410f
    val spots = listOf(Spot(0f, s2, listOf(72f, 288f), 200f), Spot(s2, s3, listOf(90f, 270f), (s2 + s3) / 2), Spot(s3, end, listOf(180f), s3 + 190f))

    val still = rememberReducedMotion()
    val light = remember { List(3) { Animatable(if (still) 1f else 0f) } }
    val due = remember { mutableStateListOf(still, still, still) }
    repeat(3) { i -> LaunchedEffect(due[i]) { if (due[i] && light[i].value < 1f) light[i].animateTo(1f, Flicker) } }
    val window = LocalWindowInfo.current
    val font = FontFamily(Font(Res.font.chalk))
    val density = LocalDensity.current
    // The wall unit at the middle of the screen: where a new note goes.
    val mid = remember { floatArrayOf(200f) }
    if (Board.customising) CustomiseSheet(onEdit = onEdit) { quote ->
        note = Note("n" + io.github.luffy016.roottoreal.nowMs(), "", quote, if (quote) 30f else 60f, mid[0].coerceIn(20f, end - 120f))
    }

    PhotoAdder { busy, add ->
        BoxWithConstraints(Modifier.fullBleed(16.dp).fillMaxWidth()) {
            val k = Kit(minOf(maxWidth, 480.dp) / 360f, density, font, Board.wall)
            Box(Modifier.fillMaxWidth().height(k.u * end).onGloballyPositioned { c ->
                val y = c.positionInWindow().y
                mid[0] = (window.containerSize.height / 2 - y) / k.px(1f)
                spots.forEachIndexed { i, s -> if (!due[i] && y + k.px(s.top + 140f) < window.containerSize.height * 0.85f) due[i] = true }
            }) {
                Canvas(Modifier.matchParentSize()) { wall(k) }
                Box(Modifier.align(Alignment.TopCenter).width(k.u * 360f).fillMaxHeight()) {
                    // The lead: the year, the big print, the why and the countdown.
                    Box(Modifier.at(k, 22f, 30f, id = "year")) {
                        Text(year, style = k.chalk(70f))
                        Canvas(Modifier.padding(top = k.u * 74f).size(k.u * 160f, k.u * 12f)) {
                            chalkStroke(wobbly(listOf(Offset(0f, size.height * 0.7f), Offset(size.width, size.height * 0.3f)), k.px(2f), 11), k)
                        }
                    }
                    if ("quote" !in hidden) Text(Quotes[day.mod(Quotes.size)], style = k.chalk(18f, 0.8f, TextAlign.Center), modifier = Modifier.at(k, 196f, 44f, w = 146f, rot = -4f, id = "quote"))
                    Box(Modifier.at(k, 24f, 122f, rot = -1f, id = "lead").size(k.u * 312f, k.u * 252f)) {
                        Text(nameOf(lead).uppercase(), style = k.chalk(30f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = k.u * 2f))
                        Print(lead, k, Modifier.padding(top = k.u * 44f).fillMaxSize().clickable(onClickLabel = "Change the photos and places", onClick = onEdit), thumb = false)
                    }
                    if ("why" !in hidden) Text(if (Dream.why.isBlank()) "WHY ARE YOU\nDOING THIS?" else "“${Dream.why}”", style = k.chalk(17f, if (Dream.why.isBlank()) 0.6f else 0.92f),
                        maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.at(k, 26f, 392f, w = 186f, id = "why").clickable(onClickLabel = "Edit my why") { why = true })
                    if ("count" !in hidden) Box(Modifier.at(k, 222f, 384f, rot = 3f, id = "count").size(k.u * 116f, k.u * 84f).clickable(onClickLabel = "Set the semester start") { dating = true }
                        .drawBehind { chalkStroke(chalkLoop(Rect(Offset.Zero, size).deflate(k.px(3f)), 0.035f, 21), k) }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            when {
                                days == null -> Text("SET A\nSTART DATE", style = k.chalk(15f, align = TextAlign.Center))
                                days > 0 -> {
                                    Text("$days", style = k.chalk(36f, align = TextAlign.Center))
                                    Text(if (days == 1) "DAY TO GO" else "DAYS TO GO", style = k.chalk(12f, 0.8f, TextAlign.Center))
                                }
                                else -> Text(if (days == 0) "IT'S\nTODAY" else "YOU\nMADE IT", style = k.chalk(17f, align = TextAlign.Center))
                            }
                        }
                    }

                    // The rest of the board, two to a row, and an empty frame to add a photo.
                    prints.forEachIndexed { i, key ->
                        val right = i % 2 == 1
                        Box(Modifier.at(k, if (right) 192f else 22f, gridTop + i / 2 * 178f + if (right) 24f else 0f, rot = Tilts[i % Tilts.size], id = "p:${key ?: "add"}")
                            .size(k.u * 150f, k.u * 134f)) {
                            val frame = Modifier.padding(top = k.u * 30f).size(k.u * 146f, k.u * 104f)
                            if (key == null) AddFrame(k, busy, frame.clickable(onClickLabel = "Add a photo", onClick = add))
                            else {
                                Text(nameOf(key).uppercase(), style = k.chalk(19f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = k.u * 2f))
                                Print(key, k, frame.clickable(onClickLabel = "Put ${nameOf(key)} at the top") { Dream.chooseLead(key) })
                            }
                        }
                    }
                    // Places not on the board yet, in grey, three to a row.
                    if (more.isNotEmpty()) Box(Modifier.at(k, 20f, moreTop, id = "more").size(k.u * 330f, k.u * moreH)) {
                        Text("MORE PLACES", style = k.chalk(16f, 0.55f), modifier = Modifier.padding(start = k.u * 2f, top = k.u * 8f))
                        more.forEachIndexed { i, d ->
                            val x = i % 3 * 114f
                            val y = 44f + i / 3 * 118f
                            Text(d.place.substringBefore(" · ").uppercase(), style = k.chalk(12.5f, 0.6f), maxLines = 1, softWrap = false, modifier = Modifier.at(k, x + 1f, y, w = 112f))
                            Print("c:${d.code}", k, Modifier.at(k, x, y + 20f, rot = Tilts[(i + 3) % Tilts.size] * 0.7f).size(k.u * 94f, k.u * 66f)
                                .clickable(onClickLabel = "Add ${d.country} to the board") { Dream.chooseCountries(chosen.map { it.code } + d.code) }, gray = true)
                        }
                    }

                    // The paperwork, the applications sent, and the last word.
                    if ("docs" !in hidden) Box(Modifier.at(k, 22f, s3 + 52f, id = "docs").size(k.u * 216f, k.u * 112f).clickable(onClickLabel = "Open documents", onClick = onDocs)) {
                        Text("DOCUMENTS", style = k.chalk(22f))
                        Canvas(Modifier.offset(y = k.u * 38f).size(k.u * 216f, k.u * 24f)) { tickBoxes(k, ticked, boxes) }
                        Text(if (docs == 0) "NOTHING ON THE LIST YET" else "$done OF $docs READY", style = k.chalk(15f, 0.75f), modifier = Modifier.offset(y = k.u * 74f))
                    }
                    if (sent > 0) Box(Modifier.at(k, 250f, s3 + 44f, rot = -6f, id = "sent").size(k.u * 88f).drawBehind {
                        chalkStroke(chalkLoop(Rect(Offset.Zero, size).deflate(k.px(3f)), 0.03f, 31), k)
                        chalkStroke(chalkLoop(Rect(Offset.Zero, size).deflate(k.px(9f)), 0.03f, 32), k, width = 1.2f, alpha = 0.6f)
                    }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$sent", style = k.chalk(30f, align = TextAlign.Center))
                            Text("SENT", style = k.chalk(12f, 0.8f, TextAlign.Center))
                        }
                    }
                    if ("quote" !in hidden) Text(Quotes[(day + 3).mod(Quotes.size)], style = k.chalk(30f, align = TextAlign.Center), maxLines = 2,
                        modifier = Modifier.at(k, 20f, s3 + 196f, w = 320f, id = "quote2"))
                    Box(Modifier.at(k, 105f, s3 + 300f).size(k.u * 150f, k.u * 44f).clickable(onClickLabel = "Customise the board") { Board.customising = true }.drawBehind {
                        chalkStroke(wobbly(listOf(Offset.Zero, Offset(size.width, 0f), Offset(size.width, size.height), Offset(0f, size.height), Offset.Zero), k.px(1.5f), 41), k, width = 1.6f)
                    }, contentAlignment = Alignment.Center) {
                        Text("CUSTOMISE", style = k.chalk(17f))
                    }
                    Text("Photos: Wikimedia Commons · Earth: NASA", style = MaterialTheme.typography.labelSmall, color = k.ink.copy(alpha = 0.45f), textAlign = TextAlign.Center,
                        modifier = Modifier.at(k, 20f, s3 + 368f, w = 320f))
                    // The user's own writing, on top of everything.
                    Board.notes.forEach { n ->
                        Text(if (n.quote) n.text.uppercase() else n.text, style = if (n.quote) k.chalk(26f, align = TextAlign.Center) else k.chalk(17f),
                            modifier = Modifier.at(k, n.x, n.y, w = if (n.quote) 300f else 220f, id = "n:${n.id}").clickable(onClickLabel = "Edit this note") { note = n })
                    }
                }
                Canvas(Modifier.matchParentSize()) { lights(k, spots, light.map { it.value }) }
            }
        }
    }
}

/** How many of the chalk boxes to tick for [done] of [total] documents: a box each, or in proportion past [max] (never all until all are done). */
internal fun ticks(done: Int, total: Int, max: Int = 8): Pair<Int, Int> {
    if (total <= max) return done.coerceIn(0, total) to total
    return (done * max / total).coerceIn(if (done > 0) 1 else 0, if (done < total) max - 1 else max) to max
}

internal fun nameOf(key: String) = dest(key)?.place?.substringBefore(" · ") ?: captionOf(key)

/**
 * Puts a piece at ([x], [y]) in wall units, [w] wide if given, turned [rot] degrees. With an [id] it sits where the
 * user moved it ([Board.moves]), read while laying out and drawing so a drag doesn't recompose the wall, and while
 * arranging it follows the finger, with a dashed outline to show it can.
 */
private fun Modifier.at(k: Kit, x: Float, y: Float, w: Float? = null, rot: Float = 0f, id: String? = null): Modifier {
    val width = if (w != null) Modifier.width(k.u * w) else Modifier
    if (id == null) return offset(k.u * x, k.u * y).then(width).graphicsLayer { rotationZ = rot }
    return offset { Board.move(id).let { m -> IntOffset(k.px(x + m.dx).roundToInt(), k.px(y + m.dy).roundToInt()) } }
        .then(if (Board.arranging) Modifier.pointerInput(id, k.u) { arrange(id, k) } else Modifier)
        .then(width)
        .graphicsLayer { Board.move(id).let { m -> rotationZ = rot + m.rot; scaleX = m.scale; scaleY = m.scale } }
        .then(if (Board.arranging) Modifier.drawWithContent {
            drawContent()
            drawRect(k.ink.copy(alpha = 0.6f), style = Stroke(k.px(1f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(k.px(5f), k.px(4f)))))
        } else Modifier)
}

/** While arranging, a piece takes every touch on it (so nothing opens and the page doesn't scroll): one finger moves it, two resize and turn it. */
private suspend fun PointerInputScope.arrange(id: String, k: Kit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).consume()
    do {
        val e = awaitPointerEvent(PointerEventPass.Initial)
        val pan = e.calculatePan()
        Board.nudge(id, pan.x / k.px(1f), pan.y / k.px(1f), e.calculateZoom(), e.calculateRotation())
        e.changes.forEach { it.consume() }
    } while (e.changes.any { it.pressed })
    Board.save()
}

/** A photo print pinned to the wall. [thumb]: the small copy of a country photo; [gray]: a place not on the board yet. */
@Composable
private fun Print(key: String, k: Kit, modifier: Modifier, thumb: Boolean = true, gray: Boolean = false) =
    Box(modifier.drawBehind { drawRect(Color.Black.copy(alpha = 0.55f), Offset(k.px(2f), k.px(5f)), size) }
        .drawWithContent { drawContent(); pushpin(Offset(size.width / 2, k.px(7f)), k.px(if (gray) 3.6f else 4.8f)) }
        .background(PrintWhite).padding(k.u * if (gray) 2.5f else 4f)) {
        DreamImage(key, Modifier.fillMaxSize(), thumb = thumb, gray = gray)
    }

/** An empty frame chalked on the wall: tap to add a photo. */
@Composable
private fun AddFrame(k: Kit, busy: Boolean, modifier: Modifier) = Box(modifier.drawBehind {
    drawRect(k.ink.copy(alpha = 0.55f), style = Stroke(k.px(1.6f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(k.px(8f), k.px(6f)))))
}, contentAlignment = Alignment.Center) {
    Text(if (busy) "ADDING…" else "+\nADD A PHOTO", style = k.chalk(15f, 0.8f, TextAlign.Center))
}

private fun DrawScope.pushpin(at: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = 0.5f), r, at + Offset(r * 0.4f, r * 0.7f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8589), PinRed, Color(0xFF7E1820)), center = at - Offset(r * 0.35f, r * 0.35f), radius = r * 1.7f), r, at)
    drawCircle(Color.White.copy(alpha = 0.6f), r * 0.28f, at - Offset(r * 0.35f, r * 0.4f))
}

/** A row of chalk boxes, the first [ticked] of them ticked. */
private fun DrawScope.tickBoxes(k: Kit, ticked: Int, boxes: Int) {
    val s = k.px(16f); val gap = k.px(9f); val y = k.px(3f)
    for (i in 0 until boxes) {
        val x = i * (s + gap)
        chalkStroke(wobbly(listOf(Offset(x, y), Offset(x + s, y), Offset(x + s, y + s), Offset(x, y + s), Offset(x, y)), k.px(1.2f), 50 + i), k, width = 1.4f, alpha = 0.75f)
        if (i < ticked) chalkStroke(wobbly(listOf(Offset(x + s * 0.15f, y + s * 0.5f), Offset(x + s * 0.42f, y + s * 0.85f), Offset(x + s * 1.05f, y - s * 0.2f)), k.px(0.8f), 70 + i), k)
    }
}

/**
 * The wall, shadowed under the ceiling. Slate: old chalk smudged across it and fine dust. Cork: dark and light grains.
 * Concrete: stains, grit and the holes the formwork left. Brick: courses of bricks, no two quite the same.
 */
private fun DrawScope.wall(k: Kit) {
    drawRect(Brush.verticalGradient(listOf(k.wall.top, k.wall.bottom)))
    val r = Random(5)
    fun blots(n: Int, tone: Color, a: Float) = repeat(n) {
        val c = Offset(size.width * r.nextFloat(), size.height * r.nextFloat())
        val w = k.px(120f + 170f * r.nextFloat()); val h = w * (0.22f + 0.2f * r.nextFloat())
        drawOval(Brush.radialGradient(listOf(tone.copy(alpha = a * (0.45f + r.nextFloat())), Color.Transparent), center = c, radius = w / 2), Offset(c.x - w / 2, c.y - h / 2), Size(w, h))
    }
    val n = (size.width * size.height / (k.px(9f) * k.px(9f))).toInt().coerceAtMost(2400) / 3
    fun grain(tone: Color, alphas: List<Float>, dot: Float) =
        alphas.forEach { a -> drawPoints(List(n) { Offset(size.width * r.nextFloat(), size.height * r.nextFloat()) }, PointMode.Points, tone.copy(alpha = a), k.px(dot), StrokeCap.Round) }
    when (k.wall) {
        Wall.Chalkboard -> { blots(18, Chalk, 0.04f); grain(Chalk, listOf(0.05f, 0.09f, 0.14f), 0.9f) }
        Wall.Cork -> { grain(Color(0xFF3B2410), listOf(0.2f, 0.35f, 0.5f), 1.8f); grain(Color(0xFFF3D9AE), listOf(0.3f), 1.4f) }
        Wall.Concrete -> {
            blots(14, Color.Black, 0.12f); grain(Color.Black, listOf(0.12f, 0.2f, 0.3f), 1.2f); grain(Color.White, listOf(0.06f), 1f)
            val gx = k.px(120f); val gy = k.px(100f)
            var y = gy / 2
            while (y < size.height) { var x = gx / 2; while (x < size.width) { drawCircle(Color.Black.copy(alpha = 0.4f), k.px(3.5f), Offset(x, y)); x += gx }; y += gy }
        }
        Wall.Brick -> {
            val h = k.px(24f); val bw = k.px(62f); val mortar = Color.Black.copy(alpha = 0.4f)
            var y = 0f; var row = 0
            while (y < size.height) {
                var x = if (row % 2 == 0) 0f else -bw / 2
                while (x < size.width) {
                    drawRect(Color.Black.copy(alpha = 0.16f * r.nextFloat()), Offset(x, y), Size(bw, h))
                    drawLine(mortar, Offset(x, y), Offset(x, y + h), k.px(2f)); x += bw
                }
                drawLine(mortar, Offset(0f, y), Offset(size.width, y), k.px(2.2f)); y += h; row++
            }
            grain(Color.Black, listOf(0.15f, 0.25f), 1.1f)
        }
    }
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent), endY = k.px(90f)), size = Size(size.width, k.px(90f)))
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)), startY = size.height - k.px(50f), endY = size.height), Offset(0f, size.height - k.px(50f)))
}

/**
 * The lamps. Away from them everything sinks into the dark: each stretch of wall around its own pool of light, fully
 * dark at the seams so stretches meet without an edge. Then the beams through the dusty air, then the fixtures.
 */
private fun DrawScope.lights(k: Kit, spots: List<Spot>, light: List<Float>) {
    val ox = (size.width - k.px(360f)) / 2
    val cx = size.width / 2
    spots.forEachIndexed { i, s ->
        val l = light[i]
        val reach = minOf(if (i == 0) Float.MAX_VALUE else s.pool - s.top, if (i == spots.lastIndex) Float.MAX_VALUE else s.bottom - s.pool)
        val ry = k.px(reach) / 0.9f; val rx = k.px(240f); val cy = k.px(s.pool)
        withTransform({ clipRect(0f, k.px(s.top), size.width, k.px(s.bottom)); scale(rx / ry, 1f, Offset(cx, cy)) }) {
            val dark = k.wall.dark
            drawRect(Brush.radialGradient(0f to Color.Black.copy(alpha = dark * (1f - l)), 0.5f to Color.Black.copy(alpha = dark * (1f - 0.65f * l)),
                0.9f to Color.Black.copy(alpha = dark), center = Offset(cx, cy), radius = ry), Offset(cx - size.width * 20f, k.px(s.top)), Size(size.width * 40f, k.px(s.bottom - s.top)))
        }
    }
    spots.forEachIndexed { i, s -> s.lamps.forEachIndexed { j, x -> beam(Offset(ox + k.px(x), k.px(s.top)), light[i], k, i * 7 + j) } }
    spots.forEachIndexed { i, s -> s.lamps.forEach { x -> fixture(Offset(ox + k.px(x), k.px(s.top)), light[i], k) } }
}

/** A cone of light from the lamp at [at] down the wall, with dust drifting in it. */
private fun DrawScope.beam(at: Offset, l: Float, k: Kit, seed: Int) {
    if (l <= 0.01f) return
    val y0 = at.y + k.px(26f); val y1 = at.y + k.px(340f)
    val top = k.px(7f); val foot = k.px(125f)
    drawPath(Path().apply { moveTo(at.x - top, y0); lineTo(at.x + top, y0); lineTo(at.x + foot, y1); lineTo(at.x - foot, y1); close() },
        Brush.verticalGradient(listOf(Beam.copy(alpha = 0.15f * l), Beam.copy(alpha = 0f)), startY = y0, endY = y1))
    val glow = k.px(70f); val hot = Offset(at.x, y0 + k.px(14f))
    drawCircle(Brush.radialGradient(listOf(Beam.copy(alpha = 0.2f * l), Color.Transparent), center = hot, radius = glow), glow, hot)
    val r = Random(seed)
    repeat(16) {
        val f = r.nextFloat() * 0.85f
        val half = top + (foot - top) * f
        drawCircle(Beam.copy(alpha = (0.2f + 0.4f * r.nextFloat()) * l * (1f - f)), k.px(0.5f + 0.8f * r.nextFloat()), Offset(at.x + (r.nextFloat() * 2 - 1) * half * 0.85f, y0 + (y1 - y0) * f))
    }
}

/** A small black spotlight on a stem; its lens glows when it's on. */
private fun DrawScope.fixture(at: Offset, l: Float, k: Kit) {
    drawRect(Can, Offset(at.x - k.px(1.5f), at.y), Size(k.px(3f), k.px(8f)))
    drawRoundRect(Can, Offset(at.x - k.px(9f), at.y + k.px(6f)), Size(k.px(18f), k.px(20f)), CornerRadius(k.px(3f)))
    drawLine(Color.White.copy(alpha = 0.14f), Offset(at.x - k.px(6.5f), at.y + k.px(8f)), Offset(at.x - k.px(6.5f), at.y + k.px(23f)), k.px(1f))
    drawOval(Beam.copy(alpha = 0.2f + 0.8f * l), Offset(at.x - k.px(7.5f), at.y + k.px(23f)), Size(k.px(15f), k.px(5f)))
    if (l > 0.01f) {
        val lens = Offset(at.x, at.y + k.px(26f)); val r = k.px(24f)
        drawCircle(Brush.radialGradient(listOf(Beam.copy(alpha = 0.55f * l), Color.Transparent), center = lens, radius = r), r, lens)
    }
}

/** A hand-drawn line through [pts]: each leg split up and nudged a little, the same way every time for a [seed]. */
private fun wobbly(pts: List<Offset>, amp: Float, seed: Int): Path {
    val r = Random(seed)
    return Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) for (j in 1..6) {
            val p = pts[i - 1] + (pts[i] - pts[i - 1]) * (j / 6f)
            if (j == 6) lineTo(p.x, p.y) else lineTo(p.x + (r.nextFloat() - 0.5f) * amp, p.y + (r.nextFloat() - 0.5f) * amp)
        }
    }
}

/** A loop of chalk round [box], drawn by hand: a little uneven, running on past where it started. */
private fun chalkLoop(box: Rect, amp: Float, seed: Int): Path {
    val r = Random(seed)
    val n = 44
    return Path().apply {
        for (i in 0..n + 5) {
            val a = -PI.toFloat() * 0.6f + 2 * PI.toFloat() * i / n
            val s = 1f + (r.nextFloat() - 0.5f) * amp + 0.04f * i / n
            val x = box.center.x + cos(a) * box.width / 2 * s; val y = box.center.y + sin(a) * box.height / 2 * s
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
    }
}

/** Chalk on slate (or marker on cork): a soft stroke, and a fainter, finer one just beside it for the grain. */
private fun DrawScope.chalkStroke(p: Path, k: Kit, width: Float = 2f, alpha: Float = 0.85f) {
    drawPath(p, k.ink.copy(alpha = alpha), style = Stroke(k.px(width), cap = StrokeCap.Round, join = StrokeJoin.Round))
    translate(k.px(0.7f), k.px(0.5f)) { drawPath(p, k.ink.copy(alpha = alpha * 0.3f), style = Stroke(k.px(width * 0.5f), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}
