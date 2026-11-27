package de.kronhardt.vorsatz.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.tasks.RepeatKind
import de.kronhardt.vorsatz.tasks.TaskDraft
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Debug builds only (src/debug): seeds test tasks without typing them through the tunnel, for tools/e2e.
 * Guarded by the DUMP permission, which adb's shell has and ordinary apps can't get.
 *
 *   adb shell am broadcast -n de.kronhardt.vorsatz/.debug.SeedReceiver --es preset m4
 *   adb shell am broadcast -n de.kronhardt.vorsatz/.debug.SeedReceiver --es block com.android.chrome --ez lock true
 */
class SeedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as VorsatzApp
        val today = LocalDate.now()
        val preset = intent.getStringExtra("preset") ?: "m4"
        // M5: block the given packages (comma separated) and/or engage a lock as on a day without an alarm
        intent.getStringExtra("block")?.let { list ->
            val pending = goAsync()
            app.appScope.launch {
                try {
                    val apps = list.split(',').mapNotNull { app.catalog.describe(it.trim()) }
                    app.blocklist.add(apps) { "USER" }
                    if (app.lock.setupDate == null) app.lock.setupDate = today
                    if (intent.getBooleanExtra("lock", false)) app.lock.lock(de.kronhardt.vorsatz.lock.LockReason.FALLBACK)
                    pending.resultData = "blocked ${apps.size}"
                } finally { pending.finish() }
            }
            return
        }
        val drafts = when (preset) {
            "m4" -> listOf(
                TaskDraft(title = "E2E_Seminar", needsPlanning = false, estimateMin = 45, deadline = today.plusDays(1), repeat = RepeatKind.NONE, firstStep = "Open the PDF"),
                TaskDraft(title = "E2E_Ink", needsPlanning = false, estimateMin = 15, deadline = today.plusDays(2), repeat = RepeatKind.NONE),
                TaskDraft(title = "E2E_Landlord", needsPlanning = false, estimateMin = 15, repeat = RepeatKind.NONE),
            )
            else -> emptyList()
        }
        val pending = goAsync()
        app.appScope.launch {
            try {
                drafts.forEach { app.tasks.save(it, editId = null) }
                Log.i("VorsatzSeed", "seeded ${drafts.size} tasks")
                pending.resultData = "seeded ${drafts.size}"
            } finally {
                pending.finish()
            }
        }
    }
}
