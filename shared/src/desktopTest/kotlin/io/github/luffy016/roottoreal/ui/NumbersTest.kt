package io.github.luffy016.roottoreal.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class NumbersTest {
    @Test fun percentages() {
        assertEquals("0%", percentLabel(0, 987))
        assertEquals("0.3%", percentLabel(3, 987))       // not rounded down to 0%
        assertEquals("5%", percentLabel(50, 1000))
        assertEquals("24%", percentLabel(244, 987))
        assertEquals("99%", percentLabel(986, 987))       // never 100% until it really is
        assertEquals("100%", percentLabel(987, 987))
    }

    @Test fun story() {
        assertEquals("This week you conquered 2 floors, completed 25 quests and trained on 5 days. Training accuracy climbed from 60% to 82%.",
            weeklyStory(2, 25, 5, 82, 60, 0))
        assertEquals("This week you completed 1 quest. You unlocked a trophy.", weeklyStory(0, 1, 0, null, null, 1))
        assertEquals("A quiet week in the dungeon. One quest is all it takes to set off again.", weeklyStory(0, 0, 0, null, null, 0))
    }
}
