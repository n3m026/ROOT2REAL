package io.github.luffy016.roottoreal

import android.content.Context
import io.github.luffy016.roottoreal.data.FocusSessionEntity
import io.github.luffy016.roottoreal.data.Repo
import io.github.luffy016.roottoreal.data.SimClock
import io.github.luffy016.rtr.Grade
import io.github.luffy016.rtr.LoadResult
import io.github.luffy016.rtr.SourceFile
import io.github.luffy016.rtr.TaskState
import java.io.File
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import io.github.luffy016.rtr.plusDays
import kotlin.random.Random

/**
 * Preview builds only: imports the roadmap placed in files/seed/ and plays every day from its start date up to
 * the (shifted) today as a consistent learner would: all tasks done, Daily Recite ~90% right, one 50-minute focus session.
 * Today itself is left open.
 */
object PreviewSeed {
    suspend fun run(ctx: Context, repo: Repo) {
        if (BuildConfig.PREVIEW_DAYS == 0 || repo.active() != null) return
        val files = File(ctx.filesDir, "seed").listFiles()?.sortedBy { it.name }?.map { SourceFile(it.name, it.readText()) } ?: return
        val r = (repo.validate(files) as? LoadResult.Ok)?.roadmap ?: return
        val start = r.settings?.profile?.startDate?.let(LocalDate::parse) ?: return
        repo.activate(repo.store(files, r), start, 1)
        val end = repo.active()!!.today()
        val zone = TimeZone.currentSystemDefault()
        val rnd = Random(7)
        var d = start
        try {
            while (d < end) {
                SimClock.pinned = d.atTime(LocalTime(19, 0)).toInstant(zone)
                repo.catchUp(repo.active()!!)
                val a = repo.active()!!
                for (card in repo.reciteQueue(a)) {
                    val ok = rnd.nextInt(10) != 0
                    repo.submit(a, card, "preview", if (ok) Grade.GOOD else Grade.AGAIN, ok, 4000)
                }
                repo.mission(a).items.filter { !it.done && it.state != TaskState.SKIPPED }.forEach { repo.setState(a, it, TaskState.COMPLETED) }
                val t = SimClock.now().toEpochMilliseconds(); val t2 = t + 50 * 60_000
                val id = repo.startFocus(FocusSessionEntity(mode = "NORMAL", plannedMin = 50, startedAt = t, plannedEndAt = t2, apps = "", logicalDate = d.toString()))
                repo.endFocus(id, t2, "completed", 50, true)
                d = d.plusDays(1)
            }
        } finally {
            SimClock.pinned = null
        }
    }
}
