package de.kronhardt.vorsatz

import android.app.Application
import de.kronhardt.vorsatz.data.VorsatzDatabase
import de.kronhardt.vorsatz.tasks.TaskRepository

/** Application-wide singletons (manual DI, D-2). */
class VorsatzApp : Application() {
    val database: VorsatzDatabase by lazy { VorsatzDatabase.create(this) }
    val tasks: TaskRepository by lazy { TaskRepository(database) }
}
