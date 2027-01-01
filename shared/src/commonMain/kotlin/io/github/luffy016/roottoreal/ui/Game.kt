package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_proud

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Button
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.sin
import kotlinx.coroutines.launch
import kotlin.random.Random
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.luffy016.rtr.Xp

/** Generic rank ladder (subject-agnostic); a roadmap's own levelTitles win when present. */
private val RANKS = listOf("Initiate", "Apprentice", "Adept", "Seeker", "Specialist", "Veteran", "Expert", "Master", "Grandmaster", "Legend")

fun rankFor(level: Int, titles: List<String>): String =
    Xp.levelTitle(level, titles) ?: RANKS[minOf(RANKS.lastIndex, (level - 1) / 4)]

@Composable
fun LevelBadge(level: Int, size: Int = 56) {
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Gold.copy(alpha = 0.35f), Card)))
            .border(2.dp, Gold, CircleShape)
            .semantics { contentDescription = "Level $level" },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("LV", style = MaterialTheme.typography.labelSmall, color = Gold)
            Text("$level", style = if (size >= 80) Numeral.copy(fontSize = (size / 3).sp, lineHeight = (size / 3 + 6).sp) else MaterialTheme.typography.titleLarge, color = Ink)
        }
    }
}

/** Gold XP bar that animates when points are earned. */
@Composable
fun XpBar(total: Int, modifier: Modifier = Modifier) {
    val level = Xp.level(total)
    val from = Xp.xpForLevel(level); val to = Xp.xpForLevel(level + 1)
    val target = (total - from).toFloat() / (to - from)
    val p by animateFloatAsState(target, tween(700, easing = FastOutSlowInEasing), label = "xp")
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(10.dp).clip(ContinuousShape(Radius.Small)).background(Border)) {
            Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(10.dp).clip(ContinuousShape(Radius.Small))
                .background(Brush.horizontalGradient(listOf(Ember, Gold))))
        }
        Text("${grouped(total)} XP · ${grouped(to - total)} to level ${level + 1}", style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun StreakFlame(days: Int, lit: Boolean = true) {
    // Grey until today's first quest is done, like Duolingo: the streak is safe only once the flame is lit.
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {
        contentDescription = "$days-day streak" + if (lit) "" else ", not yet kept today"
    }) {
        Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = if (days > 0 && lit) Ember else Muted, modifier = Modifier.size(20.dp))
        // Not colour alone: the words say the streak still needs today's quest.
        Text(if (days > 0 && !lit) "$days-day streak: tick a quest" else "$days-day streak", style = MaterialTheme.typography.labelLarge,
            color = if (days > 0 && lit) Ink else Muted, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Hero banner: who you are in the game, at a glance. */
@Composable
fun HeroBanner(total: Int, streak: Int, titles: List<String>, lit: Boolean = true) {
    val level = Xp.level(total)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LevelBadge(level)
        Column(Modifier.weight(1f)) {
            // Stacked, not side by side: long rank names wrapped mid-word next to the streak.
            Text(rankFor(level, titles), style = MaterialTheme.typography.titleLarge, color = Gold, maxLines = 1)
            StreakFlame(streak, lit)
            XpBar(total, Modifier.padding(top = 8.dp))
        }
    }
}

/**
 * A big moment, full screen: SWIGO, a carved title and a short payoff. Used for level-ups and conquered gates only
 * (quests and floors get smaller feedback), so it stays special. Sparks fall once; with animations off nothing moves.
 */
@Composable
fun MomentScreen(title: String, pose: org.jetbrains.compose.resources.DrawableResource, onDone: () -> Unit, accent: Color = Gold, button: String = "Onward",
    shareText: String? = null, content: @Composable (pop: () -> Float) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val still = rememberReducedMotion()
    val pop = remember { Animatable(if (still) 1f else 0f) }
    val burst = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!still) { launch { burst.animateTo(1f, tween(3200, easing = LinearEasing)) }; pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
    }
    val sparks = remember { List(48) { Spark(Random.nextFloat(), Random.nextFloat() * 0.5f, 0.6f + Random.nextFloat() * 0.6f, 2f + Random.nextFloat() * 3.5f, listOf(Gold, Ember, Amber, Emerald)[it % 4]) } }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Glow, Background))), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val t = burst.value // read in draw only
                rotate(t * 30f, center) {
                    for (i in 0 until 12) drawArc(accent.copy(alpha = 0.07f), i * 30f, 12f, true,
                        topLeft = Offset(center.x - size.maxDimension, center.y - size.maxDimension), size = Size(size.maxDimension * 2, size.maxDimension * 2))
                }
                if (t < 1f) sparks.forEach { e ->
                    val y = (e.phase + t * e.speed) * size.height
                    val x = e.x * size.width + sin(t * 12f + e.phase * 10) * 14f
                    drawCircle(e.color.copy(alpha = 0.85f * (1f - t)), radius = e.r, center = Offset(x, y))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                @Composable fun body() = Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SwigoPortrait(pose, 150.dp)
                    Text(title, style = MaterialTheme.typography.displaySmall, color = accent, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    content { pop.value }
                }
                // Shared as a picture: the same card on a solid background, so it reads anywhere it's posted.
                if (shareText != null) io.github.luffy016.roottoreal.hooks.ShareBox(shareText) {
                    Box(Modifier.background(Brush.radialGradient(listOf(Glow, Background)), RoundedCornerShape(24.dp)).padding(16.dp)) { body() }
                } else body()
                Button(onClick = onDone, modifier = Modifier.padding(top = 24.dp).fillMaxWidth().heightIn(min = 52.dp)) { Text(button) }
            }
        }
    }
}

@Composable
fun LevelUpScreen(level: Int, rank: String, newRank: Boolean, onDone: () -> Unit) = MomentScreen("Level up", Res.drawable.swigo_celebrating, onDone) { pop ->
    Box(Modifier.padding(vertical = 24.dp).graphicsLayer { scaleX = pop(); scaleY = pop() }) { LevelBadge(level, 120) }
    Text(if (newRank) "New rank: $rank" else rank, style = MaterialTheme.typography.headlineMedium, color = if (newRank) Emerald else Ink, textAlign = TextAlign.Center)
    Text("Every quest you clear makes you stronger. Keep climbing.", style = MaterialTheme.typography.bodyMedium, color = Muted,
        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
}

/** A boss gate conquered: the biggest moment on the road, after level-ups. */
@Composable
fun GateMoment(stage: String, floor: Int, nextStage: String?, onDone: () -> Unit) = MomentScreen("Area cleared", Res.drawable.swigo_celebrating, onDone, accent = Emerald,
    shareText = "Boss gate on floor $floor conquered: $stage. #ROOTTOREAL") { pop ->
    Text(stage, style = MaterialTheme.typography.headlineSmall, color = Ink, textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 16.dp).graphicsLayer { alpha = pop().coerceIn(0f, 1f) })
    Text("Boss gate on floor $floor conquered." + (nextStage?.let { " The road to $it is open." } ?: ""), style = MaterialTheme.typography.bodyLarge,
        color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    Text("\"BOSS!!! WE ACTUALLY DID IT!\"", style = MaterialTheme.typography.titleMedium, color = Gold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
}

private class Spark(val x: Float, val phase: Float, val speed: Float, val r: Float, val color: Color)

/** The streak, big: every 7, 30, 100 and 365 days (once each), and from the streak tile on Hero to share it. */
@Composable
fun StreakMoment(days: Int, milestone: Boolean, onDone: () -> Unit) = MomentScreen(if (milestone) "$days-day streak!" else "$days-day streak",
    if (milestone) Res.drawable.swigo_celebrating else Res.drawable.swigo_proud, onDone, accent = Ember, button = if (milestone) "Keep it going" else "Close",
    shareText = "$days days in a row on ROOT//TO//REAL.") { pop ->
    Box(Modifier.padding(vertical = 16.dp).graphicsLayer { scaleX = pop(); scaleY = pop() }) {
        Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = Ember, modifier = Modifier.size((48 + minOf(days, 100) / 2).dp))
    }
    Text(when {
        days >= 365 -> "A whole year. SWIGO is speechless."
        days >= 100 -> "Triple digits. This is who you are now."
        days >= 30 -> "A month without missing twice. That's a habit."
        days >= 7 -> "One full week. The week chest is yours."
        else -> "Every day you show up, it grows."
    }, style = MaterialTheme.typography.bodyLarge, color = Muted, textAlign = TextAlign.Center)
}
