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

/** Application-wide singletons (manual DI, D-2). */
class VorsatzApp : Application() {
    val database: VorsatzDatabase by lazy { VorsatzDatabase.create(this) }
    val attachments: AttachmentStore by lazy { AttachmentStore(this) }
    val tasks: TaskRepository by lazy { TaskRepository(database) }
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val lock: LockRepository by lazy { LockRepository(this, database, appScope) }
    val catalog: AppCatalog by lazy { AppCatalog(this) }
    val blocklist: BlocklistRepository by lazy { BlocklistRepository(this, database, lock, catalog) }

    /** The user's usual planning time (FR-PLN-8): median of the last 14 sessions, null with fewer than 3. */
    suspend fun usualSessionMinutes(): Int? = SessionStats.usualMinutes(database.planning().recentDurations(14))

    override fun onCreate() {
        super.onCreate()
        // Remove attachment files no task references any more (discarded captures, deleted tasks; D-52).
        appScope.launch { attachments.cleanupOrphans(database.tasks().allAttachmentFiles().toSet()) }
    }
}
