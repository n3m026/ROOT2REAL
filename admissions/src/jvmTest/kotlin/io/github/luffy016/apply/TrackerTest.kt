package io.github.luffy016.apply

import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrackerTest {
    private val today = LocalDate(2026, 12, 19)

    /** The owner's own workbook is git-ignored (personal data), so this runs only where it exists. */
    @Test fun ownersWorkbookImports() {
        val f = File("../Germany_App_Tracker.xlsx").takeIf { it.exists() } ?: return
        val r = TrackerImport.read(f.readBytes())
        assertTrue(r.errors.isEmpty(), r.errors.toString())
        val t = r.tracker!!
        assertEquals(13, t.unis.size); assertEquals(15, t.docs.size); assertEquals(125, t.checklist.size)
        assertEquals(42, t.events(today).size, "3 events per university + 3 VPD orders, like 5_Calendar_Triggers")
        assertEquals(LocalDate(2027, 2, 15), t.uni("UNI_01")!!.hardDeadline)
        assertEquals(listOf(14, 7, 3, 1), t.profile.nagCadenceDays)
        // Three universities expect a decision before their own deadline: flagged, not refused.
        assertEquals(3, r.warnings.count { "decision date is before" in it.message }, r.warnings.toString())
        val (ready, total) = t.readiness("UNI_01")
        assertTrue(total in 1..11 && ready <= total)
        println("owner workbook: ${r.warnings.size} warnings; UNI_01 $ready/$total ready; first reminders " + t.remindersOn(LocalDate(2027, 2, 1)).map { it.text })
    }

    @Test fun exportReimportsUnchanged() {
        val t = Sample.tracker
        val back = TrackerImport.read(TrackerExport.xlsx(t, today))
        assertTrue(back.errors.isEmpty(), back.errors.toString())
        assertEquals(t, back.tracker!!)
    }

    @Test fun deadlineNagsFollowTheCadence() {
        val t = Sample.tracker
        val u = t.unis.first { it.id == "UNI_01" }; val d = u.hardDeadline
        fun nags(day: LocalDate, tr: Tracker = t) = tr.remindersOn(day).filter { it.uni?.id == u.id && it.type == EventType.HARD_DEADLINE }
        listOf(14, 7, 3, 1, 0).forEach { assertEquals(1, nags(d.plusDays(-it)).size, "nag $it days before") }
        listOf(13, 6, 2).forEach { assertTrue(nags(d.plusDays(-it)).isEmpty(), "quiet $it days before") }
        assertEquals(1, nags(d.plusDays(3)).size, "missed: every 3 days")
        assertTrue(nags(d.plusDays(33)).isEmpty(), "stops after 30 days")
        val submitted = t.withUniStatus(u.id, "SUBMITTED", today)
        assertTrue(nags(d.plusDays(-1), submitted).isEmpty(), "no nags once submitted")
        assertEquals(today, submitted.uni(u.id)!!.submitted)
    }

    @Test fun anOpenedPortalIsNotAMissedDeadline() {
        val u = Sample.tracker.unis.first()
        val e = Sample.tracker.events(u.portalOpen!!.plusDays(5)).first { it.uni?.id == u.id && it.type == EventType.PORTAL_OPEN }
        assertEquals(EventState.DONE, e.state)
    }

    @Test fun globalDocUpdatesEveryUniversity() {
        val t = Sample.tracker
        val before = t.unis.map { t.readiness(it.id).first }
        val after = t.withDocStatus("DOC_CV", "READY").let { n -> n.unis.map { n.readiness(it.id).first } }
        assertTrue(before.zip(after).all { (a, b) -> b == a + 1 }, "$before -> $after")
    }

    @Test fun missingChecklistIsHydrated() {
        val bytes = TrackerExport.xlsx(Sample.tracker, today)
        val wb = Workbook.read(bytes)
        val r = TrackerImport.parse(Workbook(wb.sheets.filter { !it.name.startsWith("4_") }, false))
        val t = r.tracker!!
        val vpdUnis = t.unis.count { it.vpdRequired }
        assertEquals(t.unis.size * 7 + vpdUnis, t.checklist.size)
    }

    @Test fun reimportKeepsStatusesChangedInTheApp() {
        val old = Sample.tracker.withUniStatus("UNI_02", "SUBMITTED", today).withDocStatus("DOC_CV", "READY")
        val fresh = Sample.tracker.copy(unis = Sample.tracker.unis.map { if (it.id == "UNI_02") it.copy(hardDeadline = it.hardDeadline.plusDays(7)) else it }
            .filter { it.id != "UNI_03" })
        val (m, issues) = merge(old, fresh)
        assertEquals("SUBMITTED", m.uni("UNI_02")!!.status, "app status kept")
        assertEquals(Sample.tracker.uni("UNI_02")!!.hardDeadline.plusDays(7), m.uni("UNI_02")!!.hardDeadline, "new date taken")
        assertEquals("READY", m.doc("DOC_CV")!!.status)
        assertTrue(m.uni("UNI_03") != null && issues.any { "UNI_03" in it.message }, "dropped university kept and reported")
    }

    @Test fun myOwnEventsRemindOnTheChosenDays() {
        val e = Sample.tracker.custom.first()
        fun mine(day: LocalDate, t: Tracker = Sample.tracker) = t.remindersOn(day).filter { it.type == EventType.CUSTOM }
        assertEquals(listOf(3, 0), e.remindDaysBefore)
        assertEquals(1, mine(e.date.plusDays(-3)).size); assertEquals(1, mine(e.date).size)
        assertTrue(mine(e.date.plusDays(-1)).isEmpty() && mine(e.date.plusDays(1)).isEmpty())
        assertTrue(mine(e.date, Sample.tracker.withCustom(e.copy(done = true))).isEmpty(), "done means quiet")
        assertEquals("EVT_002", Sample.tracker.newCustomId())
    }

    @Test fun reimportKeepsDatesAndEventsAddedInTheApp() {
        val moved = LocalDate(2027, 3, 20)
        val mine = CustomEvent("EVT_009", "Call the international office", LocalDate(2027, 2, 2))
        val old = Sample.tracker.withUniDates("UNI_01") { it.withDate(EventType.HARD_DEADLINE, moved) }.withCustom(mine)
        val (m, _) = merge(old, Sample.tracker)
        assertEquals(moved, m.uni("UNI_01")!!.hardDeadline, "date edited in the app kept")
        assertEquals(Sample.tracker.uni("UNI_02")!!.hardDeadline, m.uni("UNI_02")!!.hardDeadline)
        assertEquals(listOf("EVT_001", "EVT_009"), m.custom.map { it.id })
        assertEquals(m, merge(m, Sample.tracker).first, "merging twice changes nothing")
    }

    @Test fun universitiesAddedInTheAppStayQuietlyOnReimport() {
        val u = Uni(Sample.tracker.newUniId(), "Probestadt University", "M.Sc. Data Science", hardDeadline = LocalDate(2027, 7, 15), vpdRequired = true)
        val added = Sample.tracker.withNewUni(u).withProfile(Sample.tracker.profile.copy(targetIntake = "SS 2028"))
        assertEquals("UNI_04", u.id)
        assertEquals(8, added.itemsFor(u.id).size, "7 baseline documents + VPD")
        assertEquals(added.itemsFor(u.id).size, added.checklist.map { it.id }.toSet().size - Sample.tracker.checklist.size, "ids are unique")
        val (m, issues) = merge(added, Sample.tracker)
        assertTrue(m.uni(u.id) != null && issues.none { u.id in it.message }, issues.toString())
        assertEquals("SS 2028", m.profile.targetIntake, "profile edited in the app kept")
    }

    @Test fun milestonesAreOnlyTheBigMoments() {
        val t = Sample.tracker
        assertTrue(reachedMilestone(t, t.withUniStatus("UNI_01", "SUBMITTED", today)))
        assertTrue(!reachedMilestone(t, t.withUniStatus("UNI_01", "DOCS_PENDING", today)))
        val l = t.lists.first()
        assertTrue(reachedMilestone(t, t.withList(l.copy(items = l.items.map { it.copy(done = true) }))))
        val allReady = t.checklist.filter { it.uniId == "UNI_01" }.fold(t) { acc, c -> if (c.source == "GLOBAL_REUSE") acc.withDocStatus(c.docId, "READY") else acc.withCheckStatus(c.id, "READY") }
        assertTrue(reachedMilestone(t, allReady))
        assertTrue(!reachedMilestone(allReady, allReady.withDocStatus("DOC_CV", "READY")), "already complete: no repeat")
        val u = Uni(t.newUniId(), "X", "", hardDeadline = today)
        assertEquals(t.withNewUni(u), t.withNewUni(u).withNewUni(u), "adding twice is the same as once")
    }

    @Test fun timelineFollowsTheStatus() {
        val u = Sample.tracker.uni("UNI_02")!!
        val fresh = Sample.tracker.timeline(u, today)
        assertEquals(listOf("Shortlisted", "Portal opens", "VPD ordered", "Documents ready", "Application submitted", "Awaiting decision", "Result"), fresh.map { it.title })
        assertEquals(listOf(true, false, false, false, false, false, false), fresh.map { it.done })
        val admitted = Sample.tracker.withUniStatus(u.id, "ADMITTED", today)
        assertEquals("Admitted", admitted.timeline(admitted.uni(u.id)!!, today).last().title)
        assertTrue(admitted.timeline(admitted.uni(u.id)!!, today).filter { it.title != "Portal opens" && it.title != "Documents ready" }.all { it.done })
    }

    @Test fun overallCountsMandatoryItemsOfActiveUniversities() {
        val (done, started, todo) = Sample.tracker.overall()
        assertEquals(Sample.tracker.unis.sumOf { Sample.tracker.readiness(it.id).second }, done + started + todo)
        assertEquals(done, Sample.tracker.unis.sumOf { Sample.tracker.readiness(it.id).first })
    }

    @Test fun passportNeedsTwelveMonthsAfterTheSemesterStarts() {
        val t = Sample.tracker.copy(docs = Sample.tracker.docs.map { if (it.id == "DOC_PASSPORT") it.copy(expiry = LocalDate(2028, 3, 1)) else it })
        assertEquals(listOf("DOC_PASSPORT"), t.expiryWarnings().map { it.doc.id })
    }

    @Test fun icsHasEveryOpenEvent() {
        val ics = TrackerExport.ics(Sample.tracker, today)
        assertEquals(Sample.tracker.events(today).size, Regex("BEGIN:VEVENT").findAll(ics).count())
        assertTrue("TRIGGER:-P14D" in ics && ics.endsWith("END:VCALENDAR\r\n"))
    }

    /** Writes the public template (fictional data) to build/; it is copied into spec/admissions/ by hand when it changes. */
    @Test fun writeTemplate() {
        File("build/Germany_Masters_Tracker_Template_v1.1.xlsx").writeBytes(TrackerExport.xlsx(Sample.tracker, today))
    }
}

/** Fictional sample data ("Muster" is German for "sample"): never real deadlines. */
object Sample {
    private fun d(s: String) = LocalDate.parse(s)
    val tracker = Tracker(
        schemaVersion = "1.1",
        profile = Profile("Sample Student", "Germany", "WS 2027/28", d("2027-10-01"), 8.0, 2.0, "SCHEDULED", "2027-01-15 (target 7.0)",
            "NOT_TAKING", "APPLIED", "VFS (your city)", 7, 14, listOf(14, 7, 3, 1), "APP_PUSH"),
        docs = listOf(
            Doc("DOC_PASSPORT", "Valid passport (scan)", "Identity", "All universities + visa", "READY", d("2032-06-30")),
            Doc("DOC_APS", "APS certificate", "Mandatory", "All German universities", "IN_PROGRESS"),
            Doc("DOC_PROVISIONAL_OD", "Provisional / degree certificate", "Academic", "All universities", "READY"),
            Doc("DOC_TRANSCRIPTS", "All semester transcripts (merged PDF)", "Academic", "All universities", "READY"),
            Doc("DOC_GRADING_SCALE", "Official grading scale", "Academic", "uni-assist + VPD", "IN_PROGRESS"),
            Doc("DOC_IELTS", "IELTS Academic TRF", "Language", "English-taught programs", "NOT_STARTED"),
            Doc("DOC_CV", "Tabular CV (2 pages)", "Profile", "All universities", "IN_PROGRESS"),
            Doc("DOC_LOR_1", "Letter of recommendation", "Profile", "Some universities", "NOT_STARTED"),
        ),
        unis = listOf(
            Uni("UNI_01", "Musterstadt University of Applied Sciences", "M.Sc. Computer Science", "Dream", "Non-NC", "uni-assist", 75.0, 6.5,
                hardDeadline = d("2027-03-15"), portalOpen = d("2027-01-15"), targetApply = d("2027-02-28"), expectedDecision = d("2027-05-15"), portalUrl = "https://example.org/apply"),
            Uni("UNI_02", "Beispielburg University", "M.Sc. Software Engineering", "Core", "Local_NC", "VPD_then_Direct", 30.0, 6.5, vpdRequired = true,
                vpdOrderBy = d("2027-03-01"), portalOpen = d("2027-04-01"), targetApply = d("2027-04-20"), hardDeadline = d("2027-05-15")),
            Uni("UNI_03", "Technische Hochschule Musterberg", "M.Sc. Cyber Security", "Safety", "Non-NC", "Direct_Portal", 0.0, 6.0,
                portalOpen = d("2027-03-01"), targetApply = d("2027-05-01"), hardDeadline = d("2027-06-15"), notes = "Aptitude interview possible"),
        ),
        checklist = listOf("UNI_01", "UNI_02", "UNI_03").flatMapIndexed { i, u ->
            listOf("DOC_APS", "DOC_PASSPORT", "DOC_TRANSCRIPTS", "DOC_IELTS", "DOC_CV").mapIndexed { j, doc -> Check("CHK_${i}${j}", u, doc, doc.removePrefix("DOC_").lowercase()) } +
                listOfNotNull(Check("CHK_${i}9", u, "CUSTOM_${u}_SOP", "Statement of purpose for this program", "UNI_CUSTOM", "YES", "DRAFTING"))
        },
        custom = listOf(CustomEvent("EVT_001", "Book the IELTS test", d("2027-01-05"), "UNI_01", "orange", listOf(3, 0), "Test centre in your city")),
        lists = listOf(MyList("LIST_001", "Visa and funds", "purple", listOf(ListItem("I1", "Open a blocked account"), ListItem("I2", "Health insurance quote", true))),
            MyList("LIST_002", "Empty for now")),
    )
}
