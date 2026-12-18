package io.github.luffy016.rtr

import java.io.File
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Acceptance criterion 15: the owner's real roadmap runs day 1 → last day → maintenance.
 * The file is personal and git-ignored (private/), so the test is skipped where it's absent.
 */
class OwnerRoadmapSimulationTest {
    private val file = File("../private/cyber-to-germany.rtr.json")
    private val bank = File("../private/cyber-to-germany.cheatsheet.rtr-part.json")
    private fun sources() = listOf(file, bank).map { SourceFile(it.name, it.readText()) }

    private class Run(val records: List<DayRecord>, val progress: Map<String, Progress>, val plan: Plan, val schedule: Schedule)

    /** Plays every day like Repo.catchUp does, including saving gate repeats into the plan. [skip] = do nothing that day. */
    private fun simulate(skip: (i: Int, status: DayStatus) -> Boolean): Run {
        val r = (RtrLoader.load(sources()) as? LoadResult.Ok)?.roadmap
            ?: error((RtrLoader.load(sources()) as LoadResult.Failed).findings.joinToString("\n"))
        val s = Schedule(r)
        var plan = Plan(LocalDate.parse(r.settings!!.profile.startDate!!))
        val progress = HashMap<String, Progress>()
        val records = ArrayList<DayRecord>()
        val seen = HashSet<String>()
        var i = 0
        while (true) {
            val date = plan.startDate.plusDays(i.toLong())
            val m = s.mission(date, plan, progress)
            if ((m.status as? DayStatus.Maintenance)?.index?.let { it > 3 } == true) break
            check(i < 2000) { "journey never ends" }
            if (m.status is DayStatus.Journey) {
                val day = (m.status as DayStatus.Journey).day
                val defined = r.days.single { it.day == day }.tasks.map { it.id }.toSet()
                assertTrue(m.items.map { Schedule.taskKeyOf(it.instanceKey) }.containsAll(defined), "day $day misses tasks")
                m.items.forEach { assertTrue(seen.add(it.instanceKey + "@" + date), "duplicate ${it.instanceKey} on $date") }
                assertTrue(m.items.none { it.carryCount > 0 }, "carryForward none: nothing may be carried")
            }
            if (!skip(i, m.status))
                m.items.forEach { progress[it.instanceKey] = Progress(it.instanceKey, Schedule.taskKeyOf(it.instanceKey), it.originDay, date, TaskState.COMPLETED) }
            val c = s.close(date, plan, progress)
            c.updates.forEach { progress[it.instanceKey] = it }
            assertTrue(s.close(date, plan, progress).updates.isEmpty(), "closing $date twice must change nothing")
            records += c.record
            c.repeat?.let { plan = plan.copy(repeats = plan.repeats + it) }
            i++
        }
        return Run(records, progress, plan, s)
    }

    @Test fun cheatsheetAnswersGradeAsWritten() {
        if (!file.exists()) return
        val q = (RtrLoader.load(sources()) as LoadResult.Ok).roadmap.questions.associateBy { it.id }
        val r = Answers.Rules()
        assertTrue(Answers.evaluate(q.getValue("q-port-22"), false, Response.Text("ssh"), r, false).correct)
        assertTrue(Answers.evaluate(q.getValue("q-port-22"), true, Response.Text("22"), r, false).correct)
        assertTrue(!Answers.evaluate(q.getValue("q-port-22"), true, Response.Text("2222"), r, false).correct)
        assertTrue(Answers.evaluate(q.getValue("q-subnet-hosts-26"), false, Response.Text("62"), r, false).correct)
        assertTrue(Answers.evaluate(q.getValue("q-osi-4"), false, Response.Text("transport"), r, false).correct)
        assertTrue(Answers.evaluate(q.getValue("q-linux-show-current-folder"), false, Response.Text("pwd"), r, false).correct)
        assertEquals(170, q.size)
    }

    @Test fun perfectLearnerReachesMaintenance() {
        if (!file.exists()) return
        val run = simulate { _, _ -> false }
        assertEquals(309, run.records.count { it.result == DayResult.COMPLETE })
        assertEquals(DayResult.MAINTENANCE, run.records.last().result)
        assertEquals(309, Streaks.current(run.records.take(309), null))
        assertTrue(run.plan.repeats.isEmpty())
    }

    @Test fun missedGateRepeatsTheWeekAndShiftsTheRest() {
        if (!file.exists()) return
        val first = (1..309).first { day -> simulate { _, _ -> false }.schedule.isGate(day) }
        val run = simulate { _, st -> st is DayStatus.Journey && st.day == first && st.attempt == 0 }
        assertEquals(listOf(Repeat(run.plan.startDate.plusDays(first.toLong()), first, 7, 1)), run.plan.repeats)
        assertEquals(listOf(DayResult.MISSED, DayResult.COMPLETE), run.records.filter { it.day == first }.map { it.result }) // lost, then won the rematch
        assertEquals(run.plan.startDate.plusDays(308 + 8), run.schedule.dateOf(309, run.plan))                             // everything after moved 8 days
        assertEquals(309 - 1 + 8, run.records.count { it.result == DayResult.COMPLETE })
    }

    @Test fun missedDaysGoToBacklogNeverDoubleUp() {
        if (!file.exists()) return
        val run = simulate { i, _ -> (i + 1) % 5 == 0 }
        assertTrue(run.records.count { it.result == DayResult.MISSED } > 0)
        assertTrue(run.progress.values.count { it.state == TaskState.BACKLOG } > 0)
        assertTrue(run.plan.repeats.groupBy { it.gateDay }.values.all { it.size <= 2 }, "at most maxRepeats retries per gate")
    }
}
