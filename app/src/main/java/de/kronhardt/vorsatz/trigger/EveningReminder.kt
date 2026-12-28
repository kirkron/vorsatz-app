package de.kronhardt.vorsatz.trigger

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.kronhardt.vorsatz.MainActivity
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The evening reminder (FR-PLN-13, D-36): one notification "Plan tomorrow now?" with [Plan tomorrow] [In 30 min]
 * [Dismiss], at the learned time. Not sent if tomorrow is already planned; "In 30 min" re-asks exactly once.
 */
object EveningReminder {
    private const val CHANNEL = "evening"
    private const val NOTIFICATION_ID = 2001
    const val ACTION_FIRE = "de.kronhardt.vorsatz.EVENING"
    const val ACTION_LATER = "de.kronhardt.vorsatz.EVENING_LATER"
    const val ACTION_DISMISS = "de.kronhardt.vorsatz.EVENING_DISMISS"
    private const val EXTRA_REASK = "reask"

    fun schedule(context: Context, trigger: TriggerRepository) {
        val app = context.applicationContext as VorsatzApp
        if (app.lock.setupDate == null) { cancel(context); return }
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val time = trigger.eveningReminderTime()
        var day = LocalDate.now(zone)
        var at = day.atTime(time).atZone(zone).toInstant()
        if (!at.isAfter(now)) { day = day.plusDays(1); at = day.atTime(time).atZone(zone).toInstant() }
        set(context, at, reask = false)
    }

    private fun set(context: Context, at: Instant, reask: Boolean) {
        val am = context.getSystemService(AlarmManager::class.java)
        // inexact is fine for a reminder, and needs no exact-alarm permission
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), fireIntent(context, reask))
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(fireIntent(context, false))
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun fireIntent(context: Context, reask: Boolean) = PendingIntent.getBroadcast(
        context, 2, Intent(context, EveningReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_REASK, reask),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun show(context: Context, reask: Boolean) {
        val app = context.applicationContext as VorsatzApp
        val tomorrow = app.trigger.planningDay().plusDays(1)      // D-128
        if (app.trigger.isPreplanned(tomorrow) || app.trigger.doneDay == tomorrow) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.channel_evening), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, 3,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_PLAN, true).putExtra(MainActivity.EXTRA_TOMORROW, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun action(a: String, code: Int) = PendingIntent.getBroadcast(context, code, Intent(context, EveningReceiver::class.java).setAction(a),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.evening_title))
            .setContentText(context.getString(R.string.evening_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.evening_plan), open)
        if (!reask) b.addAction(0, context.getString(R.string.evening_later), action(ACTION_LATER, 4))
        b.addAction(0, context.getString(R.string.evening_dismiss), action(ACTION_DISMISS, 5))
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, b.build()) }
    }

    /** "In 30 min": re-asks once, then the next reminder is tomorrow evening. */
    fun later(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        set(context, Instant.now().plusSeconds(30 * 60), reask = true)
    }

    fun dismiss(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    class EveningReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val app = context.applicationContext as VorsatzApp
            when (intent.action) {
                ACTION_FIRE -> {
                    show(context, intent.getBooleanExtra(EXTRA_REASK, false))
                    schedule(context, app.trigger)   // next evening (also after the one re-ask, which replaced it)
                }
                ACTION_LATER -> later(context)
                ACTION_DISMISS -> dismiss(context)
            }
        }
    }
}
