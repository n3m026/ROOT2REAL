package io.github.luffy016.apply

import kotlinx.datetime.LocalDate

/**
 * The Excel template students fill in: fictional sample rows ("Muster" is German for "sample"), never real deadlines.
 * The app saves it on request, and APPLICATION_TRACKER_TEMPLATE.xlsx at the repo root is written from it.
 */
object TrackerTemplate {
    private fun d(s: String) = LocalDate.parse(s)
    val sample = Tracker(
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
