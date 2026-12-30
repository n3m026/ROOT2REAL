package io.github.luffy016.roottoreal.apply

import kotlin.test.Test
import kotlin.test.assertEquals

class DreamBoardTest {
    @Test fun coordinates() {
        assertEquals("52.52°N", degrees(52.52f, 'N', 'S'))
        assertEquals("13.40°E", degrees(13.4f, 'E', 'W'))
        assertEquals("74.01°W", degrees(-74.01f, 'E', 'W'))
        assertEquals("1.28°N", degrees(1.28f, 'N', 'S'))
        assertEquals("0.00°N", degrees(0f, 'N', 'S'))
    }

    @Test fun documentTicks() {
        assertEquals(0 to 0, ticks(0, 0))
        assertEquals(3 to 5, ticks(3, 5))                // a box per document
        assertEquals(8 to 8, ticks(8, 8))
        assertEquals(4 to 8, ticks(10, 20))              // past 8: in proportion
        assertEquals(1 to 8, ticks(1, 40))               // something done shows
        assertEquals(7 to 8, ticks(19, 20))              // never all ticked until all are done
        assertEquals(8 to 8, ticks(20, 20))
    }
}
