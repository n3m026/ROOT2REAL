package io.github.luffy016.roottoreal.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class CompanionTest {
    private fun b(done: Int = 0, required: Int = 4, cleared: Boolean = false, dayType: String = "study", attempt: Int = 0, missed: Boolean = false,
        hour: Int = 10, started: Boolean = true, maintenance: Boolean = false, paused: Boolean = false, boss: Long? = null) =
        companionBeat(started, maintenance, dayType, attempt, done, required, cleared, missed, hour, paused, boss)

    @Test fun beatsFollowTheDay() {
        assertEquals(Beat.Waiting, b())
        assertEquals(Beat.Progress, b(done = 2))
        assertEquals(Beat.Cleared, b(done = 4, cleared = true))
        assertEquals(Beat.Boss, b(dayType = "assessment"))
        assertEquals(Beat.GateCleared, b(dayType = "assessment", done = 4, cleared = true))
        assertEquals(Beat.GateCleared, b(dayType = "assessment", done = 4, cleared = true, hour = 23))   // beats the night rule
        assertEquals(Beat.Night, b(hour = 23))
        assertEquals(Beat.Comeback, b(missed = true))
        assertEquals(Beat.Progress, b(done = 1, missed = true))                                        // back at work: not a comeback
        assertEquals(Beat.Retry, b(attempt = 1))
        assertEquals(Beat.Rest, b(dayType = "rest"))
        assertEquals(Beat.Rest, b(required = 0))                                                      // empty floor: no "waiting" nag
        assertEquals(Beat.NotStarted, b(started = false))
        assertEquals(Beat.Maintenance, b(maintenance = true))
        assertEquals(Beat.Camp, b(paused = true, missed = true, hour = 22))                              // camp beats comeback/night: no guilt
        assertEquals(Beat.BossNear, b(boss = 2))
        assertEquals(Beat.Progress, b(boss = 2, done = 1))
    }

    @Test fun waitingNamesTheNextQuest() =
        assertEquals("Boss... \"Burp Suite 3/5\" is waiting for us.", companionLine(Beat.Waiting, 4, "Burp Suite 3/5"))
}
