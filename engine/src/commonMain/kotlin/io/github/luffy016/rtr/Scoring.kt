package io.github.luffy016.rtr

import kotlinx.datetime.LocalDate
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** docs/07-championship-scoring.md. XP is motivation only; never progress or mastery. */
object Xp {
    fun forTask(t: Task, s: Scoring): Int {
        val base = (t.durationMinutes * s.taskXp.perMinute).roundToInt().coerceIn(s.taskXp.min, s.taskXp.max)
        val mult = (s.typeMultipliers[t.type] ?: 1.0).coerceIn(0.0, 3.0) * (s.priorityMultipliers[t.priority] ?: 1.0).coerceIn(0.0, 3.0)
        return (t.xp ?: (base * mult).roundToInt()).coerceIn(0, 1000)
    }

    fun xpForLevel(level: Int) = 50 * level * (level - 1)
    fun level(xp: Int) = floor((1 + sqrt(1 + 0.08 * xp)) / 2).toInt()

    fun levelTitle(level: Int, titles: List<String>): String? = when {
        titles.isEmpty() -> null
        level <= titles.size -> titles[level - 1]
        else -> "${titles.last()} ${roman(level - titles.size + 1)}"
    }

    private fun roman(n: Int): String {
        val v = listOf(10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"); var x = n; val sb = StringBuilder()
        v.forEach { (k, s) -> while (x >= k) { sb.append(s); x -= k } }
        return sb.toString()
    }

    /** Daily score 0..100 (07 §4.1): execution 60, recall 25, focus 15, unused weights redistributed. */
    fun dailyScore(requiredDone: Int, requiredTotal: Int, reciteCorrect: Int, reciteAnswered: Int, reciteTarget: Int, focusMin: Int, focusTarget: Int): Int {
        val parts = buildList {
            if (requiredTotal > 0) add(60.0 to requiredDone.toDouble() / requiredTotal)
            if (reciteTarget > 0) add(25.0 to if (reciteAnswered == 0) 0.0 else reciteCorrect.toDouble() / reciteAnswered * minOf(1.0, reciteAnswered.toDouble() / reciteTarget))
            if (focusTarget > 0) add(15.0 to minOf(1.0, focusMin.toDouble() / focusTarget))
        }
        if (parts.isEmpty()) return 0
        return (parts.sumOf { it.first * it.second } / parts.sumOf { it.first } * 100).roundToInt()
    }
}

object Streaks {
    /**
     * Consecutive days with at least one quest done (complete or partial; rest counts too), ending at the latest record.
     * Paused and before-enrollment days are skipped. Owner rule: one quest a day keeps the streak, as in Duolingo.
     */
    fun current(records: List<DayRecord>, freezes: Freezes?): Int = run(records, freezes).first
    fun longest(records: List<DayRecord>, freezes: Freezes?): Int = run(records, freezes).second

    /** Today isn't closed until tomorrow: count it as soon as one quest is done today, so the streak grows on the first tick. */
    fun withToday(records: List<DayRecord>, today: LocalDate, activeToday: Boolean): List<DayRecord> =
        if (activeToday && records.none { it.date == today }) records + DayRecord(today, null, DayResult.PARTIAL, 0, 0) else records

    private fun run(records: List<DayRecord>, freezes: Freezes?): Pair<Int, Int> {
        var cur = 0; var best = 0; var held = 0; var sinceEarn = 0
        records.sortedBy { it.date }.forEach { r ->
            when (r.result) {
                DayResult.COMPLETE, DayResult.PARTIAL, DayResult.REST, DayResult.MAINTENANCE -> {
                    cur++; best = maxOf(best, cur)
                    if (freezes != null && ++sinceEarn >= freezes.earnEveryDays) { held = minOf(freezes.max, held + 1); sinceEarn = 0 }
                }
                DayResult.PAUSED, DayResult.BEFORE_ENROLLMENT -> {}
                else -> if (held > 0) held-- else { cur = 0; sinceEarn = 0 }
            }
        }
        return cur to best
    }
}
