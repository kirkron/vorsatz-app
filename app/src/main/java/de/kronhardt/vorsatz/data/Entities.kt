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

class Converters {
    @TypeConverter fun dateToLong(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun longToDate(v: Long?): LocalDate? = v?.let(LocalDate::ofEpochDay)
    @TypeConverter fun timeToInt(t: LocalTime?): Int? = t?.toSecondOfDay()
    @TypeConverter fun intToTime(v: Int?): LocalTime? = v?.let { LocalTime.ofSecondOfDay(it.toLong()) }
    @TypeConverter fun instantToLong(i: Instant?): Long? = i?.toEpochMilli()
    @TypeConverter fun longToInstant(v: Long?): Instant? = v?.let(Instant::ofEpochMilli)
}
