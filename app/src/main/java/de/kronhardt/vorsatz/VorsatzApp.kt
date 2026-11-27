package de.kronhardt.vorsatz

import android.app.Application
import de.kronhardt.vorsatz.data.AttachmentStore
import de.kronhardt.vorsatz.data.VorsatzDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import de.kronhardt.vorsatz.tasks.TaskRepository

/** Application-wide singletons (manual DI, D-2). */
class VorsatzApp : Application() {
    val database: VorsatzDatabase by lazy { VorsatzDatabase.create(this) }
    val attachments: AttachmentStore by lazy { AttachmentStore(this) }
    val tasks: TaskRepository by lazy { TaskRepository(database) }
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Remove attachment files no task references any more (discarded captures, deleted tasks; D-52).
        appScope.launch { attachments.cleanupOrphans(database.tasks().allAttachmentFiles().toSet()) }
    }
}
