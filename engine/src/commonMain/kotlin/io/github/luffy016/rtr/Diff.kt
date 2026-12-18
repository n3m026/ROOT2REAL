package io.github.luffy016.rtr

/** Old vs new version of one roadmap, per spec/COMPATIBILITY.md §5 (tasks and routines). */
data class RoadmapDiff(
    val added: List<String>,
    val removed: List<String>,
    val significant: List<String>, // new ids whose meaning changed: completion must not be kept silently
    val minor: List<String>,
    val renamed: Map<String, String>, // old id to new id, via renamedFrom
)

object Differ {
    private fun all(r: RtrFile) = r.days.flatMap { it.tasks } + r.routines + (r.maintenance?.routines ?: emptyList())

    /** Lowercase, punctuation and whitespace removed: rewording a comma isn't a significant change. */
    private fun norm(s: String?) = s.orEmpty().lowercase().replace(Regex("""[\p{P}\s]+"""), "")

    fun diff(old: RtrFile, new: RtrFile): RoadmapDiff {
        val o = all(old).associateBy { it.id }
        val n = all(new).associateBy { it.id }
        val renamed = n.values.flatMap { t -> t.renamedFrom.filter { it in o && it !in n }.map { it to t.id } }.toMap()
        val matched = n.keys.associateWith { id -> o[id] ?: renamed.entries.firstOrNull { it.value == id }?.let { o[it.key] } }
        val significant = mutableListOf<String>(); val minor = mutableListOf<String>()
        matched.forEach { (id, before) ->
            val after = n.getValue(id)
            if (before == null) return@forEach
            when {
                before.type != after.type || before.completion != after.completion ||
                    norm(before.title) != norm(after.title) || norm(before.instructions) != norm(after.instructions) -> significant += id
                before.copy(id = after.id, renamedFrom = after.renamedFrom) != after -> minor += id
            }
        }
        return RoadmapDiff(
            added = matched.filterValues { it == null }.keys.toList(),
            removed = o.keys.filter { it !in n && it !in renamed },
            significant = significant, minor = minor, renamed = renamed,
        )
    }
}
