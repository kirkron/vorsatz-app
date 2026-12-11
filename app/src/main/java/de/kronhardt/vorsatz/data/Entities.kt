package de.kronhardt.vorsatz.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class TaskStatus { OPEN, DONE, ARCHIVED }
enum class RecurrenceKind { NONE, FIXED, AFTER_COMPLETION }

/** A task (FR-TSK-1, data model §8.6). Recurrence: kind + rrule (FIXED) or intervalDays (AFTER_COMPLETION). */
@Entity(tableName = "tasks", indices = [Index("status"), Index("parentId")])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val estimateMin: Int? = null,
    val deadline: LocalDate? = null,
    val deadlineTime: LocalTime? = null,
    val needsPlanning: Boolean = false,
    val firstStep: String = "",
    val parentId: Long? = null,
    val prepForEventId: Long? = null,
    val recurrenceKind: RecurrenceKind = RecurrenceKind.NONE,
    val rrule: String? = null,
    val intervalDays: Int? = null,
    // FR-TSK-9 adaptation state
    val leadDays: Int = 0,
    val baselineEstimateMin: Int? = null,
    val baselineIntervalDays: Int? = null,
    val adaptedAtOccurrence: Int = 0,
    val lastAdaptation: String? = null,      // encoded Adaptation result (AdaptationCodec), shown on the summary
    val status: TaskStatus = TaskStatus.OPEN,
    val createdAt: Instant,
    val lastCompletedAt: Instant? = null,
    val nextDueDate: LocalDate? = null,
    val carriedOverCount: Int = 0,
    val rejectedCount: Int = 0,
    /** D-107: "How long did it take?" when a one-off task with an estimate was done without a block (calibration). DB v7. */
    val actualMin: Int? = null,
    /** D-107: completions in a row without a planned block (reset by a completed block); lowers the suggestion score. DB v7. */
    @androidx.room.ColumnInfo(defaultValue = "0") val unplannedStreak: Int = 0,
    /** D-108: marked partly done on this day (Today block or Tasks); cleared when the task is completed. DB v8. */
    val partlyDoneOn: LocalDate? = null,
    /** D-108: "How much is left?" after partly done; planned instead of the estimate until completed. DB v8. */
    val leftMin: Int? = null,
    // D-122: what helps when a task keeps being set aside (Fogg: motivation, ability, prompt). DB v10.
    /** Motivation, hope: why it matters, shown on the suggestion card. */
    val whyNote: String? = null,
    /** Motivation, pleasure: something nice to do alongside (temptation bundling), shown on the card. */
    val withNote: String? = null,
    /** Ability, time: suggest only this many minutes to get started; cleared when the task is completed. */
    val startMin: Int? = null,
    /** Prompt: a notification when the calendar has a free slot that fits. */
    @androidx.room.ColumnInfo(defaultValue = "0") val nudgeFree: Boolean = false,
    /** The day that notification last came (at most once a day). */
    val nudgedOn: LocalDate? = null,
    /** The day "What's missing?" was last asked after "Not today" (not again for 14 days). */
    val askedOn: LocalDate? = null,
)

/** One completed occurrence of a recurring task (FR-TSK-9 history). */
@Entity(
    tableName = "occurrences",
    foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class OccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val dueDate: LocalDate,
    val completedOn: LocalDate,
    val daysLate: Int,
    val plannedMin: Int? = null,
    val actualMin: Int? = null,
)

/** An image attached to a task, e.g. from a share (D-52). The file lives in filesDir/attachments/[fileName]. */
@Entity(
    tableName = "attachments",
    foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val fileName: String,
    val mimeType: String,
    val createdAt: Instant,
)

/** Outcome of a planned block (FR-PLN-2, answered by check-ins from M7 on). */
enum class BlockOutcome { NONE, DONE, PARTIAL, NOT_DONE }

/**
 * A block Vorsatz wrote to the calendar (§8.6). The local mapping Events._ID ↔ block (§7.3 "Linking"); the
 * description marker is the secondary key. [scheduled] turns false when the event was deleted in the calendar.
 */
@Entity(
    tableName = "planned_blocks",
    foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId"), Index("day"), Index("eventId")],
)
data class PlannedBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val sessionId: Long?,
    /** "FULL" or "PLAN" (engine BlockKind). */
    val kind: String,
    val calendarId: Long,
    val eventId: Long,
    val title: String,
    val day: LocalDate,
    val start: Instant,
    val end: Instant,
    val scheduled: Boolean = true,
    val outcome: BlockOutcome = BlockOutcome.NONE,
    val actualMin: Int? = null,
    val outcomeAt: Instant? = null,
    /** The task's estimate when the block was planned (FR-MON-3 calibration); null for planning blocks. DB v5. */
    val estimateMin: Int? = null,
)

enum class SessionMode { NORMAL, MINIMAL, EVENING, RECHECK, VOLUNTARY }
enum class TodayResult { CHANGED, CONFIRMED_UNCHANGED }

/** One planning session (FR-PLN-8 duration, FR-PLN-13 evening start times). */
@Entity(tableName = "planning_sessions", indices = [Index("forDate")])
data class PlanningSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val forDate: LocalDate,
    val startedAt: Instant,
    val mode: SessionMode,
    val completedAt: Instant? = null,
    val durationSec: Long? = null,
    val todayResult: TodayResult? = null,
    val blocksWritten: Int = 0,
    /** D-114: free minutes in the day window when the session started (learns how much a day holds). DB v9. */
    val freeMin: Int? = null,
)

enum class SuggestionAction { ACCEPTED, REJECTED, BROUGHT_BACK, MOVED }

/** What happened to a suggestion (§8.6), for the rejection penalty and later self-monitoring. */
@Entity(tableName = "suggestion_log", indices = [Index("taskId")])
data class SuggestionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val taskId: Long,
    val action: SuggestionAction,
    val at: Instant,
)

/**
 * A blocked app (FR-LCK-3, D-47). [source]: "SOCIAL_VIDEO", "GAME", "BROWSER" (accepted suggestion), "USER" (added by
 * hand) or "AUTO_<category>" (new install, D-48). [removeFrom]: removal made during a lock takes effect that day (D-6).
 */
@Entity(tableName = "block_rules")
data class BlockRuleEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val source: String,
    val addedAt: Instant,
    val removeFrom: LocalDate? = null,
)

enum class LockEventType { LOCK, UNLOCK, POSTPONE, EMERGENCY, SERVICE_DISABLED_DETECTED, AUTO_BLOCKED }

/** Neutral log of lock events (§8.6), for the Yesterday card (M7) and self-monitoring. */
@Entity(tableName = "lock_events", indices = [Index("at")])
data class LockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Instant,
    val type: LockEventType,
    val detail: String? = null,
)

class Converters {
    @TypeConverter fun dateToLong(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun longToDate(v: Long?): LocalDate? = v?.let(LocalDate::ofEpochDay)
    @TypeConverter fun timeToInt(t: LocalTime?): Int? = t?.toSecondOfDay()
    @TypeConverter fun intToTime(v: Int?): LocalTime? = v?.let { LocalTime.ofSecondOfDay(it.toLong()) }
    @TypeConverter fun instantToLong(i: Instant?): Long? = i?.toEpochMilli()
    @TypeConverter fun longToInstant(v: Long?): Instant? = v?.let(Instant::ofEpochMilli)
}

/** D-114: a day and the free minutes its planning session saw. */
data class DayFree(val forDate: LocalDate, val freeMin: Int)
