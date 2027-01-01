package io.github.luffy016.apply

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiImportTest {
    /** A typical chat reply: prose, a code fence, a comment, a trailing comma, numbers and booleans. */
    private val reply = """
        Here is your tracker:
        ```json
        {
          "rtr_tracker": 1,
          "profile": { "student_name": "Sam Example", "bachelors_cgpa": 8.1, "ielts_status": "SCHEDULED" },
          "universities": [
            { "uni_id": "U01", "university_name": "Example TU", "program_name": "MSc Security", "hard_deadline": "2027-05-31",
              "fee_eur": 75, "vpd_required": true, "app_status": "DOCS_PENDING" },
            { "uni_id": "U02", "university_name": "Sample University", "hard_deadline": "2027-07-15", }, // trailing comma
          ],
          "documents": [ { "doc_id": "DOC_PASSPORT", "doc_name": "Passport", "status": "READY" } ],
          "events": [ { "event_id": "E01", "title": "IELTS exam", "event_date": "2027-02-20" } ],
          "skipped": [ { "university_name": "Unknown Hochschule", "reason": "no deadline in the sheet" } ],
          "notes": [ "Row 9 had the date 03/04 with no year." ]
        }
        ```
        Let me know if you need anything else.
    """.trimIndent()

    @Test fun chatReplyImportsThroughTheWorkbookChecks() {
        val r = TrackerAi.read(reply)
        assertTrue(r.errors.isEmpty(), r.errors.toString())
        val t = r.tracker!!
        assertEquals("1.1", t.schemaVersion)
        assertEquals(listOf("U01", "U02"), t.unis.map { it.id })
        val u = t.uni("U01")!!
        assertEquals(LocalDate(2027, 5, 31), u.hardDeadline)
        assertEquals(75.0, u.feeEur); assertTrue(u.vpdRequired); assertEquals("DOCS_PENDING", u.status)
        assertEquals("READY", t.doc("DOC_PASSPORT")!!.status)
        assertEquals("Sam Example", t.profile.studentName); assertEquals(8.1, t.profile.bachelorsCgpa)
        assertEquals(1, t.custom.size)
        assertTrue(r.warnings.any { it.where == "Not imported" && "Unknown Hochschule" in it.message }, r.warnings.toString())
        assertTrue(r.warnings.any { it.where == "AI note" })
    }

    @Test fun problemsNameTheReplysOwnKeys() {
        val r = TrackerAi.read("""{ "universities": [ { "uni_id": "U01", "university_name": "X", "hard_deadline": "31 May" } ] }""")
        assertNull(r.tracker)
        assertTrue(r.errors.any { it.where.startsWith("universities #1") }, r.errors.toString())
    }

    @Test fun textWithoutJsonSaysWhatToDo() {
        val r = TrackerAi.read("Sorry, I can't open that file.")
        assertNull(r.tracker); assertEquals("Pasted text", r.errors.single().where)
    }

    /** Tapping Paste reply straight after Copy the prompt: say so, don't import an empty tracker. */
    @Test fun pastingThePromptItselfIsNamed() {
        val r = TrackerAi.read(TrackerAi.PROMPT)
        assertNull(r.tracker); assertTrue(r.errors.single().message.startsWith("That's our prompt"))
    }

    /** A whole copied chat: the prompt (with its own braces and ```json) above the AI's reply. */
    @Test fun aWholeCopiedChatReadsTheReply() {
        val r = TrackerAi.read(TrackerAi.PROMPT + "\n\n" + reply)
        assertEquals(listOf("U01", "U02"), r.tracker?.unis?.map { it.id }, r.errors.toString())
    }

    /** The prompt must ask for every column the importer requires, or replies fail on a missing header. */
    @Test fun promptNamesEveryRequiredKey() {
        listOf("uni_id", "university_name", "hard_deadline", "doc_id", "doc_name", "checklist_id", "event_id", "title", "event_date",
            "\"universities\"", "\"documents\"", "\"checklist\"", "\"events\"", "\"skipped\"", "\"notes\"", "YYYY-MM-DD")
            .forEach { assertTrue(it in TrackerAi.PROMPT, "prompt lacks $it") }
    }

    /** Every status word the importer accepts is offered, so the AI doesn't pick one that falls back with a warning. */
    @Test fun promptOffersEveryAllowedValue() {
        (Codes.DOC + Codes.CUSTOM + Codes.APP + Codes.TIERS + Codes.CHANNELS + Codes.MANDATORY + Codes.SOURCE)
            .forEach { assertTrue(it in TrackerAi.PROMPT, "prompt lacks $it") }
    }
}
