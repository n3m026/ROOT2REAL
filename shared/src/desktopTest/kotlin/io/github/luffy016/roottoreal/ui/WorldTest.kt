package io.github.luffy016.roottoreal.ui

import io.github.luffy016.roottoreal.ui.CastleState.CONQUERED
import io.github.luffy016.roottoreal.ui.CastleState.CURRENT
import io.github.luffy016.roottoreal.ui.CastleState.DISCOVERED
import io.github.luffy016.roottoreal.ui.CastleState.MASTERED
import io.github.luffy016.roottoreal.ui.CastleState.UNCHARTED
import kotlin.test.Test
import kotlin.test.assertEquals

class WorldTest {
    @Test fun firstVisitCelebratesNothing() = assertEquals(emptyList(), worldChanges("", listOf(CONQUERED, CURRENT)))

    @Test fun theWorldRemembersWhatChanged() {
        // Last visit: castle 0 current, 1 discovered, 2 uncharted. Now 0 conquered, 1 current, 2 discovered.
        assertEquals(listOf(0 to CONQUERED, 2 to DISCOVERED), worldChanges("PDU", listOf(CONQUERED, CURRENT, DISCOVERED)))
        assertEquals(listOf(0 to MASTERED), worldChanges("CPD", listOf(MASTERED, CURRENT, DISCOVERED)))
    }

    @Test fun nothingRepeatsOnceRemembered() =
        assertEquals(emptyList(), worldChanges("CPD", listOf(CONQUERED, CURRENT, DISCOVERED)))

    @Test fun unchartedStaysQuiet() = assertEquals(emptyList(), worldChanges("PDU", listOf(CURRENT, DISCOVERED, UNCHARTED)))
}
