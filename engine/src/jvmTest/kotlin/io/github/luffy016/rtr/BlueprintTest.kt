package io.github.luffy016.rtr

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * ROADMAP_BLUEPRINT.md tells external AIs how to write .rtr.json files. This runs the app's real importer on
 * (1) every complete RTR example embedded in the blueprint and (2) every roadmap package under
 * spec/examples/blueprint/<case>/ (outputs produced by following the blueprint), so the document can't drift
 * from what the app accepts. It also checks the blueprint's gate rule: a day with a "gate" task is an
 * "assessment" day, and every assessment day has a gate task (the app uses both signals).
 */
class BlueprintTest {
    private val blueprint = File("../ROADMAP_BLUEPRINT.md")
    private val cases = File("../spec/examples/blueprint")


    private fun check(label: String, files: List<SourceFile>) {
        when (val r = RtrLoader.load(files)) {
            is LoadResult.Failed -> fail("$label was refused by the importer:\n" + r.findings.joinToString("\n") { "${it.code} ${it.file} ${it.path} ${it.message}" })
            is LoadResult.Ok -> {
                r.findings.forEach { println("$label: ${it.code} ${it.message}") }
                val n = r.roadmap.roadmap!!.durationDays
                r.roadmap.days.forEach { d ->
                    val gate = d.tasks.any { "gate" in it.tags }
                    assertTrue(gate == (d.type == "assessment"), "$label day ${d.day}: a gate task needs an assessment day and vice versa")
                    if (d.type == "rest") r.roadmap.routines.filter { it.priority == "required" && d.day in Occurrences.daysFor(it, n) }
                        .forEach { println("$label lint: required routine \"${it.id}\" falls on rest day ${d.day}") }
                }
                println("$label: OK, ${r.roadmap.days.size} days, ${r.roadmap.questions.size} questions, ${r.roadmap.routines.size} routines")
            }
        }
    }

    /** The blueprint's main block + continuation block, read the way the app reads a pasted chat reply: repairs allowed, but the examples must need none. */
    @Test fun blueprintExamplesImport() {
        val r = RtrLoader.load(listOf(SourceFile("blueprint", blueprint.readText())))
        assertTrue(r is LoadResult.Ok, (r as? LoadResult.Failed)?.findings.toString())
        val fixes = r.findings.filter { it.code == "W400" || it.code == "W204" }
        assertTrue(fixes.isEmpty(), "the blueprint's own example needed repairs: $fixes")
        assertTrue(r.roadmap.days.any { it.day == 3 }, "continuation block wasn't merged")
        check("blueprint", listOf(SourceFile("blueprint", blueprint.readText())))
    }

    @Test fun blueprintCaseOutputsImport() {
        val dirs = cases.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
        dirs.forEach { dir ->
            val files = dir.listFiles { f -> f.name.endsWith(".json") || f.name.endsWith(".txt") }.orEmpty().sortedBy { it.name }.map { SourceFile(it.name, it.readText()) }
            if (files.isNotEmpty()) check("case ${dir.name}", files)
        }
    }
}
