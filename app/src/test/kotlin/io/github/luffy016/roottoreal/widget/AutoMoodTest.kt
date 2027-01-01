package io.github.luffy016.roottoreal.widget

import kotlin.test.Test
import kotlin.test.assertEquals

class AutoMoodTest {
    private fun m(hour: Int, done: Int = 0, cleared: Boolean = false, focusing: Boolean = false, celebrating: Boolean = false, missed: Boolean = false) =
        autoMood(focusing, celebrating, hour, cleared, done, missed)

    @Test fun rules() {
        assertEquals("curious", m(9))
        assertEquals("happy", m(9, done = 1))
        assertEquals("angry", m(18))
        assertEquals("frustrated", m(21))
        assertEquals("sleepy", m(23))
        assertEquals("sleepy", m(3, done = 2))
        assertEquals("comeback", m(10, missed = true))
        assertEquals("happy", m(10, done = 1, missed = true)) // back at work: no longer a comeback
        assertEquals("proud", m(20, done = 4, cleared = true))
        assertEquals("celebrating", m(23, done = 4, cleared = true, celebrating = true))
        assertEquals("focused", m(22, focusing = true))
    }

    @Test fun awayDays() {
        assertEquals("comeback", autoMood(false, false, 10, false, 0, false, away = 3)) // still waiting at the door
        assertEquals("sleepy", autoMood(false, false, 10, false, 0, false, away = 7)) // stopped nagging
        assertEquals("happy", autoMood(false, false, 10, false, 1, false, away = 7)) // back: done today wins
    }
}
