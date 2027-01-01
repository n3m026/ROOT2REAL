package io.github.luffy016.roottoreal.hooks

import io.github.luffy016.rtr.DayRecord
import io.github.luffy016.rtr.DayResult
import io.github.luffy016.rtr.Streaks
import io.github.luffy016.rtr.plusDays
import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HooksTest {
    private val d0 = LocalDate(2027, 1, 4) // a Monday
    private fun days(vararg r: DayResult) = r.mapIndexed { i, x -> DayRecord(d0.plusDays(i), i + 1, x, 0, 0) }
    private val C = DayResult.COMPLETE
    private val M = DayResult.MISSED
    private fun streak(r: List<DayRecord>) = Streaks.current(r, null)
    private fun snap(away: Int, stake: Int = 5, done: Boolean = false, last: String? = null) =
        Snapshot("2027-01-20", done, 2, away, stake, "Read chapter 3", 12, false, last, null)

    @Test fun oneMissBetweenActiveDaysIsForgiven() {
        val r = days(C, C, C, M)
        assertEquals(0, streak(Hooks.mapped(r, emptySet(), emptySet(), activeToday = false)), "not back yet: the streak is at stake")
        assertEquals(3, streak(Hooks.mapped(r, emptySet(), emptySet(), activeToday = true)), "comeback today: the miss is skipped")
    }

    @Test fun twoMissesInARowBreakTheStreak() {
        assertEquals(0, streak(Hooks.mapped(days(C, C, M, M), emptySet(), emptySet(), activeToday = true)))
    }

    @Test fun forgivenAtMostOnceAWeek() {
        // C C M C M C: the second miss is 2 days after the first forgiven one.
        val r = Hooks.mapped(days(C, C, M, C, M, C), emptySet(), emptySet(), activeToday = true)
        assertEquals(1, streak(r))
    }

    @Test fun keptAndFrozenDaysCount() {
        val r = days(C, M, M, C)
        assertEquals(3, streak(Hooks.mapped(r, setOf(r[1].date.toString()), emptySet(), true)), "kept day counts, next miss forgiven")
        assertEquals(2, streak(Hooks.mapped(r, emptySet(), setOf(r[1].date.toString()), true)), "frozen day skipped, next miss forgiven")
    }

    @Test fun settleSpendsAFreezeOnlyWhenNeeded() {
        val today = d0.plusDays(4)
        val one = Hooks.settle(days(C, C, C, M), today, null, HookState(freezes = 1))
        assertEquals(1, one.freezes, "a single miss can still be forgiven by a comeback: keep the freeze")
        val two = Hooks.settle(days(C, C, M, M), today, null, HookState(freezes = 2))
        assertEquals(1, two.freezes)
        assertEquals(setOf(d0.plusDays(2).toString()), two.frozen)
        assertEquals(2, streak(Hooks.mapped(days(C, C, M, M), emptySet(), two.frozen, activeToday = true)))
        val none = Hooks.settle(days(M, M, M), today, null, HookState(freezes = 2))
        assertEquals(2, none.freezes, "no streak to save")
    }

    @Test fun awayCountsMissesSinceTheLastActiveDay() {
        assertEquals(2 to d0.plusDays(1), Hooks.away(days(C, C, M, M), emptySet()))
        assertEquals(0 to d0.plusDays(2), Hooks.away(days(C, M, C), emptySet()))
        assertEquals(3 to null, Hooks.away(days(M, M, M), emptySet()))
    }

    @Test fun habitIsTheMedianMinus15Clamped() {
        assertNull(Hooks.habitMinute(listOf(600, 610)))
        assertEquals(18 * 60 + 45, Hooks.habitMinute(listOf(19 * 60, 19 * 60, 23 * 60)))
        assertEquals(7 * 60, Hooks.habitMinute(listOf(30, 60, 90)), "after-midnight ticks never wake you at night")
    }

    @Test fun ladderEscalatesThenStops() {
        val today = LocalDate(2027, 1, 20)
        assertEquals(listOf("mission", "evening", "last"), Nudges.plan(snap(0), 480, today).map { it.kind })
        assertEquals(listOf("mission", "evening"), Nudges.plan(snap(0, stake = 0), 480, today).map { it.kind }, "no last call with nothing at stake")
        assertTrue(Nudges.plan(snap(1), 480, today).first().title.startsWith("Comeback"))
        assertEquals(1, Nudges.plan(snap(3), 480, today).size)
        assertTrue("stop" in Nudges.plan(snap(7), 480, today).single().body)
        assertTrue(Nudges.plan(snap(0, done = true), 480, today).isEmpty())
        assertTrue(Nudges.plan(snap(0).copy(floor = null), 480, today).isEmpty())
        Nudges.plan(snap(0), 480, today).forEach { assertTrue(it.minute in Nudges.QUIET_END until Nudges.QUIET_START) }
    }

    @Test fun freshStartOfferComesOnceOnAMondayOrThe1st() {
        val last = LocalDate(2027, 1, 6) // a Wednesday
        val offer = Nudges.offerDate(last)
        assertEquals(LocalDate(2027, 1, 18), offer) // first Monday on or after Jan 15
        assertEquals(1, Nudges.plan(snap(11, last = last.toString()), 480, offer).size)
        assertTrue(Nudges.plan(snap(12, last = last.toString()), 480, offer.plusDays(1)).isEmpty())
        assertEquals(LocalDate(2027, 2, 1), Nudges.offerDate(LocalDate(2027, 1, 21)))
    }

    @Test fun pityGuaranteesARare() {
        val rnd = Random(1)
        var s = HookState(freezes = Rewards.MAX_FREEZES)
        var gap = 0; var worst = 0
        repeat(500) {
            val (r, rare) = Rewards.roll(s, rnd, skins = true)
            s = Rewards.apply(s, r, rare, 0).copy(owned = emptySet())
            gap = if (rare) 0 else gap + 1; worst = maxOf(worst, gap)
        }
        assertTrue(worst <= Rewards.PITY, "at most ${Rewards.PITY} chests without a rare one, got $worst")
        assertTrue(s.coins > 0)
    }

    @Test fun bigChestGivesAnItemAndCoinsAndOwnedItemsBecomeCoins() {
        val (r, rare) = Rewards.roll(HookState(), Random(2), skins = false, big = true)
        assertTrue(rare && r.any { it.type == "item" } && r.any { it.type == "coins" && it.amount == 100 })
        val owned = HookState(owned = setOf("crown"))
        assertEquals(150, Rewards.apply(owned, listOf(Reward("item", item = "crown")), true, 0).coins)
    }

    @Test fun shopChecksCoins() {
        assertNull(Rewards.buy(HookState(coins = 100), Rewards.item("crown")))
        assertEquals(setOf("crown"), Rewards.buy(HookState(coins = 300), Rewards.item("crown"))!!.owned)
        assertEquals(1, Rewards.buy(HookState(coins = 50), null)!!.freezes)
        assertNull(Rewards.buy(HookState(coins = 500, freezes = 3), null))
    }

    @Test fun bonusIsStableForADayAndSkipsCardsWithoutQuestions() {
        val d = LocalDate(2027, 3, 3)
        assertEquals(Rewards.bonusFor(d, true), Rewards.bonusFor(d, true))
        repeat(30) { assertTrue(Rewards.bonusFor(d.plusDays(it), false).id != "cards") }
    }

    @Test fun heatLevelsFollowQuartilesAndKeptDaysShow() {
        val xp = (1..8).associate { LocalDate(2027, 1, it) to it * 10 } + (LocalDate(2027, 1, 9) to 0)
        val l = heatLevels(xp, setOf("2027-01-10"))
        assertEquals(1, l[LocalDate(2027, 1, 1)])
        assertEquals(2, l[LocalDate(2027, 1, 4)])
        assertEquals(4, l[LocalDate(2027, 1, 8)])
        assertEquals(0, l[LocalDate(2027, 1, 9)])
        assertEquals(1, l[LocalDate(2027, 1, 10)]) // a day kept by a 10-minute focus shows, faintly
    }

    @Test fun storyUnlocksEarlyThenSpreads() {
        assertEquals(1, Story.unlocked(0, 270))
        assertEquals(5, Story.unlocked(7, 270))
        assertEquals(Story.CHAPTERS.size, Story.unlocked(270, 270))
        assertTrue((0 until Story.CHAPTERS.size - 1).all { Story.unlockAt(it, 270) <= Story.unlockAt(it + 1, 270) })
        assertTrue(Story.unlockAt(Story.CHAPTERS.size - 1, 270) <= 270)
    }
}
