package io.github.luffy016.roottoreal.ui

import kotlinx.datetime.format
import kotlinx.datetime.format.char
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun EmptyState(modifier: Modifier = Modifier, title: String, body: String, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action?.invoke()
    }
}

/** "2 h", "1 h 30 min", "30 min": no "120m" for people to decode. */
fun duration(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** "Sat, Nov 28" */
private val FRIENDLY = kotlinx.datetime.LocalDate.Format {
    dayOfWeek(kotlinx.datetime.format.DayOfWeekNames.ENGLISH_ABBREVIATED); chars(", ")
    monthName(kotlinx.datetime.format.MonthNames.ENGLISH_ABBREVIATED); char(' '); day(kotlinx.datetime.format.Padding.NONE)
}
fun friendlyDate(d: kotlinx.datetime.LocalDate): String = d.format(FRIENDLY)

/** Progress as text: "0.6%" for a small start instead of "0%", whole numbers from 10% up, "100%" only when done. */
fun percentLabel(done: Int, total: Int): String {
    if (total <= 0 || done <= 0) return "0%"
    if (done >= total) return "100%"
    val p = done * 100.0 / total
    return if (p < 10) "%.1f%%".format(java.util.Locale.ROOT, p).replace(".0%", "%") else "${p.toInt().coerceAtMost(99)}%"
}

/** 17642 -> "17,642" in the phone's locale. */
fun grouped(n: Int): String = java.text.NumberFormat.getIntegerInstance().format(n)

/** One sentence about the week, from stored numbers only (tested). */
fun weeklyStory(floors: Int, quests: Int, sessions: Int, accNow: Int?, accPrev: Int?, trophies: Int): String {
    if (floors == 0 && quests == 0 && sessions == 0) return "A quiet week in the dungeon. One quest is all it takes to set off again."
    val parts = buildList {
        if (floors > 0) add("conquered ${if (floors == 1) "1 floor" else "$floors floors"}")
        if (quests > 0) add("completed ${if (quests == 1) "1 quest" else "$quests quests"}")
        if (sessions > 0) add("trained on ${if (sessions == 1) "1 day" else "$sessions days"}")
    }
    val list = if (parts.size > 1) parts.dropLast(1).joinToString(", ") + " and " + parts.last() else parts.single()
    val acc = when {
        accNow == null -> ""
        accPrev != null && accNow > accPrev -> " Training accuracy climbed from $accPrev% to $accNow%."
        accPrev != null && accNow < accPrev -> " Training accuracy dipped from $accPrev% to $accNow%; the weak cards drill helps."
        else -> " Training accuracy held at $accNow%."
    }
    val t = when (trophies) { 0 -> ""; 1 -> " You unlocked a trophy."; else -> " You unlocked $trophies trophies." }
    return "This week you $list.$acc$t"
}
