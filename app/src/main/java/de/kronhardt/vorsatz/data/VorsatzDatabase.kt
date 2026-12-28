package de.kronhardt.vorsatz.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE status = 'OPEN' ORDER BY createdAt")
    fun observeOpen(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): TaskEntity?

    /** D-130: tasks whose last completion lies in [from, to) (Today's ✓ entries). */
    @Query("SELECT * FROM tasks WHERE lastCompletedAt >= :from AND lastCompletedAt < :to ORDER BY lastCompletedAt")
    suspend fun completedBetween(from: java.time.Instant, to: java.time.Instant): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE parentId = :parentId")
    suspend fun children(parentId: Long): List<TaskEntity>

    @Insert suspend fun insert(task: TaskEntity): Long
    /**
     * Undo restores tasks (D-30). An update in place, never REPLACE: REPLACE deletes the row first, and the foreign-key
     * cascade would take the task's blocks, occurrences (recurring history) and attachments with it (D-113).
     */
    @androidx.room.Upsert suspend fun upsertAll(tasks: List<TaskEntity>)
    @Update suspend fun update(task: TaskEntity)
    @Delete suspend fun delete(tasks: List<TaskEntity>)

    @Query("SELECT * FROM occurrences WHERE taskId = :taskId ORDER BY id")
    suspend fun occurrences(taskId: Long): List<OccurrenceEntity>

    @Query("SELECT * FROM occurrences WHERE taskId IN (:taskIds)")
    suspend fun occurrencesOf(taskIds: List<Long>): List<OccurrenceEntity>

    @Insert suspend fun insertOccurrence(o: OccurrenceEntity): Long

    /** D-96: the check-in's timing arrives after Done; it belongs to the occurrence that Done just recorded. */
    @Query("UPDATE occurrences SET actualMin = :minutes WHERE id = (SELECT id FROM occurrences WHERE taskId = :taskId ORDER BY id DESC LIMIT 1)")
    suspend fun setLastOccurrenceActual(taskId: Long, minutes: Int?)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertOccurrences(o: List<OccurrenceEntity>)
    @Query("DELETE FROM occurrences WHERE id = :id") suspend fun deleteOccurrence(id: Long)

    /** D-107: one-off tasks done without a block, with an estimate and a "took about" answer (calibration samples). */
    @Query("SELECT * FROM tasks WHERE status = 'DONE' AND estimateMin IS NOT NULL AND actualMin IS NOT NULL")
    suspend fun doneWithActual(): List<TaskEntity>

    @Query("SELECT * FROM attachments WHERE taskId = :taskId ORDER BY id")
    suspend fun attachments(taskId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE taskId IN (:taskIds)")
    suspend fun attachmentsOf(taskIds: List<Long>): List<AttachmentEntity>

    @Query("SELECT fileName FROM attachments") suspend fun allAttachmentFiles(): List<String>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertAttachments(a: List<AttachmentEntity>)
    @Query("DELETE FROM attachments WHERE taskId = :taskId AND fileName NOT IN (:keep)")
    suspend fun deleteAttachmentsExcept(taskId: Long, keep: List<String>)

    /** D-117: completed one-off tasks, most recently completed first. */
    @Query("SELECT * FROM tasks WHERE status = 'DONE' AND recurrenceKind = 'NONE' ORDER BY lastCompletedAt DESC")
    fun observeDone(): Flow<List<TaskEntity>>
    @Query("SELECT * FROM tasks WHERE status = 'DONE' AND recurrenceKind = 'NONE'")
    suspend fun done(): List<TaskEntity>
    @Query("SELECT * FROM occurrences") suspend fun allOccurrences(): List<OccurrenceEntity>
    /** D-122: open tasks that want a notification when there's free time. */
    @Query("SELECT * FROM tasks WHERE status = 'OPEN' AND nudgeFree = 1") suspend fun nudgeTasks(): List<TaskEntity>
    /** D-118: completed one-off tasks done before [before], for the keep-for limit. */
    @Query("SELECT * FROM tasks WHERE status = 'DONE' AND recurrenceKind = 'NONE' AND lastCompletedAt < :before")
    suspend fun doneBefore(before: java.time.Instant): List<TaskEntity>
    @Query("SELECT * FROM occurrences WHERE completedOn < :before") suspend fun occurrencesBefore(before: LocalDate): List<OccurrenceEntity>
    @Query("DELETE FROM occurrences WHERE id IN (:ids)") suspend fun deleteOccurrences(ids: List<Long>)
}

@Dao
interface PlanningDao {
    @Insert suspend fun insertSession(s: PlanningSessionEntity): Long
    @Update suspend fun updateSession(s: PlanningSessionEntity)
    @Query("SELECT * FROM planning_sessions WHERE id = :id") suspend fun session(id: Long): PlanningSessionEntity?
    /** An open session for the same day and mode started since [since]: picked up again instead of a second one. */
    @Query("SELECT * FROM planning_sessions WHERE forDate = :day AND mode = :mode AND completedAt IS NULL AND startedAt >= :since ORDER BY id DESC LIMIT 1")
    suspend fun openSession(day: LocalDate, mode: SessionMode, since: java.time.Instant): PlanningSessionEntity?
    /** D-114: the most free time a session saw for each day in [from, to). */
    @Query("SELECT forDate, MAX(freeMin) AS freeMin FROM planning_sessions WHERE forDate >= :from AND forDate < :to AND freeMin IS NOT NULL GROUP BY forDate")
    suspend fun freeMinutes(from: LocalDate, to: LocalDate): List<DayFree>

    /** Durations of the last completed sessions, newest first (FR-PLN-8). */
    @Query("SELECT durationSec FROM planning_sessions WHERE completedAt IS NOT NULL AND durationSec IS NOT NULL ORDER BY completedAt DESC LIMIT :n")
    suspend fun recentDurations(n: Int): List<Long>

    @Query("SELECT * FROM planning_sessions WHERE forDate = :day AND completedAt IS NOT NULL ORDER BY completedAt DESC LIMIT 1")
    fun observeCompletedFor(day: LocalDate): Flow<PlanningSessionEntity?>

    @Insert suspend fun insertBlock(b: PlannedBlockEntity): Long
    @Update suspend fun updateBlocks(b: List<PlannedBlockEntity>)
    @Query("SELECT * FROM planned_blocks WHERE day = :day AND scheduled = 1 ORDER BY start")
    suspend fun blocksOn(day: LocalDate): List<PlannedBlockEntity>
    @Query("SELECT * FROM planned_blocks WHERE day >= :from AND scheduled = 1")
    suspend fun scheduledFrom(from: LocalDate): List<PlannedBlockEntity>
    @Query("SELECT eventId FROM planned_blocks WHERE scheduled = 1")
    fun observeScheduledEventIds(): Flow<List<Long>>

    @Query("SELECT * FROM planned_blocks WHERE id = :id") suspend fun block(id: Long): PlannedBlockEntity?
    @Update suspend fun updateBlock(b: PlannedBlockEntity)
    /** Check-ins still to ask (FR-MON-1): scheduled, unanswered, ended after [since]. */
    @Query("SELECT * FROM planned_blocks WHERE scheduled = 1 AND outcome = 'NONE' AND `end` >= :since")
    suspend fun unanswered(since: java.time.Instant): List<PlannedBlockEntity>
    /** Calibration samples (FR-MON-3): answered Done/Partly blocks of tasks with an estimate. */
    @Query("SELECT * FROM planned_blocks WHERE outcome = 'DONE' AND estimateMin IS NOT NULL")
    suspend fun answeredWithEstimate(): List<PlannedBlockEntity>

    @Insert suspend fun log(e: SuggestionLogEntity): Long
    @Query("DELETE FROM suggestion_log WHERE id = :id") suspend fun deleteLog(id: Long)

    /** D-117: a deleted task takes its blocks (cascade) and its suggestion log with it; Undo puts both back. */
    @Query("SELECT * FROM planned_blocks WHERE taskId IN (:taskIds)") suspend fun blocksOf(taskIds: List<Long>): List<PlannedBlockEntity>
    @androidx.room.Upsert suspend fun upsertBlocks(b: List<PlannedBlockEntity>)
    @Query("SELECT * FROM suggestion_log WHERE taskId IN (:taskIds)") suspend fun logsOf(taskIds: List<Long>): List<SuggestionLogEntity>
    @Query("DELETE FROM suggestion_log WHERE taskId IN (:taskIds)") suspend fun deleteLogsOf(taskIds: List<Long>)
    /** D-122: how often a task was set aside ("Not today") since [since]. */
    @Query("SELECT COUNT(*) FROM suggestion_log WHERE taskId = :taskId AND action = 'REJECTED' AND at >= :since")
    suspend fun rejectionsSince(taskId: Long, since: java.time.Instant): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreLogs(l: List<SuggestionLogEntity>)

    /** D-118: the keep-for limit. */
    @Query("DELETE FROM planned_blocks WHERE day < :before") suspend fun deleteBlocksBefore(before: LocalDate): Int
    @Query("DELETE FROM planning_sessions WHERE forDate < :before") suspend fun deleteSessionsBefore(before: LocalDate): Int
    @Query("DELETE FROM suggestion_log WHERE at < :before") suspend fun deleteLogsBefore(before: java.time.Instant): Int
}

@Dao
interface LockDao {
    @Query("SELECT * FROM block_rules ORDER BY label COLLATE NOCASE")
    fun observeRules(): Flow<List<BlockRuleEntity>>
    @Query("SELECT * FROM block_rules") suspend fun rules(): List<BlockRuleEntity>
    @Query("SELECT * FROM block_rules WHERE packageName = :pkg") suspend fun rule(pkg: String): BlockRuleEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertRules(r: List<BlockRuleEntity>)
    @Query("DELETE FROM block_rules WHERE packageName IN (:pkgs)") suspend fun deleteRules(pkgs: List<String>)
    /** Deferred removals (D-6) whose day has come. */
    @Query("DELETE FROM block_rules WHERE removeFrom IS NOT NULL AND removeFrom <= :today") suspend fun applyDueRemovals(today: LocalDate)

    @Insert suspend fun log(e: LockEventEntity): Long
    @Query("DELETE FROM lock_events WHERE at < :before") suspend fun deleteBefore(before: java.time.Instant): Int

    @Query("SELECT COUNT(*) FROM lock_events WHERE type = 'EMERGENCY' AND at >= :from AND at < :to")
    suspend fun emergencyCount(from: java.time.Instant, to: java.time.Instant): Int
}

// v2 (D-52): attachments; v3 (M4): planned blocks, sessions, suggestion log; v4 (M5): block rules, lock events;
// v5 (M7): planned_blocks.estimateMin; v6 (D-67): first steps moved into the notes (manual migration, same schema).
// v7 (D-107): tasks.actualMin, unplannedStreak; v8 (D-108): tasks.partlyDoneOn, leftMin.
// All automatic migrations (schemas/ holds every version).
@Database(
    entities = [
        TaskEntity::class, OccurrenceEntity::class, AttachmentEntity::class,
        PlannedBlockEntity::class, PlanningSessionEntity::class, SuggestionLogEntity::class,
        BlockRuleEntity::class, LockEventEntity::class,
    ],
    version = 11,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10, spec = VorsatzDatabase.FreshRejections::class),
        AutoMigration(from = 10, to = 11, spec = VorsatzDatabase.RecurringWithoutDeadline::class)],
)
@TypeConverters(Converters::class)
abstract class VorsatzDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun planning(): PlanningDao
    abstract fun lock(): LockDao

    /** D-122: v10 adds the "what helps" fields; the old rejection counts start fresh (the rule that used them is gone). */
    class FreshRejections : androidx.room.migration.AutoMigrationSpec {
        override fun onPostMigrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("UPDATE tasks SET rejectedCount = 0") }
    }

    /** D-125: v11: recurring tasks lose the deadline they were created with (their due date is their timing). */
    class RecurringWithoutDeadline : androidx.room.migration.AutoMigrationSpec {
        override fun onPostMigrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("UPDATE tasks SET deadline = NULL, deadlineTime = NULL WHERE recurrenceKind != 'NONE'")
            // the same session started twice within a few minutes (the app was restarted), the first one left open
            db.execSQL("""DELETE FROM planning_sessions WHERE completedAt IS NULL AND EXISTS (SELECT 1 FROM planning_sessions o
                WHERE o.forDate = planning_sessions.forDate AND o.mode = planning_sessions.mode AND o.id > planning_sessions.id
                AND o.startedAt - planning_sessions.startedAt BETWEEN 0 AND 300000)""")
        }
    }

    companion object {
        fun create(context: Context): VorsatzDatabase =
            Room.databaseBuilder(context, VorsatzDatabase::class.java, "vorsatz.db").addMigrations(MIGRATION_5_6).build()

        /** D-67: the first-step field is no longer shown; its content is kept as the last line of the notes ("→ …"). */
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE tasks SET notes = CASE WHEN notes = '' THEN '→ ' || firstStep ELSE notes || char(10) || '→ ' || firstStep END, " +
                        "firstStep = '' WHERE firstStep != ''"
                )
            }
        }
    }
}
