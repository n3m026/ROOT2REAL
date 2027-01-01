package io.github.luffy016.roottoreal.hooks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_angry
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_comeback
import io.github.luffy016.roottoreal.res.swigo_disappointed
import io.github.luffy016.roottoreal.res.swigo_happy
import io.github.luffy016.roottoreal.res.swigo_pat
import io.github.luffy016.roottoreal.res.swigo_proud
import io.github.luffy016.roottoreal.res.swigo_shocked
import io.github.luffy016.roottoreal.res.swigo_sleepy
import io.github.luffy016.roottoreal.ui.Border
import io.github.luffy016.roottoreal.ui.ContinuousShape
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Looks
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.SwigoPortrait
import io.github.luffy016.roottoreal.ui.Tile
import org.jetbrains.compose.resources.DrawableResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Top of SWIGO's head and its radius in each pose, as fractions of the image (measured from the art). */
internal fun headOf(pose: DrawableResource): Pair<Float, Float> = when (pose) {
    Res.drawable.swigo_celebrating -> 0.057f to 0.264f
    Res.drawable.swigo_comeback, Res.drawable.swigo_happy, Res.drawable.swigo_pat -> 0.069f to 0.259f
    Res.drawable.swigo_disappointed, Res.drawable.swigo_sleepy -> 0.166f to 0.244f
    Res.drawable.swigo_proud -> 0.078f to 0.256f
    Res.drawable.swigo_shocked -> 0.081f to 0.259f
    Res.drawable.swigo_angry -> 0.108f to 0.251f
    else -> 0.108f to 0.251f // curious, focused, idle
}

private val GOLD = Color(0xFFF2C14E)
private val PINK = Color(0xFFFF7EB3)
private val NAVY = Color(0xFF3A3F8F)

/** Draws [outfit] on SWIGO's head; [top] and [r] come from [headOf]. Public so the Android widget can draw it too. */
fun DrawScope.drawOutfit(outfit: String, top: Float, r: Float) {
    val w = size.width; val h = size.height
    val cx = 0.379f * w; val ty = (top - 0.01f) * h; val rad = r * w; val cy = ty + rad
    when (outfit) {
        "halo" -> {
            val tl = Offset(cx - rad * 0.55f, ty - rad * 0.42f); val sz = Size(rad * 1.1f, rad * 0.28f)
            drawOval(GOLD.copy(alpha = 0.3f), tl, sz, style = Stroke(rad * 0.22f))
            drawOval(GOLD, tl, sz, style = Stroke(rad * 0.09f))
        }
        "party" -> {
            val base = ty + rad * 0.16f; val tip = Offset(cx + rad * 0.14f, ty - rad * 0.95f)
            val hat = Path().apply { moveTo(cx - rad * 0.4f, base); lineTo(cx + rad * 0.4f, base); lineTo(tip.x, tip.y); close() }
            drawPath(hat, PINK)
            clipPath(hat) { listOf(0.25f, 0.6f).forEach { f -> drawRect(GOLD, Offset(cx - rad, base - rad * (f + 0.1f)), Size(rad * 2, rad * 0.12f)) } }
            drawCircle(GOLD, rad * 0.13f, tip)
        }
        "crown" -> {
            val base = ty + rad * 0.2f; val peak = ty - rad * 0.42f; val half = rad * 0.5f
            val crown = Path().apply {
                moveTo(cx - half, base); lineTo(cx - half, peak + rad * 0.12f); lineTo(cx - half * 0.5f, peak + rad * 0.34f); lineTo(cx, peak)
                lineTo(cx + half * 0.5f, peak + rad * 0.34f); lineTo(cx + half, peak + rad * 0.12f); lineTo(cx + half, base); close()
            }
            drawPath(crown, GOLD)
            drawPath(crown, Color(0xFFB8860B), style = Stroke(rad * 0.04f))
            drawCircle(Color(0xFFE0457B), rad * 0.08f, Offset(cx, base - rad * 0.17f))
            listOf(cx - half, cx, cx + half).forEach { x -> drawCircle(Color(0xFF7FD6D8), rad * 0.05f, Offset(x, if (x == cx) peak else peak + rad * 0.12f)) }
        }
        "wizard" -> {
            drawOval(NAVY, Offset(cx - rad * 0.75f, ty - rad * 0.04f), Size(rad * 1.5f, rad * 0.3f))
            val cone = Path().apply { moveTo(cx - rad * 0.45f, ty + rad * 0.1f); lineTo(cx + rad * 0.45f, ty + rad * 0.1f); lineTo(cx + rad * 0.4f, ty - rad * 1.2f); close() }
            drawPath(cone, NAVY)
            star(Offset(cx + rad * 0.05f, ty - rad * 0.4f), rad * 0.16f)
        }
        "blossom" -> for (k in 0 until 5) {
            val a = (200 + k * 35) * PI / 180
            val c = Offset(cx + (rad * 0.92f * cos(a)).toFloat(), cy + (rad * 0.92f * sin(a)).toFloat())
            for (p in 0 until 5) {
                val b = p * 72 * PI / 180
                drawCircle(Color(0xFFFFB7D0), rad * 0.08f, Offset(c.x + (rad * 0.08f * cos(b)).toFloat(), c.y + (rad * 0.08f * sin(b)).toFloat()))
            }
            drawCircle(GOLD, rad * 0.05f, c)
        }
        "phones" -> {
            val band = rad * 1.08f
            drawArc(Color(0xFF3B3F4A), 180f, 180f, false, Offset(cx - band, cy - band), Size(band * 2, band * 2), style = Stroke(rad * 0.14f))
            listOf(cx - band - rad * 0.12f, cx + band - rad * 0.16f).forEach { x ->
                drawRoundRect(Color(0xFF3B3F4A), Offset(x, cy - rad * 0.3f), Size(rad * 0.28f, rad * 0.55f), androidx.compose.ui.geometry.CornerRadius(rad * 0.12f))
                drawRoundRect(PINK, Offset(x + rad * 0.06f, cy - rad * 0.2f), Size(rad * 0.16f, rad * 0.35f), androidx.compose.ui.geometry.CornerRadius(rad * 0.08f))
            }
        }
    }
}

private fun DrawScope.star(c: Offset, r: Float) {
    val p = Path()
    for (i in 0 until 10) {
        val a = -PI / 2 + i * PI / 5; val rr = if (i % 2 == 0) r else r * 0.45f
        val x = c.x + (rr * cos(a)).toFloat(); val y = c.y + (rr * sin(a)).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close(); drawPath(p, GOLD)
}

/** Shop looks ([Rewards.LOOKS]) once bought appear with the others in Settings. */
fun ownedLooks() = Looks.shop.filter { it.key in Hooks.state.value.owned }

/** Coins buy streak freezes, outfits for SWIGO, widget skins (Android) and themes. No real money, ever. */
@Composable
fun ShopScreen(modifier: Modifier, onClose: () -> Unit) {
    val s by Hooks.state.collectAsState()
    fun buy(it: Rewards.Item?) = Hooks.update { st -> Rewards.buy(st, it) ?: st }
    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Shop", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.Toll, null, tint = GOLD, modifier = Modifier.size(20.dp))
                Text("${s.coins} coins", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp, end = 8.dp))
                TextButton(onClick = onClose) { Label("Done") }
            }
            Text("Every quest earns coins and a chest. Spend them here.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        item {
            Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AcUnit, null, tint = Color(0xFF8FD0FF), modifier = Modifier.size(32.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text("Streak freeze", style = MaterialTheme.typography.titleSmall)
                        Text("Saves your streak on a missed day, by itself. You have ${s.freezes} of ${Rewards.MAX_FREEZES}.", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Button(onClick = { buy(null) }, enabled = s.coins >= Rewards.FREEZE_PRICE && s.freezes < Rewards.MAX_FREEZES) { Label("${Rewards.FREEZE_PRICE}") }
                }
            }
        }
        item { Text("Outfits for SWIGO", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 8.dp)) }
        items(Rewards.OUTFITS, key = { it.id }) { o ->
            ShopRow(o, s, preview = { SwigoPortrait(Res.drawable.swigo_happy, 56.dp, float = false, outfit = o.id) },
                use = if (s.outfit == o.id) "Take off" else "Wear", inUse = false,
                onUse = { Hooks.update { st -> st.copy(outfit = if (st.outfit == o.id) null else o.id) }; Env.platform.refreshWidget() }, onBuy = { buy(o) })
        }
        if (Env.platform.hasWidget) {
            item { Text("Widget skins", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 8.dp)) }
            items(Rewards.SKINS, key = { it.id }) { o ->
                ShopRow(o, s, preview = { Swatch(skinColors(o.id)) }, use = "Use", inUse = s.skin == o.id,
                    onUse = { Hooks.update { st -> st.copy(skin = if (st.skin == o.id) null else o.id) }; Env.platform.refreshWidget() }, onBuy = { buy(o) })
            }
        }
        item { Text("Themes", style = MaterialTheme.typography.titleSmall, color = Gold, modifier = Modifier.padding(top = 8.dp)) }
        items(Rewards.LOOKS, key = { it.id }) { o ->
            val look = Looks.shop.first { l -> l.key == o.id }
            ShopRow(o, s, preview = { Swatch(listOf(look.bg, look.highlight, look.flame)) }, use = "Use", inUse = Looks.look == look,
                onUse = { Looks.choose(l = look) }, onBuy = { buy(o) })
        }
        item { Box(Modifier.padding(bottom = 32.dp)) }
    }
}

/** Widget skin colours: background, ink, accent. */
fun skinColors(id: String?): List<Color> = when (id) {
    "neon" -> listOf(Color(0xFF0A0A14), Color(0xFFEDEBFF), Color(0xFF3BF0FF))
    "sakura" -> listOf(Color(0xFF2A1520), Color(0xFFFFEEF5), Color(0xFFFF9EC4))
    "gold" -> listOf(Color(0xFF1A1408), Color(0xFFFFF4DC), Color(0xFFF2C14E))
    else -> emptyList()
}

@Composable
private fun Swatch(colors: List<Color>) = Row(Modifier.size(56.dp, 40.dp)) {
    colors.forEach { Box(Modifier.weight(1f).size(40.dp).background(it)) }
}

@Composable
private fun ShopRow(it: Rewards.Item, s: HookState, preview: @Composable () -> Unit, use: String, inUse: Boolean, onUse: () -> Unit, onBuy: () -> Unit) {
    val owned = it.id in s.owned
    Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) { preview() }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(it.name, style = MaterialTheme.typography.titleSmall)
                Text(if (owned) "Yours" else "${it.price} coins", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            when {
                !owned -> Button(onClick = onBuy, enabled = s.coins >= it.price) { Label("Buy") }
                inUse -> OutlinedButton(onClick = onUse) { Label("In use") }
                else -> OutlinedButton(onClick = onUse) { Label(use) }
            }
        }
    }
}

/** SWIGO's story: chapters unlock as floors are cleared; the next locked one shows when it opens. */
@Composable
fun StoryScreen(repo: io.github.luffy016.roottoreal.data.Repo, ui: io.github.luffy016.roottoreal.TodayUi, modifier: Modifier, onClose: () -> Unit) {
    val days by repo.daysFlow(ui.active.enrollment.id).collectAsState(emptyList())
    val req = ui.mission.items.filter { it.task.priority == "required" }
    val cleared = days.count { it.result == "COMPLETE" && it.logicalDate != ui.mission.date.toString() } + if (req.isNotEmpty() && req.all { it.done }) 1 else 0
    val duration = ui.active.roadmap.roadmap!!.durationDays
    val n = Story.unlocked(cleared, duration)
    LaunchedEffect(n) { Hooks.update { it.copy(chapters = maxOf(it.chapters, n)) } }
    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("SWIGO's story", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Label("Done") }
            }
            Text("$n of ${Story.CHAPTERS.size} chapters · $cleared floors cleared", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        itemsIndexed(Story.CHAPTERS) { i, (title, text) ->
            if (i < n) Tile(Modifier.fillMaxWidth(), radius = Radius.Medium) {
                Text("Chapter ${i + 1}", style = MaterialTheme.typography.labelMedium, color = Gold)
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            } else if (i == n) Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, null, tint = Muted, modifier = Modifier.size(20.dp))
                val k = Story.unlockAt(i, duration) - cleared
                Text("Chapter ${i + 1} unlocks in $k more cleared floor${if (k == 1) "" else "s"}", style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.padding(start = 8.dp))
            }
        }
        item { Box(Modifier.padding(bottom = 32.dp).fillMaxWidth().size(1.dp).background(Border, ContinuousShape(Radius.Small))) }
    }
}
