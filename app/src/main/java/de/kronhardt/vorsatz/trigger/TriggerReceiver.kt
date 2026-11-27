package de.kronhardt.vorsatz.trigger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.lock.LockReason
import java.time.Instant
import java.time.LocalDate

/** Our own exact alarm at the lock time (FR-TRG-1): lock, then plan the next trigger. Not exported. */
class TriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val trigger = (context.applicationContext as VorsatzApp).trigger
        if (intent.action == ACTION_TRIGGER) {
            val day = intent.getStringExtra(EXTRA_DAY)?.let(LocalDate::parse)
            val reason = intent.getStringExtra(EXTRA_REASON)?.let { runCatching { LockReason.valueOf(it) }.getOrNull() }
            val at = intent.getLongExtra(EXTRA_AT, 0)
            if (day != null && reason != null) trigger.fire(Trigger(day, Instant.ofEpochMilli(at), reason))
        }
        trigger.reschedule()
    }

    companion object {
        const val ACTION_TRIGGER = "de.kronhardt.vorsatz.TRIGGER"
        const val EXTRA_DAY = "day"
        const val EXTRA_REASON = "reason"
        const val EXTRA_AT = "at"
    }
}
