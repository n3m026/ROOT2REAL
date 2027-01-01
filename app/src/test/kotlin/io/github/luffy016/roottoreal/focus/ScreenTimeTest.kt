package io.github.luffy016.roottoreal.focus

import io.github.luffy016.roottoreal.focus.ScreenTime.PAUSED
import io.github.luffy016.roottoreal.focus.ScreenTime.RESUMED
import io.github.luffy016.roottoreal.focus.ScreenTime.SCREEN_OFF
import io.github.luffy016.roottoreal.focus.ScreenTime.STARTUP
import io.github.luffy016.roottoreal.focus.ScreenTime.UNLOCKED
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenTimeTest {
    private val min = 60_000L
    private fun e(type: Int, at: Long, pkg: String = "insta", cls: String = "Main") = UseEvent(type, pkg, cls, at * min)
    private fun fold(vararg ev: UseEvent, from: Long = 0, to: Long = 1_000, skip: Set<String> = emptySet()) =
        ScreenTime.fold(ev.asSequence(), from * min, to * min, skip)

    @Test fun anAppCountsWhileAnyOfItsScreensIsOpen() {
        // A second activity resumes before the first pauses (normal Android order): one session, 30 min.
        val u = fold(e(RESUMED, 10), e(RESUMED, 20, cls = "Reels"), e(PAUSED, 20), e(PAUSED, 40, cls = "Reels"))
        assertEquals(30 * min, u.perApp["insta"])
        assertTrue(u.seen)
    }

    @Test fun screenOffEndsEverything() {
        val u = fold(e(RESUMED, 10), e(RESUMED, 10, "yt"), e(SCREEN_OFF, 25, "android"), e(PAUSED, 90), e(PAUSED, 90, "yt"))
        assertEquals(15 * min, u.perApp["insta"])
        assertEquals(15 * min, u.perApp["yt"])
    }

    @Test fun clippedToTheDayAndOpenSessionsRunToTheEnd() {
        // Opened before midnight (from = 100), still open at the end of the window (to = 200).
        val u = fold(e(RESUMED, 80), e(PAUSED, 130), e(RESUMED, 190, "yt"), from = 100, to = 200)
        assertEquals(30 * min, u.perApp["insta"])
        assertEquals(10 * min, u.perApp["yt"])
        assertEquals(40 * min, u.total)
    }

    @Test fun unlocksInTheWindowAndSkippedAppsLeftOut() {
        val u = fold(e(UNLOCKED, 50, "android"), e(UNLOCKED, 150, "android"), e(RESUMED, 150, "launcher"), e(PAUSED, 170, "launcher"),
            from = 100, to = 200, skip = setOf("launcher"))
        assertEquals(1, u.unlocks)
        assertEquals(0L, u.total)
    }

    @Test fun aDeadPhoneDoesNotCountAsUse() {
        val u = fold(e(RESUMED, 10), e(STARTUP, 300, "android"), e(PAUSED, 310))
        assertEquals(null, u.perApp["insta"])
    }

    @Test fun noEventsMeansNoRecord() = assertFalse(fold(e(RESUMED, 10), from = 100, to = 200).seen)

    @Test fun wonBackIsNetAndTheStreakCountsBackFromTheLatestDay() {
        val d = LocalDate.of(2027, 1, 1)
        val days = listOf(d to 50 * min, d.plusDays(1) to 120 * min, d.plusDays(2) to 80 * min, d.plusDays(3) to 90 * min)
        assertEquals((50 - 20 + 20 + 10) * min, ScreenTime.wonBack(days, 100 * min))
        assertEquals(2, ScreenTime.streak(days, 100 * min))
        assertEquals(0, ScreenTime.streak(days.dropLast(2), 100 * min))
    }
}
