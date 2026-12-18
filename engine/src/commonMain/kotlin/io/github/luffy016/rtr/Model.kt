package io.github.luffy016.rtr

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// RTR 1.0 data model (spec/RTR-SPEC.md). Defaults here are the spec defaults; fields an AI often forgets also
// default, so the forgiving importer (Repair.kt) can fill them in instead of refusing the file.
// shortcut: projects, deadlines, journalTemplates, achievements, notifications and quizzes are kept as raw
// JSON until their features land; the published JSON Schema still checks them for authors.

private val EMPTY = JsonObject(emptyMap())

@Serializable
data class RtrFile(
    val rtr: String = "1.0",
    val kind: String = "roadmap",
    @SerialName("\$schema") val schema: String? = null,
    val roadmap: Meta? = null,
    @SerialName("package") val pkg: Pkg? = null,
    val fragmentOf: FragmentOf? = null,
    val part: Part? = null,
    val features: Features? = null,
    val settings: Settings? = null,
    val tracks: List<Track> = emptyList(),
    val phases: List<Phase> = emptyList(),
    val resources: List<Resource> = emptyList(),
    val days: List<Day> = emptyList(),
    val routines: List<Task> = emptyList(),
    val projects: List<JsonObject> = emptyList(),
    val milestones: List<Milestone> = emptyList(),
    val deadlines: List<JsonObject> = emptyList(),
    val questions: List<Question> = emptyList(),
    val quizzes: List<JsonObject> = emptyList(),
    val journalTemplates: List<JsonObject> = emptyList(),
    val achievements: List<JsonObject> = emptyList(),
    val notifications: List<JsonObject> = emptyList(),
    val maintenance: Maintenance? = null,
)

@Serializable data class Pkg(val parts: Int = 0)
@Serializable data class FragmentOf(val id: String = "", val version: String = "")
@Serializable data class Part(val index: Int = 0, val title: String? = null)
@Serializable data class Features(val required: List<String> = emptyList(), val optional: List<String> = emptyList())

@Serializable
data class Meta(
    val id: String = "",
    val version: String = "1.0.0",
    val title: String = "",
    val subtitle: String? = null,
    val description: String? = null,
    val authors: List<Author> = emptyList(),
    val language: String = "en",
    val subject: String = "general",
    val tags: List<String> = emptyList(),
    val durationDays: Int = 0,
    val goals: List<String> = emptyList(),
    val level: Level? = null,
    val createdAt: String = "",
    val updatedAt: String? = null,
    val license: String? = null,
    val homepage: String? = null,
    val changelog: String? = null,
)
@Serializable data class Author(val name: String = "", val url: String? = null)
@Serializable data class Level(val from: String? = null, val to: String? = null)

@Serializable
data class Settings(
    val profile: Profile = Profile(),
    val schedule: ScheduleSettings = ScheduleSettings(),
    val dayCompletion: DayCompletion = DayCompletion(),
    val missedDay: MissedDay = MissedDay(),
    val missedGate: MissedGate = MissedGate(),
    val streak: StreakSettings = StreakSettings(),
    val quiz: QuizSettings = QuizSettings(),
    val scoring: Scoring = Scoring(),
    val focus: FocusSettings = FocusSettings(),
)
@Serializable
data class Profile(
    val startingLevel: String? = null,
    val dailyMinutes: Int? = null,
    val preferredStudyWindows: List<Window> = emptyList(),
    val timezone: String? = null,
    val startDate: String? = null,
    val dayStartsAt: String = "04:00",
)
@Serializable data class Window(val start: String = "", val end: String = "")
@Serializable data class ScheduleSettings(val mode: String = "calendar", val maxDaysPerCalendarDay: Int = 1, val allowPause: Boolean = true, val maxPauseDays: Int = 30)
@Serializable data class DayCompletion(val rule: String = "allRequired", val percent: Int = 100)
@Serializable
data class MissedDay(
    val carryForward: String = "required",
    val maxCarriedTasks: Int = 3,
    val maxCarriedMinutes: Int = 60,
    val carryExpiresAfterDays: Int = 3,
    val backlog: Boolean = true,
)
/** A gate day (a task tagged "gate") not completed: replay the [repeatDays] days before it, then retry. 0 = off. */
@Serializable data class MissedGate(val repeatDays: Int = 0, val maxRepeats: Int = 2)
@Serializable data class StreakSettings(val freezes: Freezes? = null)
@Serializable data class Freezes(val earnEveryDays: Int = 7, val max: Int = 1)
@Serializable
data class QuizSettings(
    val dailyRecite: DailyRecite = DailyRecite(),
    val spacedRepetition: SrSettings = SrSettings(),
    val normalization: Normalization = Normalization(),
    val decimalComma: Boolean = false,
)
@Serializable data class DailyRecite(val questionsPerDay: Int = 20, val maxNewPerDay: Int = 10, val tracks: List<String>? = null)
@Serializable data class SrSettings(val preset: String = "standard", val maxIntervalDays: Int = 180)
@Serializable
data class Normalization(
    val collapseWhitespace: Boolean? = null,
    val caseSensitive: Boolean? = null,
    val ignoreDiacritics: Boolean? = null,
    val ignorePunctuation: Boolean? = null,
    val ignoreWords: List<String>? = null,
)
@Serializable data class FocusSettings(val defaultMinutes: Int = 50, val breakMinutes: Int = 10)
@Serializable
data class Scoring(
    val taskXp: TaskXp = TaskXp(),
    val typeMultipliers: Map<String, Double> = mapOf("lab" to 1.5, "project" to 1.5, "assessment" to 1.25),
    val priorityMultipliers: Map<String, Double> = mapOf("required" to 1.0, "recommended" to 0.8, "optional" to 0.5),
    val answerXp: AnswerXp = AnswerXp(),
    val perfectQuizBonus: Int = 25,
    val dayCompleteBonus: Int = 20,
    val focusXp: FocusXp = FocusXp(),
    val milestoneXp: Int = 200,
    val levelTitles: List<String> = emptyList(),
)
@Serializable data class TaskXp(val perMinute: Double = 1.0, val min: Int = 5, val max: Int = 120)
@Serializable data class AnswerXp(val correctReview: Int = 2, val correctPractice: Int = 1, val dailyCap: Int = 200)
@Serializable data class FocusXp(val perMinutes: Int = 5, val xp: Int = 1, val minSessionMinutes: Int = 15, val dailyCapMinutes: Int = 240)

@Serializable data class Track(val id: String = "", val title: String = "", val description: String? = null, val color: String? = null)
@Serializable data class Phase(val id: String = "", val title: String = "", val fromDay: Int = 0, val toDay: Int = 0, val description: String? = null)
@Serializable
data class Resource(
    val id: String? = null,
    val title: String = "",
    val type: String = "other",
    val url: String? = null,
    val author: String? = null,
    val notes: String? = null,
    val free: Boolean? = null,
)

@Serializable
data class Day(val day: Int = 0, val title: String? = null, val type: String = "study", val notes: String? = null, val tasks: List<Task> = emptyList())

/** A task, or a routine when [schedule] is set. */
@Serializable
data class Task(
    val id: String = "",
    val title: String = "",
    val type: String = "learn",
    val track: String? = null,
    val durationMinutes: Int = 30,
    val priority: String = "required",
    val instructions: String? = null,
    val resources: List<JsonElement> = emptyList(),
    val completion: Completion = Completion(),
    val dependsOn: List<String> = emptyList(),
    val project: String? = null,
    val lab: JsonObject? = null,
    val focus: Focus? = null,
    val deadline: JsonObject? = null,
    val tags: List<String> = emptyList(),
    val xp: Int? = null,
    val renamedFrom: List<String> = emptyList(),
    val schedule: RoutineSchedule? = null,
)
@Serializable
data class Completion(
    val mode: String = "manual",
    val criteria: String? = null,
    val checklist: List<ChecklistItem> = emptyList(),
    val minMinutes: Int? = null,
    val quiz: String? = null,
    val minScorePercent: Int? = null,
    val count: Int? = null,
    val journalTemplate: String? = null,
)
@Serializable data class ChecklistItem(val id: String = "", val text: String = "")
@Serializable data class Focus(val suggestedMinutes: Int = 25)
@Serializable
data class RoutineSchedule(
    val fromDay: Int? = null,
    val toDay: Int? = null,
    val every: Int? = null,
    val days: List<Int>? = null,
    val daysOfWeek: List<String>? = null,
    val exceptDays: List<Int> = emptyList(),
    val continueInMaintenance: Boolean = false,
)

@Serializable data class Milestone(val id: String = "", val title: String = "", val description: String? = null, val day: Int? = null, val `when`: JsonObject = EMPTY, val xp: Int? = null)

@Serializable
data class Question(
    val id: String = "",
    val type: String = "recall",
    val prompt: String = "",
    val answer: JsonObject = EMPTY,
    val explanation: String? = null,
    val track: String? = null,
    val tags: List<String> = emptyList(),
    val difficulty: Int = 3,
    val unlock: Unlock? = null,
    val reverse: Reverse? = null,
    val review: Review? = null,
)
@Serializable data class Unlock(val day: Int? = null, val task: String? = null)
@Serializable data class Reverse(val prompt: String = "", val answer: JsonObject = EMPTY)
@Serializable data class Review(val enabled: Boolean = true, val maxIntervalDays: Int? = null)

@Serializable data class Maintenance(val description: String? = null, val routines: List<Task> = emptyList(), val dailyRecite: DailyRecite? = null, val durationDays: Int? = null)
