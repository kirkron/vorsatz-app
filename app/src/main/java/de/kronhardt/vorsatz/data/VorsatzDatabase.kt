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

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE status = 'OPEN' ORDER BY createdAt")
    fun observeOpen(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE parentId = :parentId")
    suspend fun children(parentId: Long): List<TaskEntity>

    @Insert suspend fun insert(task: TaskEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertAll(tasks: List<TaskEntity>)
    @Update suspend fun update(task: TaskEntity)
    @Delete suspend fun delete(tasks: List<TaskEntity>)

    @Query("SELECT * FROM occurrences WHERE taskId = :taskId ORDER BY id")
    suspend fun occurrences(taskId: Long): List<OccurrenceEntity>

    @Query("SELECT * FROM occurrences WHERE taskId IN (:taskIds)")
    suspend fun occurrencesOf(taskIds: List<Long>): List<OccurrenceEntity>

    @Insert suspend fun insertOccurrence(o: OccurrenceEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertOccurrences(o: List<OccurrenceEntity>)
    @Query("DELETE FROM occurrences WHERE id = :id") suspend fun deleteOccurrence(id: Long)

    @Query("SELECT * FROM attachments WHERE taskId = :taskId ORDER BY id")
    suspend fun attachments(taskId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE taskId IN (:taskIds)")
    suspend fun attachmentsOf(taskIds: List<Long>): List<AttachmentEntity>

    @Query("SELECT fileName FROM attachments") suspend fun allAttachmentFiles(): List<String>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertAttachments(a: List<AttachmentEntity>)
    @Query("DELETE FROM attachments WHERE taskId = :taskId AND fileName NOT IN (:keep)")
    suspend fun deleteAttachmentsExcept(taskId: Long, keep: List<String>)
}

// v2 (D-52): attachments table, added by an automatic migration (schemas/ holds v1 and v2)
@Database(
    entities = [TaskEntity::class, OccurrenceEntity::class, AttachmentEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class VorsatzDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao

    companion object {
        fun create(context: Context): VorsatzDatabase =
            Room.databaseBuilder(context, VorsatzDatabase::class.java, "vorsatz.db").build()
    }
}
