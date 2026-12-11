package de.kronhardt.vorsatz.monitor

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
import de.kronhardt.vorsatz.calendar.CalendarSelection
import de.kronhardt.vorsatz.calendar.EventWriter
import de.kronhardt.vorsatz.calendar.NewEvent
import de.kronhardt.vorsatz.calendar.WriteTarget
import de.kronhardt.vorsatz.data.PlannedBlockEntity
import de.kronhardt.vorsatz.engine.Engine
import de.kronhardt.vorsatz.engine.EngineConfig
import de.kronhardt.vorsatz.engine.Interval
import de.kronhardt.vorsatz.lock.LockState
import de.kronhardt.vorsatz.planning.BlockFormat
import de.kronhardt.vorsatz.planning.SessionViewModel
import de.kronhardt.vorsatz.tasks.TaskFormat
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * D-122, the prompt (Fogg, 2009): for tasks that asked for it ("Let me know when there's time"), a check every half
 * hour within the day window: if the calendar is free right now for long enough, one notification ("Time for …?")
 * with "Plan it now", which writes a block from now on (check-in included). At most once a day per task, never
 * during a lock, and only while such tasks exist.
 */
class FreeTimeNudge(private val app: VorsatzApp) {
    private val alarms: AlarmManager get() = app.getSystemService(AlarmManager::class.java)
    private val zone get() = ZoneId.systemDefault()

    /** Arms the next check (or none, if no task wants it). */
    fun reschedule() {
        app.appScope.launch {
            val any = app.database.tasks().nudgeTasks().isNotEmpty()
            val pi = checkIntent()
            if (!any) { alarms.cancel(pi); return@launch }
            val at = NudgeRules.nextCheck(Instant.now(), zone, EngineConfig())
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)     // inexact is fine here
        }
    }

    /** The half-hourly check. */
    suspend fun check() {
        try {
            if (app.lock.state.value !is LockState.Unlocked) return
            val now = Instant.now(); val today = LocalDate.now(zone)
            val c = EngineConfig(calibration = app.calibration.applied, zone = zone)
            val window = Engine.window(today, zone, now, c) ?: return
            val tasks = app.database.tasks().nudgeTasks().filter { it.nudgedOn != today }
            if (tasks.isEmpty()) return
            val events = runCatching { CalendarSelection.repository(app).instances(window.start, window.end) }.getOrNull() ?: return
            val slot = Engine.freeSlots(Engine.busy(events, window), window, c).firstOrNull() ?: return
            val scheduled = app.database.planning().blocksOn(today).map { it.taskId }.toSet()
            val pick = NudgeRules.pick(tasks, slot, today, scheduled, c) ?: return
            app.tasks.markNudged(pick.first.id, today)
            show(pick.first, Interval(slot.start, slot.start.plus(Duration.ofMinutes(pick.second.toLong()))), slot.end)
        } finally { reschedule() }
    }

    private fun show(t: de.kronhardt.vorsatz.data.TaskEntity, block: Interval, freeUntil: Instant) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = app.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, app.getString(R.string.channel_nudge), NotificationManager.IMPORTANCE_DEFAULT))
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(zone)
        val plan = PendingIntent.getBroadcast(app, t.id.toInt() * 2,
            Intent(app, NudgeReceiver::class.java).setAction(ACTION_PLAN).putExtra(EXTRA_TASK, t.id)
                .putExtra(EXTRA_START, block.start.toEpochMilli()).putExtra(EXTRA_END, block.end.toEpochMilli()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val dismiss = PendingIntent.getBroadcast(app, t.id.toInt() * 2 + 1,
            Intent(app, NudgeReceiver::class.java).setAction(ACTION_DISMISS).putExtra(EXTRA_TASK, t.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(app.getString(R.string.nudge_title, t.title))
            .setContentText(app.getString(R.string.nudge_text, time.format(freeUntil), TaskFormat.duration(app, Duration.between(block.start, block.end).toMinutes().toInt())))
            .setContentIntent(open).setAutoCancel(true)
            .setTimeoutAfter(Duration.ofMinutes(30).toMillis())
            .addAction(0, app.getString(R.string.nudge_plan), plan)
            .addAction(0, app.getString(R.string.nudge_not_now), dismiss)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(notificationId(t.id), n) }
    }

    /** "Plan it now": a block from now on in the calendar blocks go to, with its check-in. */
    suspend fun plan(taskId: Long, start: Instant, end: Instant) {
        val nmc = NotificationManagerCompat.from(app)
        val t = app.tasks.get(taskId) ?: run { nmc.cancel(notificationId(taskId)); return }
        val calendar = WriteTarget.selected(app, WriteTarget.candidates(app, CalendarSelection.repository(app).calendars()))
        if (calendar == null) {     // no calendar chosen yet: the app asks for one
            nmc.cancel(notificationId(taskId))
            app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        // the slot may have started a while ago: keep the length, start now
        val s = maxOf(start, Instant.now()); val e = s.plus(Duration.between(start, end))
        val eventId = EventWriter(app.contentResolver).insert(calendar.id, NewEvent(t.title, BlockFormat.description(t.notes), s, e), zone, SessionViewModel.REMINDER_MIN)
        val block = PlannedBlockEntity(taskId = t.id, sessionId = null, kind = "FULL", calendarId = calendar.id, eventId = eventId,
            title = t.title, day = LocalDate.now(zone), start = s, end = e, estimateMin = t.leftMin ?: t.estimateMin)
        val id = app.database.planning().insertBlock(block)
        app.checkIns.schedule(block.copy(id = id))
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(zone)
        val done = NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(app.getString(R.string.nudge_planned, t.title, time.format(e))).setSilent(true)
            .setTimeoutAfter(Duration.ofSeconds(8).toMillis()).build()
        runCatching { nmc.notify(notificationId(taskId), done) }
    }

    private fun checkIntent() = PendingIntent.getBroadcast(app, 0, Intent(app, NudgeReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        const val CHANNEL = "nudge"
        const val ACTION_CHECK = "de.kronhardt.vorsatz.NUDGE_CHECK"
        const val ACTION_PLAN = "de.kronhardt.vorsatz.NUDGE_PLAN"
        const val ACTION_DISMISS = "de.kronhardt.vorsatz.NUDGE_DISMISS"
        const val EXTRA_TASK = "task"
        const val EXTRA_START = "start"
        const val EXTRA_END = "end"
        fun notificationId(taskId: Long) = 20_000 + taskId.toInt()
    }
}

/** D-122: the pure parts of the free-time prompt (unit-tested). */
object NudgeRules {
    const val EVERY_MIN = 30L
    /** A slot counts as "free now" if it starts within this many minutes. */
    const val NOW_MIN = 5L

    /** The next half hour (:00 or :30) within the day window; before the window, its start; after it, tomorrow's start. */
    fun nextCheck(now: Instant, zone: ZoneId, c: EngineConfig): Instant {
        val t = now.atZone(zone)
        val next = t.withSecond(0).withNano(0).let { it.withMinute(if (it.minute < 30) 30 else 0).let { m -> if (m.minute == 0) m.plusHours(1) else m } }
        val day = t.toLocalDate()
        val start = day.atTime(c.dayStart).atZone(zone)
        val end = if (c.dayEnd.isAfter(c.dayStart)) day.atTime(c.dayEnd).atZone(zone) else day.plusDays(1).atTime(c.dayEnd).atZone(zone)
        return when {
            next.isBefore(start) -> start.toInstant()
            !next.isBefore(end) -> day.plusDays(1).atTime(c.dayStart).atZone(zone).toInstant()
            else -> next.toInstant()
        }
    }

    /**
     * The task to prompt for, and its minutes: the first (by the planning score) that is due on [day], not planned
     * already, and fits the free [slot], if that slot starts now.
     */
    fun pick(tasks: List<de.kronhardt.vorsatz.data.TaskEntity>, slot: Interval, day: LocalDate, scheduled: Set<Long>, c: EngineConfig,
             now: Instant = Instant.now()): Pair<de.kronhardt.vorsatz.data.TaskEntity, Int>? {
        if (slot.start.isAfter(now.plus(Duration.ofMinutes(NOW_MIN)))) return null
        val byId = tasks.associateBy { it.id }
        return Engine.candidates(tasks, day, scheduled, emptySet(), c)
            .firstOrNull { it.kind == de.kronhardt.vorsatz.engine.BlockKind.FULL && it.durationMin <= Duration.between(maxOf(slot.start, now), slot.end).toMinutes() }
            ?.let { byId.getValue(it.taskId) to it.durationMin }
    }
}

/** The check alarm and the notification's buttons (not exported). */
class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as VorsatzApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                when (intent.action) {
                    FreeTimeNudge.ACTION_CHECK -> app.nudge.check()
                    FreeTimeNudge.ACTION_PLAN -> app.nudge.plan(intent.getLongExtra(FreeTimeNudge.EXTRA_TASK, -1),
                        Instant.ofEpochMilli(intent.getLongExtra(FreeTimeNudge.EXTRA_START, 0)), Instant.ofEpochMilli(intent.getLongExtra(FreeTimeNudge.EXTRA_END, 0)))
                    FreeTimeNudge.ACTION_DISMISS -> NotificationManagerCompat.from(app).cancel(FreeTimeNudge.notificationId(intent.getLongExtra(FreeTimeNudge.EXTRA_TASK, -1)))
                }
            } finally { pending.finish() }
        }
    }
}
