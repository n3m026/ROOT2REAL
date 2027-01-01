package io.github.luffy016.roottoreal

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.RtrDb
import io.github.luffy016.roottoreal.data.XpEntity
import io.github.luffy016.roottoreal.data.weekReport
import io.github.luffy016.rtr.minusDays
import io.github.luffy016.rtr.DayStatus
import io.github.luffy016.rtr.LoadResult
import io.github.luffy016.rtr.SourceFile
import io.github.luffy016.rtr.TaskState
import io.github.luffy016.rtr.Schedule
import io.github.luffy016.rtr.now
import io.github.luffy016.rtr.plusDays
import io.github.luffy016.rtr.systemZone
import kotlinx.datetime.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The shared data layer on a real file database with bundled SQLite, the way desktop and iOS run it:
 * import the blueprint's example roadmap, start it, tick a quest, earn XP, export, and take a safety copy.
 */
class DesktopDataTest {
    @Test fun importStartTickExport(): Unit = runBlocking {
        val dir = Files.createTempDirectory("rtr").toFile()
        Env.install(object : Platform {
            override val kind = Platform.Kind.Desktop
            override val dataDir = dir.path
            override val databasePath = File(dir, "rtr.db").path
            override fun store(name: String): Store = MapStore(emptyMap()) {}
            override val backupPlace = ""
            override fun saveBackup(json: String) = ""
            @Composable override fun FocusScreen(modifier: Modifier, onClose: () -> Unit) {}
        })
        val db = Room.databaseBuilder<RtrDb>(name = File(dir, "rtr.db").path).setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
        val repo = Repo(db)
        val files = listOf(SourceFile("blueprint", File("../ROADMAP_BLUEPRINT.md").readText()))
        val roadmap = (repo.validate(files) as LoadResult.Ok).roadmap

        // Start on the logical date (a day begins at 04:00), as the app's "Start at day 1 today" does.
        val start = Schedule.logicalDate(now(), systemZone(), LocalTime(4, 0))
        repo.activate(repo.store(files, roadmap), start, 1)
        val a = repo.active()!!
        val item = repo.mission(a).items.first { it.state == TaskState.AVAILABLE && it.task.completion.mode == "manual" }
        repo.setState(a, item, TaskState.COMPLETED)

        assertTrue(repo.mission(repo.active()!!).items.single { it.instanceKey == item.instanceKey }.done, "quest stays ticked")
        assertTrue(repo.xpFlow().first().sumOf { it.amount } > 0, "ticking a quest earns XP")
        assertTrue("\"versions\"" in repo.exportArchive(), "export includes the roadmap")
        assertTrue(File(repo.backupDb("test").toString()).length() > 0, "safety copy written")

        // Week report: XP from the 7 days ending today; the day before that belonged to last week's report.
        val weekXp = repo.weekReport(repo.active()!!).xp
        fun xpOn(key: String, amount: Int, date: kotlinx.datetime.LocalDate) =
            XpEntity(enrollmentId = a.enrollment.id, sourceKey = key, amount = amount, reason = "test", reversesId = null, at = 0, logicalDate = date.toString())
        db.dao().insertXp(xpOn("test:last-week", 1000, start.minusDays(7)))
        db.dao().insertXp(xpOn("test:week-edge", 7, start.minusDays(6)))
        assertEquals(weekXp + 7, repo.weekReport(repo.active()!!).xp, "7 days of XP, today included")

        // "Start again on a date" (Settings): day 1 moves to a later date, the old run is archived, nothing counts as missed.
        repo.activate(a.enrollment.versionId, start.plusDays(4), 1)
        val b = repo.active()!!
        repo.catchUp(b)
        assertTrue(b.enrollment.id != a.enrollment.id && b.plan.startDate == start.plusDays(4), "a new run starting on the picked date")
        assertTrue(repo.mission(b).status is DayStatus.NotStarted, "waits for its start date")
        db.close()
        dir.deleteRecursively(); Unit
    }
}
