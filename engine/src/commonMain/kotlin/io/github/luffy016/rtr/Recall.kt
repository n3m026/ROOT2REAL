package io.github.luffy016.rtr

import kotlinx.datetime.LocalDate
import okio.ByteString.Companion.encodeUtf8
import kotlin.math.roundToInt

enum class Grade { AGAIN, HARD, GOOD, EASY }
enum class SrState { NEW, LEARNING, REVIEW, RELEARNING }
enum class Mastery { NOT_ASSESSED, LEARNING, FAMILIAR, PROFICIENT, MASTERED }

/** One answer to a card, as stored. [scheduling] = due/new card in Daily Recite or a quiz (06 §4.2). */
data class Attempt(val date: LocalDate, val grade: Grade, val scheduling: Boolean, val overridden: Boolean = false)

data class CardState(
    val state: SrState = SrState.NEW,
    val intervalDays: Int = 0,
    val easeMilli: Int = 2500,
    val due: LocalDate? = null,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReview: LocalDate? = null,
    val lapseInterval: Int = 1,
    val lastLapseDate: LocalDate? = null,
)

/** rtr-sr-1, docs/06-spaced-repetition.md. Pure: state is a fold over attempts. */
class SrScheduler(preset: String = "standard", private val maxInterval: Int = 180) {
    private data class P(val grad: Int, val easy: Int, val startEase: Int, val lapseFactor: Double, val easyBonus: Double, val cap: Int)
    private val p = when (preset) {
        "gentle" -> P(1, 4, 2600, 0.5, 1.3, 365)
        "intensive" -> P(1, 3, 2300, 0.0, 1.2, 90)
        else -> P(1, 4, 2500, 0.0, 1.3, 180)
    }

    fun replay(cardKey: String, attempts: List<Attempt>): CardState = attempts.fold(CardState(easeMilli = p.startEase)) { s, a -> apply(cardKey, s, a) }

    fun apply(cardKey: String, s: CardState, a: Attempt): CardState {
        val grade = if (a.overridden) Grade.GOOD else a.grade
        if (!a.scheduling) {
            // Early success is weak evidence; a failure counts as a lapse, at most once per day.
            if (grade != Grade.AGAIN || s.state != SrState.REVIEW || s.lastLapseDate == a.date) return s
        }
        val t = s.lastReview?.let { daysBetween(it, a.date).toInt() } ?: 0
        val e = s.easeMilli / 1000.0
        val next = when (s.state) {
            SrState.NEW, SrState.LEARNING -> when (grade) {
                Grade.AGAIN -> s.copy(state = SrState.LEARNING, intervalDays = 1)
                Grade.EASY -> s.copy(state = SrState.REVIEW, intervalDays = p.easy, easeMilli = s.easeMilli + 150, reps = s.reps + 1)
                else -> s.copy(state = SrState.REVIEW, intervalDays = p.grad, reps = s.reps + 1)
            }
            SrState.REVIEW -> when (grade) {
                Grade.AGAIN -> {
                    val li = maxOf(1, (s.intervalDays * p.lapseFactor).roundToInt())
                    s.copy(state = SrState.RELEARNING, intervalDays = 1, lapseInterval = li, lapses = s.lapses + 1, easeMilli = s.easeMilli - 200, lastLapseDate = a.date)
                }
                Grade.HARD -> s.copy(intervalDays = maxOf(s.intervalDays + 1, (s.intervalDays * 1.2).roundToInt()), easeMilli = s.easeMilli - 150, reps = s.reps + 1)
                Grade.GOOD -> s.copy(intervalDays = maxOf(s.intervalDays + 1, (maxOf(s.intervalDays, t) * e).roundToInt()), reps = s.reps + 1)
                Grade.EASY -> s.copy(intervalDays = maxOf(s.intervalDays + 1, (maxOf(s.intervalDays, t) * e * p.easyBonus).roundToInt()), easeMilli = s.easeMilli + 150, reps = s.reps + 1)
            }
            SrState.RELEARNING -> if (grade == Grade.AGAIN) s.copy(intervalDays = 1) else s.copy(state = SrState.REVIEW, intervalDays = s.lapseInterval, reps = s.reps + 1)
        }
        val ease = next.easeMilli.coerceIn(1300, 3000)
        var interval = next.intervalDays.coerceIn(1, minOf(p.cap, maxInterval))
        if (interval >= 3) interval += (interval * fuzz(cardKey, next.reps)).roundToInt()
        return next.copy(easeMilli = ease, intervalDays = interval, due = a.date.plusDays(interval.toLong()), lastReview = a.date)
    }

    /** Deterministic ±5 % spread from SHA-256(cardKey:reps). */
    private fun fuzz(cardKey: String, reps: Int): Double {
        val b = "$cardKey:$reps".encodeUtf8().sha256().toByteArray()
        val u = ((b[0].toInt() and 0xFF) shl 8 or (b[1].toInt() and 0xFF)) / 65535.0
        return (u - 0.5) * 0.1
    }
}

object MasteryRules {
    /** docs/06 §5. Overridden answers never count toward thresholds. */
    fun classify(attempts: List<Attempt>, s: CardState, today: LocalDate): Mastery {
        if (attempts.isEmpty()) return Mastery.NOT_ASSESSED
        val good = attempts.filter { it.scheduling && !it.overridden && it.grade != Grade.AGAIN }
        val goodDates = good.map { it.date }.distinct()
        val last5 = attempts.takeLast(5)
        val accuracy = last5.count { it.grade != Grade.AGAIN } * 100 / last5.size
        val sched = attempts.filter { it.scheduling }
        val recentLapse = sched.takeLast(3).any { it.grade == Grade.AGAIN && !it.overridden }
        val gapBeforeLastGood = good.lastOrNull()?.let { last ->
            sched.filter { it.date < last.date }.maxOfOrNull { it.date }?.let { daysBetween(it, last.date) } ?: 0
        } ?: 0
        val level = when {
            s.state != SrState.REVIEW || goodDates.size < 2 -> Mastery.LEARNING
            goodDates.size >= 4 && gapBeforeLastGood >= 21 && !recentLapse -> Mastery.MASTERED
            s.intervalDays >= 10 && goodDates.size >= 3 && accuracy >= 80 -> Mastery.PROFICIENT
            s.intervalDays >= 3 -> Mastery.FAMILIAR
            else -> Mastery.LEARNING
        }
        // Needs refresh: retention is uncertain when long overdue.
        val overdue = s.due?.let { daysBetween(it, today) } ?: 0
        return if (overdue > maxOf(7, s.intervalDays) && level > Mastery.FAMILIAR) Mastery.FAMILIAR else level
    }
}

/** Daily Recite queue, RTR §12.3 and docs/06 §4.3. */
object ReciteQueue {
    fun build(
        unlocked: List<String>,            // card keys in roadmap order
        states: Map<String, CardState>,
        today: LocalDate,
        perDay: Int,
        maxNew: Int,
        newAlreadyToday: Int = 0,
    ): List<String> {
        val due = states.filter { (k, s) -> k in unlocked && s.due != null && s.due <= today }
            .entries.sortedByDescending { (_, s) -> daysBetween(s.due!!, today).toDouble() / maxOf(1, s.intervalDays) }
            .map { it.key }
        val suspendNew = due.size >= 2 * perDay // protection against an overdue wall
        val fresh = if (suspendNew) emptyList() else unlocked.filter { it !in states }.take(maxOf(0, maxNew - newAlreadyToday))
        return (due + fresh).take(perDay)
    }
}
