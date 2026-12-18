package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.nowMs

import io.github.luffy016.roottoreal.res.Res
import io.github.luffy016.roottoreal.res.swigo_celebrating
import io.github.luffy016.roottoreal.res.swigo_disappointed
import io.github.luffy016.roottoreal.res.swigo_focused
import io.github.luffy016.roottoreal.res.swigo_happy
import io.github.luffy016.roottoreal.res.swigo_proud

import io.github.luffy016.rtr.minusDays
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.luffy016.roottoreal.AppViewModel
import io.github.luffy016.roottoreal.ReciteUi
import io.github.luffy016.roottoreal.data.Card
import io.github.luffy016.rtr.Answers
import io.github.luffy016.rtr.Grade
import io.github.luffy016.rtr.Response
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Composable
fun ReciteScreen(vm: AppViewModel, ui: ReciteUi?, hasRoadmap: Boolean, ready: Int, modifier: Modifier) {
    if (!hasRoadmap) return EmptyState(modifier, "Nothing to practise yet", "Practice questions come with your roadmap.")
    if (ui == null) return TrainingStart(modifier, ready, { vm.startRecite() }, { vm.startRecite(io.github.luffy016.roottoreal.data.Drill.Weak) },
        { vm.startRecite(io.github.luffy016.roottoreal.data.Drill.Speed) })
    // Speed round: a 60-second clock; when it runs out the round ends.
    var now by remember { mutableStateOf(nowMs()) }
    if (ui.endsAt != null) androidx.compose.runtime.LaunchedEffect(ui.endsAt) { while (nowMs() < ui.endsAt) { kotlinx.coroutines.delay(250); now = nowMs() }; now = nowMs() }
    if (ui.endsAt != null && now >= ui.endsAt) return EmptyState(modifier, "Time!", "Speed round: ${ui.correct} right out of ${ui.answered}. ${if (ui.correct >= 15) "Sugoi, Boss!" else "Again tomorrow, faster."}") {
        OutlinedButton(onClick = vm::endRecite, Modifier.padding(top = 16.dp)) { Text("Close") }
    }
    val card = ui.card
    if (card == null) return TrainingDone(vm, ui, modifier)
    // Each question is dealt in from the right; the answered one slides away. Feedback updates in place.
    androidx.compose.animation.AnimatedContent(ui, contentKey = { it.index }, label = "card", transitionSpec = {
        // Short and small: more time learning, less time watching.
        (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(160)) { it / 10 } +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160))) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90))
    }) { u ->
    val c = u.card ?: return@AnimatedContent
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (u.endsAt != null) {
            val left = ((u.endsAt - now) / 1000).coerceAtLeast(0)
            LinearProgressIndicator(progress = { left / 60f }, modifier = Modifier.fillMaxWidth(), color = if (left <= 10) Crimson else Gold)
            Text("Speed round: ${left}s left · ${u.correct} right", style = MaterialTheme.typography.labelLarge, color = Muted)
        } else LinearProgressIndicator(progress = { u.index.toFloat() / u.queue.size }, modifier = Modifier.fillMaxWidth())
        if (u.endsAt == null) Text("Question ${u.index + 1} of ${u.queue.size}" + if (u.answered > 0) ", ${u.correct} right so far" else "",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(c.prompt.replace(Regex("""\{\{([a-z0-9._-]+)\}\}"""), "[ $1 ]"), style = MaterialTheme.typography.headlineSmall)
        val fb = u.feedback
        if (fb == null) key(u.index) { Input(vm, c) } else {
            // Clear verdict with SWIGO's face, the right answer when it was wrong, and the why.
            val good = fb.correct || fb.overridden
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()
                .background((if (good) Emerald else Crimson).copy(alpha = 0.12f), androidx.compose.foundation.shape.RoundedCornerShape(Radius.Medium)).padding(10.dp)) {
                SwigoPortrait(if (good) Res.drawable.swigo_happy else Res.drawable.swigo_disappointed, 56.dp, float = false)
                Column(Modifier.padding(start = 8.dp).weight(1f)) {
                    Text(when { fb.correct -> "Correct!"; fb.overridden -> "OK, counted as correct"; else -> "Not quite" },
                        color = if (good) Emerald else Crimson, style = MaterialTheme.typography.titleMedium)
                    if (!fb.correct) Text("Answer: ${fb.canonical}", style = MaterialTheme.typography.bodyLarge)
                    if (!good) Text("It comes back soon, so it sticks.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
            fb.explanation?.let { Text(richText(it, Gold), style = MaterialTheme.typography.bodyMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::next) { Text("Next") }
                if (fb.overridable) TextButton(onClick = vm::overrideLast) { Text("My answer was right") }
            }
        }
        TextButton(onClick = vm::endRecite) { Text("End session") }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Input(vm: AppViewModel, card: Card) {
    val a = if (card.reverse) card.question.reverse!!.answer else card.question.answer
    when (card.question.type) {
        "recall" -> {
            var text by remember { mutableStateOf("") }
            val submit = { if (text.isNotBlank()) vm.answer(Response.Text(text), text) }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Your answer") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }))
            Button(onClick = submit) { Text("Check") }
        }
        "cloze" -> {
            val ids = a["blanks"]!!.jsonObject.keys.toList()
            val values = remember { mutableStateMapOf<String, String>() }
            ids.forEach { id -> OutlinedTextField(values[id].orEmpty(), { values[id] = it }, Modifier.fillMaxWidth(), label = { Text(id) }, singleLine = true) }
            Button(onClick = { vm.answer(Response.Blanks(values.toMap()), values.toString()) }) { Text("Check") }
        }
        "mcq" -> {
            val options = a["options"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content to it.jsonObject["text"]!!.jsonPrimitive.content }
            val multi = a["correct"]!!.jsonArray.size > 1
            val chosen = remember { mutableStateListOf<String>() }
            val shown = remember(card.key) { if (a["shuffle"]?.jsonPrimitive?.content == "false") options else options.shuffled() }
            if (multi) Text("Select all that apply", style = MaterialTheme.typography.labelMedium)
            shown.forEach { (id, text) ->
                FilterChip(selected = id in chosen, onClick = { if (id in chosen) chosen.remove(id) else { if (!multi) chosen.clear(); chosen.add(id) } }, label = { Text(text) })
            }
            Button(onClick = { vm.answer(Response.Choices(chosen.toSet()), chosen.joinToString()) }, enabled = chosen.isNotEmpty()) { Text("Check") }
        }
        "truefalse" -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { vm.answer(Response.Bool(true), "true") }) { Text("True") }
            Button(onClick = { vm.answer(Response.Bool(false), "false") }) { Text("False") }
        }
        "match" -> {
            val lefts = a["pairs"]!!.jsonArray.map { it.jsonObject["left"]!!.jsonPrimitive.content }
            val rights = remember(card.key) { Answers.matchRights(card.question).shuffled() }
            val pairs = remember { mutableStateMapOf<String, String>() }
            lefts.forEach { l ->
                Text(l, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rights.forEach { r -> FilterChip(selected = pairs[l] == r, onClick = { pairs[l] = r }, label = { Text(r) }) }
                }
            }
            Button(onClick = { vm.answer(Response.Pairs(pairs.toMap()), pairs.toString()) }, enabled = pairs.size == lefts.size) { Text("Check") }
        }
        "order" -> {
            val items = remember(card.key) { a["items"]!!.jsonArray.map { it.jsonPrimitive.content }.shuffled().toMutableStateList() }
            items.forEachIndexed { i, s ->
                Row {
                    Text("${i + 1}. $s", Modifier.weight(1f).padding(top = 12.dp))
                    TextButton(onClick = { if (i > 0) items.add(i - 1, items.removeAt(i)) }, enabled = i > 0) { Text("Up") }
                    TextButton(onClick = { if (i < items.lastIndex) items.add(i + 1, items.removeAt(i)) }, enabled = i < items.lastIndex) { Text("Down") }
                }
            }
            Button(onClick = { vm.answer(Response.Order(items.toList()), items.joinToString(" > ")) }) { Text("Check") }
        }
        "flashcard" -> {
            var shown by remember { mutableStateOf(false) }
            if (!shown) Button(onClick = { shown = true }) { Text("Show answer") } else {
                Text(a["text"]!!.jsonPrimitive.content, style = MaterialTheme.typography.titleMedium)
                Text("How well did you remember it?", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Grade.AGAIN to "Forgot", Grade.HARD to "Hard", Grade.GOOD to "Got it", Grade.EASY to "Easy").forEach { (g, l) ->
                        OutlinedButton(onClick = { vm.grade(g) }) { Text(l) }
                    }
                }
            }
        }
        else -> Text("This question type isn't supported by this app version.")
    }
}

private fun <T> List<T>.toMutableStateList() = mutableStateListOf<T>().also { it.addAll(this) }

/** Before a session: SWIGO, how many questions and roughly how long, one button. */
@Composable
private fun TrainingStart(modifier: Modifier, ready: Int, onStart: () -> Unit, onWeak: () -> Unit, onSpeed: () -> Unit) {
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        SwigoPortrait(if (ready > 0) Res.drawable.swigo_focused else Res.drawable.swigo_proud, 140.dp)
        Text(if (ready > 0) "$ready questions ready" else "All caught up", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
        Text(if (ready > 0) "About ${maxOf(1, (ready * 15 + 59) / 60)} min. The ones you miss come back sooner, the ones you know come back later."
            else "New questions unlock as you reach the floors that teach them.",
            style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        if (ready > 0) Button(onClick = onStart, Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = 52.dp)) { Text("Start training") }
        // Extra drills: practice only, they never move your review schedule.
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Modifier.weight(1f), radius = Radius.Medium, onClick = onWeak) {
                Text("Weak cards", style = MaterialTheme.typography.titleSmall); Text("the ones you miss most", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Tile(Modifier.weight(1f), radius = Radius.Medium, onClick = onSpeed) {
                Text("Speed round", style = MaterialTheme.typography.titleSmall); Text("60 seconds, go!", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
    }
}

/** End of a session: SWIGO's verdict, the score, and how it compares with your usual (last 30 days of reviews). */
@Composable
private fun TrainingDone(vm: AppViewModel, ui: io.github.luffy016.roottoreal.ReciteUi, modifier: Modifier) {
    if (ui.answered == 0) return EmptyState(modifier, "All caught up", "No questions are due right now.") {
        OutlinedButton(onClick = vm::endRecite, Modifier.padding(top = 16.dp)) { Text("Close") }
    }
    val pct = ui.correct * 100 / ui.answered
    val e = vm.today.collectAsState().value?.active?.enrollment?.id
    val attempts by (e?.let { vm.repo.attemptsFlow(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsState(emptyList())
    val usual = remember(attempts.size) {
        val since = io.github.luffy016.rtr.today().minusDays(30).toString()
        attempts.filter { it.scheduling && it.logicalDate >= since }.takeIf { it.size >= 20 }?.let { a -> a.count { it.correct } * 100 / a.size }
    }
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        SwigoPortrait(if (pct >= 80) Res.drawable.swigo_celebrating else if (pct >= 50) Res.drawable.swigo_proud
            else Res.drawable.swigo_focused, 140.dp)
        Text(if (pct >= 80) "Training done. Sugoi!" else "Training done", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
        CountingText(pct, MaterialTheme.typography.displaySmall, Gold, format = { "$it%" })
        Text("${ui.correct} of ${ui.answered} right" + (usual?.let { u -> when { pct > u -> ", above your usual $u%"; pct < u -> ", your usual is $u%"; else -> ", right on your usual" } } ?: ""),
            style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text("Missed ones come back sooner; the ones you knew come back later.", style = MaterialTheme.typography.bodySmall, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        Button(onClick = vm::endRecite, Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = 52.dp)) { Text("Done") }
    }
}
