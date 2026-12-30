package io.github.luffy016.roottoreal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * The app's own bottom bar: a floating pill. Tabs show only their icon; the open one grows into a highlighted pill
 * with its name, so the bar carries one word at a time. [center] (the tracker's +) sits in the middle slot.
 */
@Composable
fun FloatingBar(items: List<Pair<ImageVector, String>>, selected: Int, onSelect: (Int) -> Unit,
                center: (@Composable RowScope.() -> Unit)? = null, centerAt: Int = items.size / 2) {
    val shape = ContinuousShape(32.dp)
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(64.dp).shadow(16.dp, shape, ambientColor = Gold, spotColor = Gold).clip(shape)
            .background(Card).border(1.dp, Border, shape).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { i, (icon, label) ->
                if (center != null && i == centerAt) center()
                BarItem(icon, label, i == selected) { onSelect(i) }
            }
        }
    }
}

@Composable
private fun RowScope.BarItem(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val weight by animateFloatAsState(if (on) 2.4f else 1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow), label = "tab")
    val pop by animateFloatAsState(if (on) 1.12f else 1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium), label = "icon")
    val source = remember { MutableInteractionSource() }
    val pill = ContinuousShape(Radius.Large)
    Box(Modifier.weight(weight).fillMaxHeight().selectable(on, interactionSource = source, indication = ripple(bounded = false), role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Row(Modifier.clip(pill).background(if (on) Gold.copy(alpha = 0.16f) else Card).focusRing(source, pill)
            .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).graphicsLayer { scaleX = pop; scaleY = pop }, contentAlignment = Alignment.Center) {
                // The label is read out even when only the icon shows.
                Icon(icon, contentDescription = if (on) null else label, tint = if (on) Gold else Muted)
            }
            AnimatedVisibility(on, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = Gold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
