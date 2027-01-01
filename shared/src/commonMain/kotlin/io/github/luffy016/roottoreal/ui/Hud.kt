package io.github.luffy016.roottoreal.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.TodayUi
import io.github.luffy016.roottoreal.data.DayRecordEntity
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.SimClock
import io.github.luffy016.roottoreal.data.streakRecords
import io.github.luffy016.roottoreal.hooks.Hooks
import io.github.luffy016.roottoreal.hooks.METAL
import io.github.luffy016.roottoreal.hooks.dayLeft
import io.github.luffy016.roottoreal.hooks.short
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.Xp
import kotlinx.datetime.toLocalDateTime

/**
 * The streak as the app shows it. [streak]: the count now. [stake]: what one quest today keeps (the streak so far, or the one a
 * comeback day brings back). [activeToday]: a quest done or the day kept by focus.
 */
internal class StreakView(val streak: Int, val stake: Int, val activeToday: Boolean) {
    val shown get() = if (activeToday) streak else stake
    val lit get() = activeToday && streak > 0
}

internal fun streakView(ui: TodayUi, days: List<DayRecordEntity>, kept: Collection<String>): StreakView {
    val doneToday = ui.mission.items.any { it.done }
    val active = doneToday || ui.mission.date.toString() in kept
    val freezes = ui.active.settings.streak.freezes
    val streak = Streaks.current(ui.active.streakRecords(days, doneToday), freezes)
    val stake = if (active) streak else (Streaks.current(ui.active.streakRecords(days, true), freezes) - 1).coerceAtLeast(0)
    return StreakView(streak, stake, active)
}

/**
 * The game's status line under the title, on every tab: level with its XP bar, the streak, the coins.
 * One place for these, so the screens below don't each repeat them in boxes.
 */
@Composable
fun Hud(repo: Repo, ui: TodayUi, onLevel: () -> Unit, onCoins: () -> Unit, modifier: Modifier = Modifier) {
    val xpRows by repo.xpFlow().collectAsState(null)
    val dayRows by repo.daysFlow(ui.active.enrollment.id).collectAsState(null)
    val hooks by Hooks.state.collectAsState()
    var share by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        // Fixed height, filled once the records arrive: nothing jumps.
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val xp = xpRows; val days = dayRows
            if (xp != null && days != null) {
                val total = xp.sumOf { it.amount }
                val level = Xp.level(total)
                val from = Xp.xpForLevel(level); val to = Xp.xpForLevel(level + 1)
                val p by animateFloatAsState(((total - from).toFloat() / (to - from)).coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "hud xp")
                HudItem(onLevel, "Level $level, ${to - total} XP to level ${level + 1}. Open Hero", Modifier.weight(1f)) {
                    Text("LV $level", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Gold)
                    Box(Modifier.padding(start = 8.dp).width(64.dp).height(6.dp).clip(ContinuousShape(Radius.Small)).background(Border)) {
                        Box(Modifier.fillMaxWidth(p).height(6.dp).clip(ContinuousShape(Radius.Small)).background(Brush.horizontalGradient(listOf(Ember, Gold))))
                    }
                }
                val s = streakView(ui, days, hooks.kept)
                val atRisk = !s.activeToday && s.stake > 0 && ui.mission.status is DayStatus.Journey
                val late = atRisk && SimClock.now().toLocalDateTime(ui.active.zone).hour >= 20
                HudItem({ if (s.shown > 0) share = true },
                    "${s.shown}-day streak" + when { late -> ", ${ui.active.dayLeft().short()} left to keep it"; atRisk -> ", at risk: do one quest today"; else -> "" }) {
                    // After 20:00 with the streak unkept, the flame turns into an hourglass running out with the day.
                    Icon(if (late) Icons.Filled.HourglassBottom else Icons.Filled.LocalFireDepartment, null,
                        tint = when { late -> Amber; s.lit -> Ember; else -> Muted }, modifier = Modifier.size(20.dp))
                    Text("${s.shown}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = if (atRisk) Amber else if (s.lit) Ink else Muted,
                        modifier = Modifier.padding(start = 4.dp))
                    if (atRisk) Text(if (late) " ${ui.active.dayLeft().short()}" else " at risk", style = MaterialTheme.typography.labelMedium, color = Amber, maxLines = 1)
                }
                Spacer(Modifier.width(4.dp))
                HudItem(onCoins, "${hooks.coins} coins" + (if (hooks.freezes > 0) ", ${hooks.freezes} streak freezes" else "") + ". Open the shop") {
                    Icon(Icons.Filled.Toll, null, tint = METAL, modifier = Modifier.size(18.dp))
                    Text("${hooks.coins}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Ink, modifier = Modifier.padding(start = 4.dp))
                    if (hooks.freezes > 0) {
                        Icon(Icons.Filled.AcUnit, null, tint = Color(0xFF8FD0FF), modifier = Modifier.padding(start = 8.dp).size(16.dp))
                        Text("${hooks.freezes}", style = MaterialTheme.typography.labelLarge, color = Ink, modifier = Modifier.padding(start = 2.dp))
                    }
                }
                if (share) StreakMoment(s.shown, milestone = false) { share = false }
            }
        }
        HorizontalDivider(color = Border)
    }
}

@Composable
private fun HudItem(onClick: () -> Unit, description: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(modifier.heightIn(min = 48.dp).clip(ContinuousShape(Radius.Small)).clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = description }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

/**
 * One line of a list: an icon, a title, a short note, a value at the end, a thin rule under it. Rows that open something get a chevron.
 * Used instead of a box per item, so a screen reads as one list with one loud thing above it.
 */
@Composable
fun HudRow(title: String, modifier: Modifier = Modifier, note: String? = null, noteColor: Color = Muted, icon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null, action: String? = null, divider: Boolean = true) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.clickable(onClickLabel = action ?: title, onClick = onClick) else Modifier)
            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { it() }; Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = noteColor, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            trailing?.let { Box(Modifier.padding(start = 8.dp)) { it() } }
            if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted, modifier = Modifier.padding(start = 4.dp).size(20.dp))
        }
        if (divider) HorizontalDivider(color = Border.copy(alpha = 0.6f))
    }
}

/** The icon at the start of a [HudRow]. */
@Composable
fun RowIcon(image: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = Gold) = Icon(image, null, tint = tint, modifier = Modifier.size(24.dp))
