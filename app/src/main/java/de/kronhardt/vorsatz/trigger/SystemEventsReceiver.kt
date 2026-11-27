package de.kronhardt.vorsatz.trigger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.kronhardt.vorsatz.VorsatzApp

/** Boot, app update, time and zone changes, next-alarm changes: re-plan the trigger (FR-TRG-1, -6, -7). */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as VorsatzApp).trigger.reschedule()
    }
}
