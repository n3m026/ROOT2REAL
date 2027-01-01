package io.github.luffy016.roottoreal.apply

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.MapStore
import io.github.luffy016.roottoreal.Platform
import io.github.luffy016.roottoreal.Store
import io.github.luffy016.roottoreal.store
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    @Test fun boardLayout() {
        Env.install(object : Platform {
            override val kind = Platform.Kind.Desktop
            override val dataDir = System.getProperty("java.io.tmpdir")
            override val databasePath = ""
            override fun store(name: String): Store = MapStore(emptyMap()) {}
            override val backupPlace = ""
            override fun saveBackup(json: String) = ""
            @Composable override fun FocusScreen(modifier: Modifier, onClose: () -> Unit) {}
        })
        Board.resetLayout()
        Board.nudge("lead", 10f, -5f, 10f, 15f)
        Board.nudge("lead", 2f, 0f, 1f, 0f)
        assertEquals(Move(12f, -5f, 3f, 15f), Board.move("lead"))      // a pinch stops at 3x
        Board.save()
        assertTrue(store("board").getString("moves", null)!!.contains("\"lead\""))

        Board.putNote(Note("n1", "Call the embassy", false, 60f, 200f))
        Board.putNote(Note("n1", "Call the embassy Monday", false, 60f, 200f))
        assertEquals(listOf("Call the embassy Monday"), Board.notes.map { it.text })   // changed, not added twice
        Board.nudge("n:n1", 5f, 5f, 1f, 0f)
        Board.deleteNote("n1")
        assertTrue(Board.notes.isEmpty())
        assertEquals(Move(), Board.move("n:n1"))                       // its place goes with it
    }
}
