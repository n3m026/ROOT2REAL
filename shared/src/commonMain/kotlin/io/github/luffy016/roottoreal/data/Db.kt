package io.github.luffy016.roottoreal.data

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.RoomDatabaseConstructor
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

// Definitions live as the original RTR files on disk (one dir per version); only progress is in tables,
// keyed by stable author ids so roadmap updates never rewrite it (03-architecture §5.1).

@Serializable
@Entity(tableName = "roadmap_version", indices = [Index("externalId")])
data class RoadmapVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val externalId: String,
    val version: String,
    val title: String,
    val dir: String,
    val importedAt: Long,
)

@Serializable
@Entity(
    tableName = "enrollment",
    foreignKeys = [ForeignKey(RoadmapVersionEntity::class, ["id"], ["versionId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("versionId")],
)
data class EnrollmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val versionId: Long,
    val startDate: String,
    val joinDay: Int,
    val zoneId: String,
    val dayStartMin: Int,
    val status: String, // active | archived
    val lastClosedDate: String?,
    val createdAt: Long,
)

@Serializable
@Entity(
    tableName = "task_progress", primaryKeys = ["enrollmentId", "instanceKey"],
    foreignKeys = [ForeignKey(EnrollmentEntity::class, ["id"], ["enrollmentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("enrollmentId", "assignedDate")],
)
data class TaskProgressEntity(
    val enrollmentId: Long,
    val instanceKey: String,
    val taskKey: String,
    val originDay: Int,
    val assignedDate: String,
    val state: String,
    val carryCount: Int,
    val checked: String = "", // checklist item ids, comma-separated
    val updatedAt: Long,
)

/** Append-only audit of every state change (TSK-04). */
@Serializable
@Entity(
    tableName = "task_event",
    foreignKeys = [ForeignKey(EnrollmentEntity::class, ["id"], ["enrollmentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("enrollmentId")],
)
data class TaskEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val enrollmentId: Long,
    val instanceKey: String,
    val toState: String,
    val cause: String, // user | closing
    val at: Long,
    val logicalDate: String,
)

@Serializable
@Entity(
    tableName = "day_record", primaryKeys = ["enrollmentId", "logicalDate"],
    foreignKeys = [ForeignKey(EnrollmentEntity::class, ["id"], ["enrollmentId"], onDelete = ForeignKey.CASCADE)],
)
data class DayRecordEntity(
    val enrollmentId: Long,
    val logicalDate: String,
    val day: Int?,
    val result: String,
    val requiredDone: Int,
    val requiredTotal: Int,
    val score: Int,
)

@Serializable
@Entity(
    tableName = "answer_attempt",
    foreignKeys = [ForeignKey(EnrollmentEntity::class, ["id"], ["enrollmentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("enrollmentId", "cardKey")],
)
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val enrollmentId: Long,
    val cardKey: String, // question id, or id~r for the reverse card
    val response: String,
    val grade: String,
    val correct: Boolean,
    val scheduling: Boolean,
    val responseMs: Long,
    val at: Long,
    val logicalDate: String,
)

/** Separate append-only row so attempts stay immutable (05-engine-flows §5.2). */
@Serializable
@Entity(
    tableName = "answer_override",
    foreignKeys = [ForeignKey(AttemptEntity::class, ["id"], ["attemptId"], onDelete = ForeignKey.CASCADE)],
)
data class OverrideEntity(@PrimaryKey val attemptId: Long, val at: Long)

/** Immutable XP ledger; UNIQUE sourceKey makes duplicate awards impossible (CH-02). */
@Serializable
@Entity(
    tableName = "xp_transaction",
    foreignKeys = [ForeignKey(EnrollmentEntity::class, ["id"], ["enrollmentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sourceKey", unique = true), Index("reversesId", unique = true), Index("enrollmentId", "logicalDate")],
)
data class XpEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val enrollmentId: Long,
    val sourceKey: String,
    val amount: Int,
    val reason: String,
    val reversesId: Long?,
    val at: Long,
    val logicalDate: String,
)

/** One F*CK//DISTRACTIONS session (08-block-it §6). endReason: completed | ended_early | emergency_exit. */
@Serializable
@Entity(tableName = "focus_session", indices = [Index("startedAt")])
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: String,
    val plannedMin: Int,
    val startedAt: Long,
    val plannedEndAt: Long,
    val endedAt: Long? = null,
    val endReason: String? = null,
    val apps: String, // blocked packages at start, comma-separated
    val logicalDate: String,
)

/** Blocked-app attempt: package name and time only, never screen content (FOC-07). */
@Serializable
@Entity(
    tableName = "block_event",
    foreignKeys = [ForeignKey(FocusSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId")],
)
data class BlockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val packageName: String,
    val at: Long,
    val action: String, // blocked | bypassed
)

/** A failed gate being retried (RTR settings.missedGate); the schedule shifts by length + 1 from startDate. */
@Serializable
@Entity(
    tableName = "stage_repeat", primaryKeys = ["enrollmentId", "startDate"],
    foreignKeys = [ForeignKey(EnrollmentEntity::class, ["id"], ["enrollmentId"], onDelete = ForeignKey.CASCADE)],
)
data class RepeatEntity(val enrollmentId: Long, val startDate: String, val gateDay: Int, val length: Int, val attempt: Int)

/** One journal note per logical date: what was learned, what was hard. */
@Serializable
@Entity(
    tableName = "journal_entry", primaryKeys = ["enrollmentId", "logicalDate"],
    foreignKeys = [ForeignKey(EnrollmentEntity::class, ["id"], ["enrollmentId"], onDelete = ForeignKey.CASCADE)],
)
data class JournalEntity(val enrollmentId: Long, val logicalDate: String, val day: Int?, val text: String, val feeling: Int, val updatedAt: Long)

/** Camp mode: a pause from [startDate] to [endDate] inclusive. The schedule shifts; paused days never count as missed. */
@Serializable
@Entity(
    tableName = "pause", primaryKeys = ["enrollmentId", "startDate"],
    foreignKeys = [ForeignKey(EnrollmentEntity::class, ["id"], ["enrollmentId"], onDelete = ForeignKey.CASCADE)],
)
data class PauseEntity(val enrollmentId: Long, val startDate: String, val endDate: String)

@Dao
interface RtrDao {
    @Insert suspend fun insertVersion(v: RoadmapVersionEntity): Long
    @Query("SELECT * FROM roadmap_version WHERE id = :id") suspend fun version(id: Long): RoadmapVersionEntity?

    @Insert suspend fun insertEnrollment(e: EnrollmentEntity): Long
    @Query("UPDATE enrollment SET status = 'archived' WHERE status = 'active'") suspend fun archiveActive()
    @Query("SELECT * FROM enrollment WHERE status = 'active' LIMIT 1") fun activeFlow(): Flow<EnrollmentEntity?>
    @Query("SELECT * FROM enrollment WHERE status = 'active' LIMIT 1") suspend fun active(): EnrollmentEntity?
    @Query("UPDATE enrollment SET lastClosedDate = :date WHERE id = :id") suspend fun setLastClosed(id: Long, date: String)

    @Query("SELECT * FROM task_progress WHERE enrollmentId = :e") suspend fun progress(e: Long): List<TaskProgressEntity>
    @Query("SELECT * FROM task_progress WHERE enrollmentId = :e") fun progressFlow(e: Long): Flow<List<TaskProgressEntity>>
    @Upsert suspend fun upsertProgress(rows: List<TaskProgressEntity>)
    @Insert suspend fun insertEvents(rows: List<TaskEventEntity>)

    @Upsert suspend fun upsertDay(r: DayRecordEntity)
    @Query("SELECT * FROM day_record WHERE enrollmentId = :e ORDER BY logicalDate") fun daysFlow(e: Long): Flow<List<DayRecordEntity>>

    @Insert suspend fun insertAttempt(a: AttemptEntity): Long
    @Query("SELECT * FROM answer_attempt WHERE enrollmentId = :e ORDER BY at, id") suspend fun attempts(e: Long): List<AttemptEntity>
    @Query("SELECT * FROM answer_attempt WHERE enrollmentId = :e ORDER BY at, id") fun attemptsFlow(e: Long): Flow<List<AttemptEntity>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertOverride(o: OverrideEntity)
    @Query("SELECT attemptId FROM answer_override o JOIN answer_attempt a ON a.id = o.attemptId WHERE a.enrollmentId = :e")
    suspend fun overrides(e: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertXp(x: XpEntity): Long

    // ---- roadmap update ----
    @Query("UPDATE enrollment SET versionId = :versionId WHERE id = :id") suspend fun setVersion(id: Long, versionId: Long)
    /** Re-keys progress for a renamed task; routine instances keep their @day suffix. */
    @Query("UPDATE task_progress SET taskKey = :new, instanceKey = :new || substr(instanceKey, length(:old) + 1) WHERE enrollmentId = :e AND taskKey = :old")
    suspend fun rekey(e: Long, old: String, new: String)

    // ---- focus ----
    @Insert suspend fun insertFocus(f: FocusSessionEntity): Long
    @Query("SELECT * FROM focus_session WHERE id = :id") suspend fun focus(id: Long): FocusSessionEntity?
    @Query("UPDATE focus_session SET endedAt = :at, endReason = :reason WHERE id = :id AND endedAt IS NULL") suspend fun endFocus(id: Long, at: Long, reason: String): Int
    @Insert suspend fun insertBlock(b: BlockEventEntity)
    @Query("SELECT COUNT(*) FROM block_event WHERE sessionId = :id AND action = 'blocked'") fun blockCount(id: Long): Flow<Int>
    @Query("SELECT COALESCE(SUM(plannedMin), 0) FROM focus_session WHERE logicalDate = :day AND endReason = 'completed'") fun focusMinutesOn(day: String): Flow<Int>

    // ---- export / restore: whole tables ----
    @Query("SELECT * FROM roadmap_version") suspend fun allVersions(): List<RoadmapVersionEntity>
    @Query("SELECT * FROM enrollment") suspend fun allEnrollments(): List<EnrollmentEntity>
    @Query("SELECT * FROM task_progress") suspend fun allProgress(): List<TaskProgressEntity>
    @Query("SELECT * FROM task_event") suspend fun allEvents(): List<TaskEventEntity>
    @Query("SELECT * FROM day_record") suspend fun allDays(): List<DayRecordEntity>
    @Query("SELECT * FROM answer_attempt") suspend fun allAttempts(): List<AttemptEntity>
    @Query("SELECT * FROM answer_override") suspend fun allOverrides(): List<OverrideEntity>
    @Query("SELECT * FROM xp_transaction") suspend fun allXp(): List<XpEntity>
    @Insert suspend fun putVersions(r: List<RoadmapVersionEntity>)
    @Insert suspend fun putEnrollments(r: List<EnrollmentEntity>)
    @Insert suspend fun putProgress(r: List<TaskProgressEntity>)
    @Insert suspend fun putEvents(r: List<TaskEventEntity>)
    @Insert suspend fun putDays(r: List<DayRecordEntity>)
    @Insert suspend fun putAttempts(r: List<AttemptEntity>)
    @Insert suspend fun putOverrides(r: List<OverrideEntity>)
    @Insert suspend fun putXp(r: List<XpEntity>)
    @Query("SELECT * FROM focus_session") suspend fun allFocus(): List<FocusSessionEntity>
    @Query("SELECT * FROM block_event") suspend fun allBlocks(): List<BlockEventEntity>
    @Insert suspend fun putFocus(r: List<FocusSessionEntity>)
    @Insert suspend fun putBlocks(r: List<BlockEventEntity>)
    @Query("DELETE FROM block_event") suspend fun wipeBlocks()
    @Query("DELETE FROM focus_session") suspend fun wipeFocus()
    @Query("DELETE FROM xp_transaction") suspend fun wipeXp()
    @Query("DELETE FROM answer_override") suspend fun wipeOverrides()
    @Query("DELETE FROM answer_attempt") suspend fun wipeAttempts()
    @Query("DELETE FROM day_record") suspend fun wipeDays()
    @Query("DELETE FROM task_event") suspend fun wipeEvents()
    @Query("DELETE FROM task_progress") suspend fun wipeProgress()
    @Query("DELETE FROM enrollment") suspend fun wipeEnrollments()
    @Query("DELETE FROM roadmap_version") suspend fun wipeVersions()
    // substr, not LIKE: '_' in a task id is a LIKE wildcard and would match other tasks' XP.
    @Query("SELECT * FROM xp_transaction WHERE substr(sourceKey, 1, length(:prefix)) = :prefix") suspend fun xpByPrefix(prefix: String): List<XpEntity>
    @Query("SELECT COALESCE(SUM(amount), 0) FROM xp_transaction WHERE logicalDate = :date AND substr(sourceKey, 1, length(:prefix)) = :prefix")
    suspend fun xpOn(date: String, prefix: String): Int
    @Query("SELECT * FROM xp_transaction ORDER BY at") fun xpFlow(): Flow<List<XpEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertRepeat(r: RepeatEntity)
    @Query("SELECT * FROM stage_repeat WHERE enrollmentId = :e ORDER BY startDate") suspend fun repeats(e: Long): List<RepeatEntity>
    @Query("SELECT * FROM stage_repeat") suspend fun allRepeats(): List<RepeatEntity>
    @Insert suspend fun putRepeats(r: List<RepeatEntity>)
    @Query("DELETE FROM stage_repeat") suspend fun wipeRepeats()
    @Query("SELECT * FROM focus_session ORDER BY startedAt") fun focusFlow(): Flow<List<FocusSessionEntity>>

    @Upsert suspend fun upsertJournal(j: JournalEntity)
    @Query("SELECT * FROM journal_entry WHERE enrollmentId = :e ORDER BY logicalDate DESC") fun journalFlow(e: Long): Flow<List<JournalEntity>>
    @Query("SELECT * FROM journal_entry") suspend fun allJournal(): List<JournalEntity>
    @Insert suspend fun putJournal(r: List<JournalEntity>)
    @Query("DELETE FROM journal_entry") suspend fun wipeJournal()

    @Upsert suspend fun upsertPause(p: PauseEntity)
    @Query("SELECT * FROM pause WHERE enrollmentId = :e ORDER BY startDate") suspend fun pauses(e: Long): List<PauseEntity>
    @Query("SELECT * FROM pause") suspend fun allPauses(): List<PauseEntity>
    @Insert suspend fun putPauses(r: List<PauseEntity>)
    @Query("DELETE FROM pause") suspend fun wipePauses()
    @Query("DELETE FROM pause WHERE enrollmentId = :e AND startDate = :start") suspend fun deletePause(e: Long, start: String)
}

@Database(
    entities = [RoadmapVersionEntity::class, EnrollmentEntity::class, TaskProgressEntity::class, TaskEventEntity::class,
        DayRecordEntity::class, AttemptEntity::class, OverrideEntity::class, XpEntity::class,
        FocusSessionEntity::class, BlockEventEntity::class, RepeatEntity::class, JournalEntity::class, PauseEntity::class],
    version = 4,
    exportSchema = true,
    // Additive only: v1 data is untouched (REL-01). Never add a destructive fallback.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
@ConstructedBy(RtrDbConstructor::class)
abstract class RtrDb : RoomDatabase() {
    abstract fun dao(): RtrDao
}

/** Generated by Room for each platform. */
@Suppress("KotlinNoActualForExpect")
expect object RtrDbConstructor : RoomDatabaseConstructor<RtrDb> {
    override fun initialize(): RtrDb
}

/** One write transaction; DAO calls inside it share the connection (same name and shape as room-ktx on Android). */
suspend fun <R> RtrDb.withTransaction(block: suspend () -> R): R = useWriterConnection { it.immediateTransaction { block() } }
