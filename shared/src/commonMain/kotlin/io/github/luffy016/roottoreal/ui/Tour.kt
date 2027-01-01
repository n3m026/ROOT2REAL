@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_angry
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_curious
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_happy
import io.github.luffy016.roottoreal.res.swigo_idle
import io.github.luffy016.roottoreal.res.swigo_pat
import io.github.luffy016.roottoreal.res.swigo_proud
import io.github.luffy016.roottoreal.res.swigo_shocked

import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.Tab
import kotlinx.coroutines.delay

/** One stop of SWIGO's tour: the tab she opens, her pose, and what she says. */
private class Stop(val tab: Tab?, val pose: org.jetbrains.compose.resources.DrawableResource, val text: String, val widgetButton: Boolean = false, val lookPicker: Boolean = false)

// Stops that need a platform feature (app blocking, a widget) only show where it exists.
private val STOPS get() = listOfNotNull(
    Stop(Tab.Today, Res.drawable.swigo_happy, "Yatta, you're here! I'm SWIGO, your study ghost. I'll stay with you all the way to the end of your roadmap. Let me show you around!"),
    Stop(Tab.Today, Res.drawable.swigo_proud, "First, make this place yours. Pick the look that feels calm to you. Tap one to try it; you can change it any time in Settings.", lookPicker = true),
    Stop(Tab.Today, Res.drawable.swigo_curious, "This is Quests. Every day is one floor of the dungeon. When you've done a quest, tap its circle and you earn XP. Tap the quest itself to see what to do."),
    Stop(Tab.Today, Res.drawable.swigo_proud, "Do at least one quest a day to keep your streak alive. The flame up top stays grey until you do. Finish them all and the floor is cleared!"),
    Stop(Tab.Today, Res.drawable.swigo_happy, "Every day you keep fills your week chest. It shows up here once your roadmap has started. Chests give coins: tap your coins up top to open the Shop and turn them into streak freezes, so one bad day doesn't break your streak."),
    Stop(Tab.Recite, Res.drawable.swigo_focused, "Training asks quick questions about what you've studied. The ones you miss come back sooner, so a few minutes a day is enough."),
    Stop(Tab.Championship, Res.drawable.swigo_celebrating, "Hero shows your level and rank. Open the Trophy Hall to collect achievements. More XP, higher rank. Sugoi, right?"),
    Stop(Tab.Roadmap, Res.drawable.swigo_shocked, "The Map! Each castle is one stage of your journey, guarded by a boss gate. Lose at a gate and we train for a week, then try again."),
    Stop(Tab.Progress, Res.drawable.swigo_idle, "Log keeps the honest numbers: how much of the plan you've finished and how well you remember it."),
    Stop(Tab.Today, Res.drawable.swigo_angry, if (io.github.luffy016.roottoreal.Env.platform.canBlockApps) "Phone pulling you away? Tap Focus on Quests. F*CK//DISTRACTIONS walls off the apps you pick, kicks you out of Reels and Shorts if you want, and counts every distraction you dodge. I'll be watching!"
        else "Need to concentrate? Tap Focus on Quests for a focus timer. Put everything else away. I'll be watching!"),
    Stop(Tab.Today, Res.drawable.swigo_shocked, "Screen time, here on Quests, reads your phone's own usage numbers, right on the phone. It puts your days before ROOT//TO//REAL next to now and counts the hours you win back. Days under your old average pay coins!")
        .takeIf { io.github.luffy016.roottoreal.Env.platform.hasScreenTime },
    Stop(Tab.Today, Res.drawable.swigo_curious, (if (AppMode.apply) "Up top: the cap opens your university tracker, the picture your vision board, " else "Up top: the picture opens your vision board, ") +
        "the pen your journal, and the gear Settings. Let me tell you about each."),
    Stop(Tab.Today, Res.drawable.swigo_focused, "The cap is your university tracker: deadlines, portals, fees and every checklist in one place. Import your Excel, or bring any spreadsheet: copy our prompt into your own AI and paste its reply. The app itself uploads nothing.")
        .takeIf { AppMode.apply },
    Stop(Tab.Today, Res.drawable.swigo_proud, "In any checklist, tap the clip to keep the file itself: passport, transcripts, LOMs. Add a shared document once and every university that needs it has it. No more digging through folders!")
        .takeIf { AppMode.apply },
    Stop(Tab.Today, Res.drawable.swigo_shocked, "One warning, Boss! Vault files live only inside this app. Uninstall it or clear its data and they're gone, and backups don't carry them. Export the vault zip from Shared documents now and then, and keep your originals.")
        .takeIf { AppMode.apply },
    Stop(Tab.Today, Res.drawable.swigo_happy, "The picture is your vision board: the places and dreams you're working for, with a countdown to each. Open it when the grind feels pointless."),
    Stop(Tab.Today, Res.drawable.swigo_idle, "The pen opens your journal: a few honest lines at the end of the day. The gear has Settings, your backups, and this tour if you want it again."),
    Stop(null, Res.drawable.swigo_pat, "Put me on your home screen! Pat my head, poke my tail and tick quests right from there. I react to everything you do.", widgetButton = true)
        .takeIf { io.github.luffy016.roottoreal.Env.platform.hasWidget },
    Stop(Tab.Today, Res.drawable.swigo_celebrating, "That's the tour! You can replay it any time from Settings. Yoshi, let's go, Boss!"),
)


/**
 * SWIGO introduces herself and walks through the app, switching tabs as she explains each one.
 * Shown once after the first roadmap is added; replayable from Settings. Back or Skip ends it.
 */
@Composable
fun SwigoTour(step: Int, modifier: Modifier, onTab: (Tab) -> Unit, onStep: (Int) -> Unit, onDone: () -> Unit) {
    val stop = STOPS[step]
    val last = step == STOPS.lastIndex
    LaunchedEffect(step) { stop.tab?.let(onTab) }
    BackHandler { if (step > 0) onStep(step - 1) else onDone() }
    // Typewriter text; a tap on the card shows the rest at once.
    var shown by remember(step) { mutableIntStateOf(0) }
    LaunchedEffect(step) { while (shown < stop.text.length) { delay(16); shown++ } }

    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Background.copy(alpha = 0.92f)))), contentAlignment = Alignment.BottomCenter) {
        Card(
            Modifier.fillMaxWidth().padding(16.dp).clickable(remember { MutableInteractionSource() }, null) { shown = stop.text.length },
            shape = ContinuousShape(Radius.Large), border = BorderStroke(1.dp, Gold.copy(alpha = 0.6f)),
            colors = CardDefaults.cardColors(containerColor = CardRaised),
        ) {
            Column(Modifier.padding(16.dp)) {
                // Tall stops (the look picker on a small or zoomed screen) scroll; the buttons below always stay in view.
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.Top) {
                    AnimatedContent(stop.pose, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "pose") { pose ->
                        SwigoPortrait(pose, 104.dp, description = "SWIGO")
                    }
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text("SWIGO", style = MaterialTheme.typography.titleSmall, color = Gold)
                        // The full text, invisible, holds the card's height so it doesn't grow while typing.
                        Box(Modifier.padding(top = 4.dp)) {
                            Text(stop.text, style = MaterialTheme.typography.bodyLarge, color = Color.Transparent)
                            Text(stop.text.take(shown), style = MaterialTheme.typography.bodyLarge, color = Ink,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                }
                if (stop.lookPicker) Box(Modifier.padding(top = 4.dp)) { LookTiles() }
                if (stop.widgetButton) OutlinedButton(onClick = { io.github.luffy016.roottoreal.Env.platform.pinWidget() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("Add SWIGO to my home screen")
                }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!last) TextButton(onClick = onDone) { Label("Skip tour") }
                    // A count, not dots: with 17 stops the dots ran under the buttons on narrow screens.
                    Text("${step + 1} / ${STOPS.size}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Muted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Button(onClick = { if (last) onDone() else onStep(step + 1) }) { Text(if (last) "Let's go!" else "Next") }
                }
            }
        }
    }
}
