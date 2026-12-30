package io.github.luffy016.roottoreal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** A number that counts up (or down) to its new value, so gains are felt, not just shown. */
@Composable
fun CountingText(value: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier, format: (Int) -> String = { grouped(it) }) {
    // Starts at the real value (no count-up on every open); counts only when the value changes while on screen.
    val still = rememberReducedMotion()
    val anim = remember { Animatable(value.toFloat()) }
    LaunchedEffect(value) { if (still) anim.snapTo(value.toFloat()) else anim.animateTo(value.toFloat(), tween(900, easing = FastOutSlowInEasing)) }
    Text(format(anim.value.toInt()), style = style, color = color, modifier = modifier)
}

/**
 * Rises and fades in once, [index] steps after the screen opens: one orchestrated entrance, not per-tap noise.
 * Only the first few positions animate; anything scrolled into view later appears at once (no waiting while scrolling).
 */
fun Modifier.entrance(index: Int): Modifier = if (index > 6) this else composed {
    val still = rememberReducedMotion()
    val p = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) { delay(index * 40L); p.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) } }
    graphicsLayer { alpha = p.value.coerceIn(0f, 1f); translationY = (1f - p.value) * 28.dp.toPx() }
}

/** Squash slightly while pressed: every tile answers the finger. */
fun Modifier.pressable(onClick: (() -> Unit)?, interaction: MutableInteractionSource? = null): Modifier = composed {
    val own = remember { MutableInteractionSource() }
    val source = interaction ?: own
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "press")
    graphicsLayer { scaleX = s; scaleY = s }.then(if (onClick != null) Modifier.clickable(source, androidx.compose.material3.ripple(), onClick = onClick) else Modifier)
}

/** One bento tile: the grids on Quests and Hero are built from these, at different sizes and weights. */
@Composable
fun Tile(modifier: Modifier = Modifier, accent: Color? = null, glow: Boolean = false, radius: Dp = Radius.Large, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit) {
    val shape = ContinuousShape(radius)
    val source = remember { MutableInteractionSource() }
    Column(modifier.pressable(onClick, source).clip(shape)
        .background(if (glow) Brush.verticalGradient(listOf(Glow, Card)) else Brush.linearGradient(listOf(Card, Card)))
        .border(BorderStroke(1.dp, accent ?: Border), shape).focusRing(source, shape).padding(16.dp), content = content)
}
