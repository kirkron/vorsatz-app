package de.kronhardt.vorsatz.trigger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.kronhardt.vorsatz.VorsatzApp
import kotlinx.coroutines.launch

/** Boot, app update, time and zone changes, next-alarm changes: re-plan the trigger (FR-TRG-1, -6, -7) and check-ins. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as VorsatzApp
        app.trigger.reschedule()
        app.nudge.reschedule()
        // M7: re-arm check-ins after boot/update; ones that ended meanwhile are asked now (FR-MON-1)
        val pending = goAsync()
        app.appScope.launch { try { app.checkIns.rescheduleAll() } finally { pending.finish() } }
    }
}
