package de.kronhardt.vorsatz

import android.app.Application
import de.kronhardt.vorsatz.data.AttachmentStore
import de.kronhardt.vorsatz.data.VorsatzDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import de.kronhardt.vorsatz.tasks.TaskRepository
import de.kronhardt.vorsatz.lock.AppCatalog
import de.kronhardt.vorsatz.lock.BlocklistRepository
import de.kronhardt.vorsatz.lock.LockRepository
import de.kronhardt.vorsatz.planning.SessionStats
import de.kronhardt.vorsatz.trigger.TriggerRepository
import kotlinx.coroutines.withContext

/** Application-wide singletons (manual DI, D-2). */
class VorsatzApp : Application() {
    val database: VorsatzDatabase by lazy { VorsatzDatabase.create(this) }
    val attachments: AttachmentStore by lazy { AttachmentStore(this) }
    val tasks: TaskRepository by lazy { TaskRepository(database) }
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val lock: LockRepository by lazy { LockRepository(this, database, appScope) }
    val catalog: AppCatalog by lazy { AppCatalog(this) }
    val blocklist: BlocklistRepository by lazy { BlocklistRepository(this, database, lock, catalog) }
    val trigger: TriggerRepository by lazy { TriggerRepository(this, lock) }
    val checkIns: de.kronhardt.vorsatz.monitor.CheckIns by lazy {
        de.kronhardt.vorsatz.monitor.CheckIns(this, database, tasks, de.kronhardt.vorsatz.calendar.EventWriter(contentResolver))
    }
    val calibration: de.kronhardt.vorsatz.monitor.Calibration by lazy { de.kronhardt.vorsatz.monitor.Calibration(this, database) }
    val pacing: de.kronhardt.vorsatz.monitor.Pacing by lazy { de.kronhardt.vorsatz.monitor.Pacing(this, database) }
    /** D-86: export / import of all app data. */
    val backup: de.kronhardt.vorsatz.data.Backup by lazy { de.kronhardt.vorsatz.data.Backup(this) }
    /** D-122: the free-time prompt. */
    val nudge: de.kronhardt.vorsatz.monitor.FreeTimeNudge by lazy { de.kronhardt.vorsatz.monitor.FreeTimeNudge(this) }
    val keepFor: de.kronhardt.vorsatz.tasks.KeepFor.Store by lazy { de.kronhardt.vorsatz.tasks.KeepFor.Store(this) }

    /** D-118: delete what is older than the keep-for limit (nothing by default). */
    suspend fun purgeOld() {
        val cut = keepFor.value.cutoff(java.time.LocalDate.now()) ?: return
        runCatching { tasks.purgeBefore(cut) }
    }

    /**
     * Reset (D-60): deletes tasks, plans, sessions, blocked apps and every setting. Blocks already written to the
     * calendar stay there. Not available during a lock (it would be an instant unlock, D-6).
     */
    suspend fun resetAll() {
        withContext(Dispatchers.IO) { database.clearAllTables() }
        attachments.cleanupOrphans(emptySet())
        trigger.clear()
        lock.clear()
        listOf("settings", "blocklist").forEach { getSharedPreferences(it, MODE_PRIVATE).edit().clear().commit() }
    }

    /** The user's usual planning time (FR-PLN-8): median of the last 14 sessions, null with fewer than 3. */
    suspend fun usualSessionMinutes(): Int? = SessionStats.usualMinutes(database.planning().recentDurations(14))

    override fun onCreate() {
        super.onCreate()
        // Remove attachment files no task references any more (discarded captures, deleted tasks; D-52).
        // D-118 first, so the clean-up also takes the pictures of tasks it deleted
        appScope.launch { purgeOld(); attachments.cleanupOrphans(database.tasks().allAttachmentFiles().toSet()) }
        // FR-TRG-6/7: every app start re-plans the trigger and catches up a missed one
        trigger.reschedule()
        nudge.reschedule()
    }
}
