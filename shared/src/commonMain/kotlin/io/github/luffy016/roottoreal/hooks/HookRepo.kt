package io.github.luffy016.roottoreal.hooks

import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.data.Active
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.record
import io.github.luffy016.roottoreal.data.streakRecords
import io.github.luffy016.roottoreal.nowMs
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.TaskState
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.random.Random
import kotlin.time.Instant

private fun minuteOf(at: Long, zone: TimeZone) = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone).let { it.hour * 60 + it.minute }

/** Rolls a chest, writes its once-only ledger row ([key]) and puts it in the queue to open. No-op if [key] was used. */
suspend fun Repo.chest(a: Active, kind: String, key: String, big: Boolean = false, coins: Int = 0) {
    val (rolled, rare) = Rewards.roll(Hooks.state.value, Random.Default, skins = Env.platform.hasWidget, big = big)
    // Same kind of reward shown once: "+10 coins" and "+13 coins" become "+23 coins".
    val rewards = (listOfNotNull(Reward("coins", coins).takeIf { coins > 0 }) + rolled)
        .groupBy { it.type to it.item }.map { (_, same) -> same.first().copy(amount = same.sumOf { it.amount }) }
    // The ledger row is the guard: a quest reopened and ticked again never rolls a second chest.
    if (!ledger(a, key, rewards.filter { it.type == "xp" }.sumOf { it.amount }, if (big) "Week chest" else "Chest")) return
    Hooks.update { Rewards.apply(it, rewards, rare, nowMs()).copy(chests = it.chests + Chest(kind, rewards)) }
}

/** After today's first activity: the streak may have reached a 7th day, which fills the week and opens the big chest. */
suspend fun Repo.afterActivity(a: Active) {
    val streak = Streaks.current(a.streakRecords(daysFlow(a.enrollment.id).first(), true), a.settings.streak.freezes)
    if (streak > 0 && streak % 7 == 0) chest(a, "week", "week:${a.enrollment.id}:${a.today()}", big = true)
}

/** The minimum day: 10 minutes of focus keeps the streak even with no quest done. */
suspend fun Repo.keepDay(a: Active) {
    val today = a.today().toString()
    if (today in Hooks.state.value.kept) return
    Hooks.update { it.copy(kept = it.kept + today) }
    afterActivity(a)
}

/** Today's side quest and how far along it is (capped at its goal). */
suspend fun Repo.bonus(a: Active): Pair<Rewards.Bonus, Int> {
    val today = a.today(); val d = today.toString(); val e = a.enrollment.id
    val b = Rewards.bonusFor(today, a.roadmap.questions.isNotEmpty())
    val m = mission(a)
    val n = when (b.id) {
        "cards" -> attemptsFlow(e).first().count { it.logicalDate == d }
        "early" -> if (xpWith("task:$e:").any { it.logicalDate == d && it.amount > 0 && minuteOf(it.at, a.zone) < 12 * 60 }) 1 else 0
        "two" -> m.items.count { it.done }
        "focus" -> if (d in Hooks.state.value.kept) 1 else 0
        "journal" -> if (journalFlow(e).first().any { it.logicalDate == d && it.text.isNotBlank() }) 1 else 0
        else -> m.items.filter { it.task.priority == "required" }.let { r -> if (r.isNotEmpty() && r.all { it.done }) 1 else 0 }
    }
    return b to n.coerceAtMost(b.goal)
}

/** Opens the side quest's chest once it's done (once a day, by its ledger row). */
suspend fun Repo.claimBonus(a: Active) {
    val (b, n) = bonus(a)
    if (n >= b.goal) chest(a, "bonus", "bonus:${a.enrollment.id}:${a.today()}")
}

/** Saves today's [Snapshot] for F*CK//DISTRACTIONS, the widget and reminders, and returns it. */
suspend fun Repo.snapshot(a: Active): Snapshot {
    val e = a.enrollment.id
    val today = a.today()
    val m = mission(a)
    val days = daysFlow(e).first()
    val h = Hooks.state.value
    val done = m.items.any { it.done } || today.toString() in h.kept
    val (away, last) = Hooks.away(days.map { it.record() }, h.kept)
    val open = m.items.filter { !it.done && it.state != TaskState.SKIPPED && it.state != TaskState.LOCKED }
    val ticks = xpWith("task:$e:").filter { it.amount > 0 }.groupBy { it.logicalDate }.entries
        .sortedByDescending { it.key }.take(14).map { (_, rows) -> minuteOf(rows.minOf { it.at }, a.zone) }
    return Snapshot(
        date = today.toString(), done = done,
        left = m.items.count { it.task.priority == "required" && !it.done && it.state != TaskState.SKIPPED },
        away = if (done) 0 else away,
        // With today counted, minus today when it isn't done yet: the streak one quest keeps (or brings back).
        stake = Streaks.current(a.streakRecords(days, true), a.settings.streak.freezes).let { if (done) it else (it - 1).coerceAtLeast(0) },
        next = (open.firstOrNull { it.task.priority == "required" } ?: open.firstOrNull())?.task?.title,
        floor = (m.status as? DayStatus.Journey)?.day, boss = m.dayType == "assessment",
        lastActive = (if (done) today else last)?.toString(), habit = Hooks.habitMinute(ticks),
    ).also(Hooks::saveSnapshot)
}
