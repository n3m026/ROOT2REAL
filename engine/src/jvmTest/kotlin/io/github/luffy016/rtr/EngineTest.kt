package io.github.luffy016.rtr

import java.io.File
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class EngineTest {
    private fun ex(name: String) = SourceFile(name, File("../spec/examples/$name").readText())
    private fun ok(vararg files: SourceFile) = (RtrLoader.load(files.toList()) as? LoadResult.Ok)?.roadmap
        ?: error((RtrLoader.load(files.toList()) as LoadResult.Failed).findings.joinToString("\n"))
    private fun codes(json: String) = (RtrLoader.load(listOf(SourceFile("t.json", json))) as LoadResult.Failed).findings.map { it.code }

    private fun minimal(days: String, extra: String = "") = """{"rtr":"1.0","kind":"roadmap","roadmap":{"id":"t.t","version":"1.0.0","title":"T",
        "authors":[{"name":"a"}],"language":"en","subject":"s","durationDays":5,"createdAt":"2026-11-28"},"days":[$days]$extra}"""

    @Test fun examplesLoad() {
        ok(ex("minimal.rtr.json"))
        val g = ok(ex("german-a1-starter.rtr.json"), ex("german-a1-starter.questions.rtr-part.json"))
        assertEquals(12, g.questions.size)
    }

    private fun loaded(vararg texts: String) = RtrLoader.load(texts.mapIndexed { i, t -> SourceFile("f$i", t) }) as LoadResult.Ok

    @Test fun missingPartStillImportsWhatIsThere() {
        val r = loaded(File("../spec/examples/german-a1-starter.rtr.json").readText())
        assertEquals(14, r.roadmap.roadmap!!.durationDays)
    }

    @Test fun unknownFieldIsIgnoredWithHint() {
        val r = loaded(minimal("""{"day":1,"tasks":[{"id":"a","title":"A","type":"learn","durationMinute":5}]}"""))
        assertTrue(r.findings.any { it.code == "W204" && "durationMinutes" in it.message }, r.findings.toString())
        assertEquals(30, r.roadmap.days.single().tasks.single().durationMinutes) // the default, since the real field was missing
    }

    @Test fun forwardDependencyAndCycleAreRepaired() {
        val fwd = loaded(minimal("""{"day":1,"tasks":[{"id":"a","title":"A","type":"learn","durationMinutes":5,"dependsOn":["b"]}]},
            {"day":2,"tasks":[{"id":"b","title":"B","type":"learn","durationMinutes":5}]}"""))
        assertTrue(fwd.roadmap.days.first().tasks.single().dependsOn.isEmpty())
        val loop = loaded(minimal("""{"day":1,"tasks":[{"id":"a","title":"A","type":"learn","durationMinutes":5,"dependsOn":["b"]},
            {"id":"b","title":"B","type":"learn","durationMinutes":5,"dependsOn":["a"]}]}"""))
        assertTrue(loop.roadmap.days.single().tasks.all { it.dependsOn.isEmpty() })
    }

    @Test fun chatReplyWithSeveralBlocksAndSloppyJsonImports() {
        // What a free AI really sends: prose, fences, a header without ids or settings, unnumbered "parts", a
        // trailing comma, an undefined track, a duplicate day, a rest day with a required task, a broken question.
        val reply = """
            Here is your roadmap! Later parts look like {"days":[…]} and come in the next reply.
            ```json
            {"roadmap":{"title":"Learn Python"},"routines":[{"title":"Daily recall","completion":{"mode":"recite"}}],
             "days":[{"day":1,"tasks":[{"title":"Install Python","durationMinutes":20,"track":"basics"}]},]}
            ```
            Part 2 (continue):
            ```json
            {"kind":"fragment","part":{"index":7},"days":[{"day":2,"tasks":[{"title":"Variables","dependsOn":["missing"]}]},
              {"day":2,"tasks":[{"title":"Strings"}]},{"day":3,"type":"rest","tasks":[{"title":"Walk"}]}],
             "questions":[{"prompt":"2+2?","answer":{"accepted":["4"],"match":"numeric"}},{"type":"mcq","prompt":"?","answer":{}}]}
            ```
            Good luck!"""
        val r = loaded(reply)
        val m = r.roadmap
        assertEquals("Learn Python", m.roadmap!!.title)
        assertEquals(3, m.roadmap!!.durationDays)
        assertEquals(listOf(1, 2, 3), m.days.map { it.day })
        assertEquals(2, m.days[1].tasks.size)                                    // duplicate day 2 merged
        assertTrue(m.days.flatMap { it.tasks }.all { Validator.ID.matches(it.id) }) // ids generated
        assertEquals("optional", m.days[2].tasks.single().priority)               // rest day
        assertEquals(listOf("q-1"), m.questions.map { it.id })                     // ungradable mcq dropped
        assertTrue(m.tracks.any { it.id == "basics" })                             // track created
        assertEquals(20, m.routines.single().completion.count)                     // recite count defaulted
        assertTrue(r.findings.none { it.severity == Severity.ERROR })
    }

    @Test fun limitsAndVersion() {
        assertTrue("E104" in codes("[".repeat(40) + "]".repeat(40)))
        assertTrue("E202" in codes("""{"rtr":"2.0","kind":"roadmap"}"""))
        assertTrue("E103" in codes("{oops"))
    }

    @Test fun answersAreExactAfterNormalization() {
        val r = Answers.Rules()
        assertEquals(Answers.normalize("  Die   Lampe ", r), Answers.normalize("die lampe", r))
        assertTrue(Answers.normalize("Lampe", r) != Answers.normalize("die Lampe", r)) // article stays part of the answer
        assertEquals(Answers.normalize("Straße", r), Answers.normalize("STRASSE", r))
        assertTrue(Answers.normalize("für", r) != Answers.normalize("fur", r))
        assertEquals(22.0, Answers.parseNumber("022", false))
        assertEquals(null, Answers.parseNumber("1,5", false))
        assertEquals(null, Answers.parseNumber("22 ports", false))
        val g = ok(ex("german-a1-starter.rtr.json"), ex("german-a1-starter.questions.rtr-part.json"))
        val q = g.questions.associateBy { it.id }
        assertTrue(Answers.evaluate(q.getValue("q-zwoelf"), false, Response.Text("12.0"), r, false).correct)
        assertTrue(Answers.evaluate(q.getValue("q-sein-cloze"), false, Response.Blanks(mapOf("a" to "bin", "b" to "SIND")), r, false).correct)
        assertTrue(!Answers.evaluate(q.getValue("q-article-lampe"), false, Response.Text("Lampe"), r, false).correct)
        assertTrue(Answers.evaluate(q.getValue("q-danke"), true, Response.Text("Thanks"), r, false).correct)
    }

    @Test fun logicalDateUsesDayStart() {
        val z = TimeZone.of("Europe/Berlin")
        assertEquals(LocalDate(2027, 2, 28), Schedule.logicalDate(Instant.parse("2027-03-01T01:30:00Z"), z, LocalTime(4, 0)))
    }

    @Test fun carryForwardRespectsCapsAndIsIdempotent() {
        val json = minimal("""{"day":1,"tasks":[
            {"id":"a","title":"A","type":"learn","durationMinutes":40},
            {"id":"b","title":"B","type":"learn","durationMinutes":40},
            {"id":"c","title":"C","type":"learn","durationMinutes":10,"priority":"optional"}]}""")
        val s = Schedule(ok(SourceFile("t", json)))
        val start = LocalDate(2027, 1, 4); val plan = Plan(start)
        val c1 = s.close(start, plan, emptyMap())
        assertEquals(DayResult.MISSED, c1.record.result)
        val byKey = c1.updates.associateBy { it.instanceKey }
        assertEquals(TaskState.CARRIED, byKey.getValue("a").state)   // 40 min fits the 60-min cap
        assertEquals(TaskState.BACKLOG, byKey.getValue("b").state)   // 80 > 60: backlog, never doubled
        assertEquals(TaskState.MISSED, byKey.getValue("c").state)    // optional isn't carried
        assertEquals(listOf("a"), s.mission(start.plusDays(1), plan, byKey).items.map { it.instanceKey })
        assertTrue(s.close(start, plan, byKey).updates.isEmpty())     // re-closing changes nothing
    }

    @Test fun calendarResolutionWithPauseAndJoin() {
        val s = Schedule(ok(ex("minimal.rtr.json")))
        val start = LocalDate(2027, 1, 1)
        val plan = Plan(start, joinDay = 2, pauses = listOf(LocalDate(2027, 1, 2)..LocalDate(2027, 1, 3)))
        assertIs<DayStatus.Paused>(s.status(LocalDate(2027, 1, 2), plan))
        assertEquals(DayStatus.Journey(2), s.status(LocalDate(2027, 1, 4), plan))
        assertEquals(DayResult.BEFORE_ENROLLMENT, s.close(start, plan, emptyMap()).record.result)
        assertEquals(DayStatus.Maintenance(1), s.status(LocalDate(2027, 1, 5), plan))
    }

    @Test fun questionsPracticeCantGradeAreDroppedAtImport() {
        val day = """{"day":1,"tasks":[{"id":"a","title":"A","type":"learn","durationMinutes":5}]}"""
        fun q(answer: String, extra: String = "") = minimal(day, ""","questions":[{"id":"q","type":"recall","prompt":"P","answer":$answer$extra}]""")
        fun kept(json: String) = loaded(json).roadmap.questions.size
        assertEquals(0, kept(q("""{"accepted":[]}""")))                                       // nothing to show as the answer
        assertEquals(0, kept(q("""{"accepted":["x"],"normalization":{"caseSensitive":"yes"}}""")))
        assertEquals(0, kept(q("""{"accepted":["1"],"match":"numeric","tolerance":"abc"}""")))
        assertEquals(0, kept(q("""{"accepted":["x"]}""", ""","reverse":{"prompt":"R","answer":{}}""")))
        assertEquals(1, kept(q("""{"accepted":["x"]}""", ""","reverse":{"prompt":"R","answer":{"accepted":["y"]}}""")))
    }

    @Test fun failedGateReplaysTheWeekThenRetries() {
        fun t(d: Int, gate: Boolean = false) = """{"day":$d,"tasks":[{"id":"t$d","title":"T$d","type":"learn","durationMinutes":5${if (gate) ""","tags":["gate"]""" else ""}}]}"""
        val r = ok(SourceFile("t", minimal((1..3).joinToString(",") { t(it) } + "," + t(4, gate = true),
            ""","settings":{"missedGate":{"repeatDays":2,"maxRepeats":1},"missedDay":{"carryForward":"required"}}""")))
        val s = Schedule(r)
        val start = LocalDate(2027, 1, 1)
        fun done(vararg keys: String) = keys.associateWith { Progress(it, Schedule.taskKeyOf(it), 0, start, TaskState.COMPLETED) }
        val gateDate = start.plusDays(3)
        val c = s.close(gateDate, Plan(start), done("t1", "t2", "t3"))
        val rep = Repeat(start.plusDays(4), gateDay = 4, length = 2, attempt = 1)
        assertEquals(rep, c.repeat)
        assertEquals(TaskState.MISSED, c.updates.single().state) // not carried: the retry replaces it
        val plan = Plan(start, repeats = listOf(rep))
        assertEquals(DayStatus.Journey(2, 1), s.status(start.plusDays(4), plan))
        assertEquals(DayStatus.Journey(3, 1), s.status(start.plusDays(5), plan))
        assertEquals(DayStatus.Journey(4, 1), s.status(start.plusDays(6), plan))
        assertEquals(DayStatus.Journey(5), s.status(start.plusDays(7), plan)) // later days shifted by 3
        assertEquals(start.plusDays(7), s.dateOf(5, plan))
        assertEquals(listOf("t2~r1"), s.mission(start.plusDays(4), plan, done("t1", "t2", "t3")).items.map { it.instanceKey })
        assertEquals("t2", Schedule.taskKeyOf("t2~r1"))
        // Last retry used: failing again moves on.
        assertEquals(null, s.close(start.plusDays(6), plan, emptyMap()).repeat)
        // Passing the gate never repeats.
        assertEquals(null, s.close(gateDate, Plan(start), done("t1", "t2", "t3", "t4")).repeat)
    }

    @Test fun lockedUntilDependencyDone() {
        val s = Schedule(ok(ex("minimal.rtr.json")))
        val plan = Plan(LocalDate(2027, 1, 1))
        assertEquals(TaskState.LOCKED, s.mission(LocalDate(2027, 1, 2), plan, emptyMap()).items.single().state)
        val done = mapOf("d1-read" to Progress("d1-read", "d1-read", 1, LocalDate(2027, 1, 1), TaskState.COMPLETED))
        assertEquals(TaskState.AVAILABLE, s.mission(LocalDate(2027, 1, 2), plan, done).items.single().state)
    }

    @Test fun srMatchesWorkedExample() {
        val sr = SrScheduler()
        fun d(n: Long) = LocalDate(2027, 1, 1).plusDays(n)
        val attempts = listOf(
            Attempt(d(10), Grade.GOOD, true), Attempt(d(11), Grade.GOOD, true), Attempt(d(14), Grade.AGAIN, true),
            Attempt(d(14), Grade.GOOD, true), Attempt(d(15), Grade.GOOD, true), Attempt(d(17), Grade.GOOD, true),
        )
        val s = sr.replay("q", attempts)
        assertEquals(5, s.intervalDays); assertEquals(d(22), s.due); assertEquals(1, s.lapses); assertEquals(2300, s.easeMilli)
        assertEquals(s, attempts.fold(CardState()) { acc, a -> sr.apply("q", acc, a) }) // replay is deterministic
        assertEquals(Mastery.NOT_ASSESSED, MasteryRules.classify(emptyList(), CardState(), d(0)))
    }

    @Test fun overdueWallSuspendsNewCards() {
        val today = LocalDate(2027, 1, 10)
        val states = (1..50).associate { "c$it" to CardState(state = SrState.REVIEW, intervalDays = 1, due = today.minusDays(1)) }
        val q = ReciteQueue.build((1..60).map { "c$it" }, states, today, perDay = 20, maxNew = 10)
        assertEquals(20, q.size); assertTrue(q.all { it in states })
    }

    @Test fun oneQuestADayKeepsTheStreakAndTodayCountsAtOnce() {
        val d0 = LocalDate(2027, 1, 1)
        val recs = listOf(DayResult.COMPLETE, DayResult.PARTIAL, DayResult.COMPLETE).mapIndexed { i, r -> DayRecord(d0.plusDays(i.toLong()), i, r, 0, 0) }
        assertEquals(3, Streaks.current(recs, null))                                              // partial (one quest) keeps it
        assertEquals(4, Streaks.current(Streaks.withToday(recs, d0.plusDays(3), activeToday = true), null))
        assertEquals(3, Streaks.current(Streaks.withToday(recs, d0.plusDays(3), activeToday = false), null))
        val broken = recs + DayRecord(d0.plusDays(3), 3, DayResult.MISSED, 0, 0)
        assertEquals(1, Streaks.current(Streaks.withToday(broken, d0.plusDays(4), activeToday = true), null)) // fresh start on the first tick
    }

    @Test fun xpLevelsAndStreaks() {
        assertEquals(1, Xp.level(0)); assertEquals(2, Xp.level(100)); assertEquals(3, Xp.level(300)); assertEquals(9, Xp.level(4499))
        val d0 = LocalDate(2027, 1, 1)
        val recs = listOf(DayResult.COMPLETE, DayResult.PAUSED, DayResult.REST, DayResult.MISSED, DayResult.COMPLETE, DayResult.COMPLETE)
            .mapIndexed { i, r -> DayRecord(d0.plusDays(i.toLong()), i, r, 0, 0) }
        assertEquals(2, Streaks.current(recs, null)); assertEquals(2, Streaks.longest(recs, null))
        assertEquals(4, Streaks.current(recs, Freezes(1, 1))) // freeze keeps the streak through the missed day without growing it
        assertEquals(100, Xp.dailyScore(3, 3, 20, 20, 20, 0, 0))
    }
}

class DiffTest {
    private fun r(days: String) = (RtrLoader.load(listOf(SourceFile("t", """{"rtr":"1.0","kind":"roadmap","roadmap":{"id":"t.t","version":"1.0.0","title":"T",
        "authors":[{"name":"a"}],"language":"en","subject":"s","durationDays":3,"createdAt":"2026-11-28"},"days":[$days]}"""))) as LoadResult.Ok).roadmap

    @Test fun classifiesChanges() {
        val old = r("""{"day":1,"tasks":[{"id":"a","title":"Read ch. 1","type":"reading","durationMinutes":20},
            {"id":"b","title":"B","type":"learn","durationMinutes":20},{"id":"c","title":"C","type":"learn","durationMinutes":20},
            {"id":"old-d","title":"D","type":"learn","durationMinutes":20}]}""")
        val new = r("""{"day":1,"tasks":[{"id":"a","title":"read ch 1","type":"reading","durationMinutes":45},
            {"id":"b","title":"B","type":"lab","durationMinutes":20},{"id":"d","title":"D","type":"learn","durationMinutes":20,"renamedFrom":["old-d"]},
            {"id":"e","title":"E","type":"learn","durationMinutes":20}]}""")
        val d = Differ.diff(old, new)
        assertEquals(listOf("a"), d.minor)        // duration + punctuation only
        assertEquals(listOf("b"), d.significant)  // type changed
        assertEquals(listOf("e"), d.added)
        assertEquals(listOf("c"), d.removed)
        assertEquals(mapOf("old-d" to "d"), d.renamed)
    }
}
