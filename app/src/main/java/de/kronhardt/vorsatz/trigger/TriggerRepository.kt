package de.kronhardt.vorsatz.trigger

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import de.kronhardt.vorsatz.BuildConfig
import de.kronhardt.vorsatz.lock.LockReason
import de.kronhardt.vorsatz.lock.LockRepository
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The trigger (M6): reads the system's next alarm, schedules Vorsatz's own exact alarm for the lock time, catches up
 * missed triggers, and keeps the day markers (fired, planned, pre-planned) the rules need. SharedPreferences, like
 * the lock state (D-56).
 */
class TriggerRepository(private val context: Context, private val lock: LockRepository) {
    private val prefs = context.getSharedPreferences("trigger", Context.MODE_PRIVATE)
    private val alarms: AlarmManager get() = context.getSystemService(AlarmManager::class.java)
    private fun zone() = ZoneId.systemDefault()
    private fun today() = LocalDate.now(zone())

    // ---------------- settings ----------------

    var settings: TriggerSettings
        get() = TriggerSettings(
            clockPackage = prefs.getString(K_CLOCK, null),
            fallbackMode = runCatching { FallbackMode.valueOf(prefs.getString(K_FB_MODE, null)!!) }.getOrDefault(FallbackMode.SAME),
            fallback = prefs.getString(K_FB_TIMES, null)?.split(',')?.mapNotNull { runCatching { LocalTime.parse(it) }.getOrNull() }
                ?.takeIf { it.size == 7 } ?: List(7) { LocalTime.of(10, 0) },
        )
        set(v) {
            prefs.edit().putString(K_CLOCK, v.clockPackage).putString(K_FB_MODE, v.fallbackMode.name)
                .putString(K_FB_TIMES, v.fallback.joinToString(",")).apply()
            reschedule()
        }

    /** Whether the clock-app question was answered (null clock = "any clock app" is a valid answer). */
    var clockChosen: Boolean
        get() = prefs.getBoolean(K_CLOCK_CHOSEN, false)
        set(v) { prefs.edit().putBoolean(K_CLOCK_CHOSEN, v).apply() }

    // ---------------- day markers ----------------

    private fun day(key: String): LocalDate? = prefs.getString(key, null)?.let(LocalDate::parse)
    private fun setDay(key: String, d: LocalDate?) { prefs.edit().putString(key, d?.toString()).apply() }

    /** The day whose trigger already fired (snoozing and re-scheduling must not lock again). */
    val firedDay: LocalDate? get() = day(K_FIRED)
    /** A day already planned by a completed session (not evening pre-planning). */
    val doneDay: LocalDate? get() = day(K_DONE)
    /** A day planned the evening before (FR-PLN-10): its morning session is a re-check (FR-TRG-5). */
    val preplannedDay: LocalDate? get() = day(K_PREPLANNED)
    fun isPreplanned(d: LocalDate) = preplannedDay == d

    /** D-128: the day that "today" means right now (the day before until the night is over), see [TriggerPlanner.planningDay]. */
    fun planningDay(now: java.time.ZonedDateTime = java.time.ZonedDateTime.now(zone())): LocalDate =
        TriggerPlanner.planningDay(now, scheduled?.at?.atZone(now.zone), firedDay, doneDay)

    /** A session for [d] completed (FR-LCK-6 counterpart): no lock that day any more. */
    fun markDone(d: LocalDate) { setDay(K_DONE, d); reschedule() }
    fun markPreplanned(d: LocalDate) { setDay(K_PREPLANNED, d) }

    /** FR-TRG-8: the first unlock after an alarm lock opens the planner, once per day. */
    fun takeAutoOpen(): Boolean {
        val t = today()
        val s = lock.effective()
        if (s !is de.kronhardt.vorsatz.lock.LockState.Locked || s.reason != LockReason.ALARM || s.day != t) return false
        if (day(K_AUTO_OPENED) == t) return false
        setDay(K_AUTO_OPENED, t); return true
    }

    // ---------------- evening starts (FR-PLN-13) ----------------

    fun recordEveningStart(t: LocalTime) {
        val list = eveningStarts() + t.withSecond(0).withNano(0)
        prefs.edit().putString(K_EVENING, list.takeLast(7).joinToString(",")).apply()
        EveningReminder.schedule(context, this)
    }

    fun eveningStarts(): List<LocalTime> = prefs.getString(K_EVENING, null)?.split(',')?.mapNotNull { runCatching { LocalTime.parse(it) }.getOrNull() }.orEmpty()
    fun eveningReminderTime(): LocalTime = TriggerPlanner.eveningReminder(eveningStarts())
    fun resetEveningLearning() { prefs.edit().remove(K_EVENING).apply(); EveningReminder.schedule(context, this) }

    // ---------------- scheduling ----------------

    fun nextAlarm(): NextAlarm? = alarms.nextAlarmClock?.let { NextAlarm(Instant.ofEpochMilli(it.triggerTime), it.showIntent?.creatorPackage) }

    /** The trigger currently scheduled (shown on the Today tab: "Next lock …"). */
    val scheduled: Trigger?
        get() = prefs.getString(K_SCHEDULED, null)?.split('|')?.takeIf { it.size == 3 }?.let {
            runCatching { Trigger(LocalDate.parse(it[0]), Instant.ofEpochMilli(it[1].toLong()), LockReason.valueOf(it[2])) }.getOrNull()
        }

    /**
     * Recompute and (re)schedule the next trigger. Runs on app start, boot, app update, time/zone changes and every
     * next-alarm change (FR-TRG-1, -6). Also catches up a missed trigger first (FR-TRG-7).
     */
    fun reschedule() {
        if (lock.setupDate == null) { cancel(); return }
        val now = Instant.now()
        TriggerPlanner.missed(now, zone(), scheduled, firedDay, doneDay)?.let { fire(it, caughtUp = true) }
        val next = TriggerPlanner.next(now, zone(), nextAlarm(), settings, firedDay, doneDay)
        prefs.edit().putString(K_SCHEDULED, "${next.day}|${next.at.toEpochMilli()}|${next.reason}").apply()
        val pi = triggerIntent(next)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at.toEpochMilli(), pi)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at.toEpochMilli(), pi)
        if (BuildConfig.DEBUG) Log.d(TAG, "scheduled $next")
        EveningReminder.schedule(context, this)
    }

    /** Our alarm fired (or a missed one is caught up): lock, remember the day, schedule the next one. */
    fun fire(t: Trigger, caughtUp: Boolean = false) {
        if (t.day != today() || doneDay == t.day || firedDay == t.day) return
        lock.lock(t.reason)
        setDay(K_FIRED, t.day)
        if (BuildConfig.DEBUG) Log.d(TAG, "fired $t caughtUp=$caughtUp")
    }

    private fun cancel() { alarms.cancel(triggerIntent(null)); prefs.edit().remove(K_SCHEDULED).apply() }

    private fun triggerIntent(t: Trigger?): PendingIntent = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, TriggerReceiver::class.java).setAction(TriggerReceiver.ACTION_TRIGGER).apply {
            if (t != null) putExtra(TriggerReceiver.EXTRA_DAY, t.day.toString()).putExtra(TriggerReceiver.EXTRA_REASON, t.reason.name).putExtra(TriggerReceiver.EXTRA_AT, t.at.toEpochMilli())
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Everything back to defaults (Reset, D-60). */
    fun clear() { cancel(); EveningReminder.cancel(context); prefs.edit().clear().apply() }

    companion object {
        const val TAG = "VorsatzTrigger"
        private const val K_CLOCK = "clock_pkg"
        private const val K_CLOCK_CHOSEN = "clock_chosen"
        private const val K_FB_MODE = "fallback_mode"
        private const val K_FB_TIMES = "fallback_times"
        private const val K_FIRED = "fired_day"
        private const val K_DONE = "done_day"
        private const val K_PREPLANNED = "preplanned_day"
        private const val K_AUTO_OPENED = "auto_opened_day"
        private const val K_SCHEDULED = "scheduled"
        private const val K_EVENING = "evening_starts"
    }
}
