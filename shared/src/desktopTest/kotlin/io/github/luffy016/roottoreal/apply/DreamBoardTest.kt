package io.github.luffy016.roottoreal.apply

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.MapStore
import io.github.luffy016.roottoreal.Platform
import io.github.luffy016.roottoreal.Store
import io.github.luffy016.roottoreal.vision.DreamCard
import io.github.luffy016.roottoreal.vision.Vision
import io.github.luffy016.roottoreal.vision.countdown
import io.github.luffy016.roottoreal.vision.daysLeft
import kotlinx.datetime.LocalDate
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DreamBoardTest {
    @Test fun coordinates() {
        assertEquals("52.52°N", degrees(52.52f, 'N', 'S'))
        assertEquals("13.40°E", degrees(13.4f, 'E', 'W'))
        assertEquals("74.01°W", degrees(-74.01f, 'E', 'W'))
        assertEquals("1.28°N", degrees(1.28f, 'N', 'S'))
        assertEquals("0.00°N", degrees(0f, 'N', 'S'))
    }

    @Test fun visionBoard() {
        // An empty folder and empty stores: nothing to bring over, so the board starts empty.
        val dir = Files.createTempDirectory("vision").toFile()
        Env.install(object : Platform {
            override val kind = Platform.Kind.Desktop
            override val dataDir = dir.path
            override val databasePath = ""
            override fun store(name: String): Store = MapStore(emptyMap()) {}
            override val backupPlace = ""
            override fun saveBackup(json: String) = ""
            @Composable override fun FocusScreen(modifier: Modifier, onClose: () -> Unit) {}
        })
        assertEquals(emptyList(), Vision.cards)
        Vision.put(DreamCard("a", "Study in Germany", photo = "c:DE"))
        Vision.put(DreamCard("b", "Run a marathon"))
        Vision.put(DreamCard("a", "Study in Berlin", photo = "c:DE"))
        assertEquals(listOf("Study in Berlin", "Run a marathon"), Vision.cards.map { it.title })   // changed in place, not added twice
        Vision.toFront("b")
        assertEquals(listOf("b", "a"), Vision.cards.map { it.id })
        Vision.remove("b")
        assertEquals(listOf("a"), Vision.cards.map { it.id })

        val today = LocalDate(2027, 1, 1)
        assertEquals("30 DAYS TO GO", countdown(DreamCard("x", "x", date = LocalDate(2027, 1, 31)).daysLeft(today)))
        assertEquals("1 DAY TO GO", countdown(1))
        assertEquals("TODAY", countdown(0))
        assertEquals("DONE", countdown(-3))
        assertNull(countdown(DreamCard("y", "y").daysLeft(today)))
    }
}
