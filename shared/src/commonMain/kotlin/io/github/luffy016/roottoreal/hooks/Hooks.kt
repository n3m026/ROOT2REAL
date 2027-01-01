package io.github.luffy016.roottoreal.hooks

import io.github.luffy016.roottoreal.store
import io.github.luffy016.rtr.DayRecord
import io.github.luffy016.rtr.DayResult
import io.github.luffy016.rtr.Freezes
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.daysBetween
import io.github.luffy016.rtr.minusDays
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One thing inside a chest: coins, XP, a streak freeze, a cosmetic ([item]) or a double-XP hour. */
@Serializable data class Reward(val type: String, val amount: Int = 0, val item: String? = null)

/** A chest waiting to be opened on screen. [kind]: quest, bonus or week (the big one on every 7th streak day). */
@Serializable data class Chest(val kind: String, val rewards: List<Reward>)

/** The promise signed on day 1: the words and the finger-drawn signature (strokes of x,y pairs from 0 to 1). */
@Serializable data class Pledge(val text: String, val strokes: List<List<Float>>, val date: String)

/**
 * Everything the pull-back loop keeps: coins, freezes, cosmetics, chests not yet opened, days kept by a short
 * focus, days saved by a freeze, the pledge, and which celebrations were already shown.
 */
@Serializable data class HookState(
    val coins: Int = 0,
    val freezes: Int = 0,
    val owned: Set<String> = emptySet(),
    val outfit: String? = null,
    val skin: String? = null,
    /** Quests earn double XP until this time (ms). */
    val doubleUntil: Long = 0,
    /** Chests since the last rare one; the pity rule makes the next one rare at [Rewards.PITY]. */
    val sinceRare: Int = 0,
    /** Days kept by 10 minutes of focus (the minimum day): they count for the streak like a partly done day. */
    val kept: Set<String> = emptySet(),
    /** Missed days a freeze was spent on: they don't break the streak. */
    val frozen: Set<String> = emptySet(),
    val chests: List<Chest> = emptyList(),
    val pledge: Pledge? = null,
    val pledgeSkipped: Boolean = false,
    /** Streak milestones already celebrated ("7:2027-01-12"). */
    val moments: Set<String> = emptySet(),
    /** Story chapters already announced. */
    val chapters: Int = 0,
)

/**
 * What today looks like, saved whenever the app, the widget or a reminder looks at the plan. F*CK//DISTRACTIONS reads it
 * instantly (no database in the accessibility callback) and iOS plans a week of reminders from it.
 */
@Serializable data class Snapshot(
    val date: String,
    /** A quest done today, or the day kept by focus. */
    val done: Boolean,
    /** Required quests still open today. */
    val left: Int,
    /** Missed days in a row before today. */
    val away: Int,
    /** The streak that one quest today keeps (or brings back after one missed day). */
    val stake: Int,
    val next: String?,
    /** Today's floor; null when the journey isn't running (not started, camp, no plan). */
    val floor: Int?,
    val boss: Boolean,
    val lastActive: String?,
    /** Learned minute of the day for the first reminder, from when the first quest usually gets done. */
    val habit: Int?,
)

/** The hooks state: one JSON value in the "hooks" store, so it survives updates and rides along in backups. */
object Hooks {
    private val json = Json { ignoreUnknownKeys = true }
    private fun prefs() = store("hooks")
    private val _state by lazy { MutableStateFlow(read()) }
    val state: StateFlow<HookState> get() = _state

    private fun read(): HookState =
        prefs().getString("state", null)?.let { runCatching { json.decodeFromString(HookState.serializer(), it) }.getOrNull() } ?: HookState()

    // shortcut: two writers in the same instant can save the older value last; all writes are one-off taps or quest ticks.
    fun update(f: (HookState) -> HookState) {
        _state.update(f)
        prefs().edit().putString("state", json.encodeToString(HookState.serializer(), _state.value)).apply()
    }

    fun export(): String = json.encodeToString(HookState.serializer(), _state.value)
    fun restore(text: String) { runCatching { json.decodeFromString(HookState.serializer(), text) }.getOrNull()?.let { s -> update { s } } }

    fun snapshot(): Snapshot? = prefs().getString("snap", null)?.let { runCatching { json.decodeFromString(Snapshot.serializer(), it) }.getOrNull() }
    fun saveSnapshot(s: Snapshot) = prefs().edit().putString("snap", json.encodeToString(Snapshot.serializer(), s)).apply()

    /**
     * Streak records with the hooks applied. Kept days count as partly done, frozen days are skipped, and one missed
     * day between two active days is forgiven (never miss twice), at most once a week. [activeToday]: the open day
     * counts as active, which is what lets yesterday's miss be forgiven.
     */
    fun mapped(records: List<DayRecord>, kept: Set<String>, frozen: Set<String>, activeToday: Boolean): List<DayRecord> {
        val r = records.sortedBy { it.date }.map {
            when {
                it.result != DayResult.MISSED -> it
                it.date.toString() in kept -> it.copy(result = DayResult.PARTIAL)
                it.date.toString() in frozen -> it.copy(result = DayResult.PAUSED)
                else -> it
            }
        }.toMutableList()
        val counted = r.indices.filter { r[it].result != DayResult.PAUSED && r[it].result != DayResult.BEFORE_ENROLLMENT }
        var lastForgiven: LocalDate? = null
        counted.forEachIndexed { k, i ->
            if (r[i].result != DayResult.MISSED) return@forEachIndexed
            val prevActive = k > 0 && r[counted[k - 1]].result != DayResult.MISSED
            val nextActive = if (k == counted.lastIndex) activeToday else r[counted[k + 1]].result != DayResult.MISSED
            val weekSince = lastForgiven?.let { daysBetween(it, r[i].date) >= 7 } ?: true
            if (prevActive && nextActive && weekSince) { r[i] = r[i].copy(result = DayResult.PAUSED); lastForgiven = r[i].date }
        }
        return r
    }

    /**
     * Spends freezes on missed days of the last week that would otherwise end a live streak. Misses that a comeback
     * today could still forgive are left alone, so a freeze is never wasted on them.
     */
    fun settle(records: List<DayRecord>, today: LocalDate, roadmap: Freezes?, s0: HookState): HookState {
        var s = s0
        while (s.freezes > 0) {
            val m = mapped(records, s.kept, s.frozen, activeToday = true)
            val i = m.indices.firstOrNull { i ->
                m[i].result == DayResult.MISSED && m[i].date >= today.minusDays(7) &&
                    Streaks.current(m.subList(0, i), roadmap) > 0 && Streaks.current(m.subList(0, i + 1), roadmap) == 0
            } ?: break
            s = s.copy(freezes = s.freezes - 1, frozen = s.frozen + m[i].date.toString())
        }
        return s
    }

    /** Missed days in a row before [today] (frozen ones too: SWIGO still noticed), and the last active day. */
    fun away(records: List<DayRecord>, kept: Set<String>): Pair<Int, LocalDate?> {
        var n = 0
        for (r in records.sortedByDescending { it.date }) when {
            r.result == DayResult.PAUSED || r.result == DayResult.BEFORE_ENROLLMENT -> {}
            r.result == DayResult.MISSED && r.date.toString() !in kept -> n++
            else -> return n to r.date
        }
        return n to null
    }

    /** The usual first-quest time minus 15 minutes, between 07:00 and 19:00; null with fewer than 3 days to learn from. */
    fun habitMinute(firstTicks: List<Int>): Int? {
        if (firstTicks.size < 3) return null
        val median = firstTicks.sorted()[firstTicks.size / 2]
        return (median - 15).coerceIn(7 * 60, 19 * 60)
    }
}
