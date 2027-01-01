package io.github.luffy016.roottoreal.data

import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.Grade
import io.github.luffy016.rtr.Streaks
import kotlinx.coroutines.flow.first
import io.github.luffy016.rtr.daysBetween
import io.github.luffy016.rtr.minusDays
import kotlinx.datetime.LocalDate

/** The last seven days at a glance; used by the Sunday notification and the in-app week report. */
data class WeekReport(
    val floorsCleared: Int, val floorsTotal: Int, val xp: Int, val answers: Int, val rightPct: Int?, val streak: Int,
    /** Prompts of the questions missed most this week, worst first. */
    val weak: List<String>,
    val nextGate: Int?, val nextGateInDays: Long?, val nextStage: String?,
)

suspend fun Repo.weekReport(a: Active): WeekReport {
    val today = a.today()
    val from = today.minusDays(7)
    // Floors: the 7 finished days before today. XP and answers: the 7 days ending today, so what you just earned shows.
    val since = today.minusDays(6)
    val days = daysFlow(a.enrollment.id).first().filter { LocalDate.parse(it.logicalDate) >= from && LocalDate.parse(it.logicalDate) < today }
    val xp = xpFlow().first().filter { LocalDate.parse(it.logicalDate) >= since }.sumOf { it.amount }
    val attempts = attemptsFlow(a.enrollment.id).first().filter { LocalDate.parse(it.logicalDate) >= since }
    val prompts = a.roadmap.questions.associate { it.id to it.prompt }
    val weak = attempts.filter { it.grade == Grade.AGAIN.name }.groupingBy { it.cardKey }.eachCount().entries
        .sortedByDescending { it.value }.take(3).mapNotNull { prompts[it.key.removeSuffix("~r")] }
    val mission = mission(a)
    val current = (mission.status as? DayStatus.Journey)?.day ?: 0
    val n = a.roadmap.roadmap!!.durationDays
    val gate = (maxOf(current, 1)..n).firstOrNull(a.schedule::isGate)
    val records = a.streakRecords(daysFlow(a.enrollment.id).first(), mission.items.any { it.done })
    return WeekReport(
        floorsCleared = days.count { it.result == "COMPLETE" }, floorsTotal = days.count { it.result !in setOf("PAUSED", "BEFORE_ENROLLMENT") },
        xp = xp, answers = attempts.size, rightPct = if (attempts.isEmpty()) null else attempts.count { it.correct } * 100 / attempts.size,
        streak = Streaks.current(records, a.settings.streak.freezes), weak = weak,
        nextGate = gate, nextGateInDays = gate?.let { daysBetween(today, a.schedule.dateOf(it, a.plan)) },
        nextStage = gate?.let { g -> a.roadmap.phases.firstOrNull { g in it.fromDay..it.toDay }?.title },
    )
}
