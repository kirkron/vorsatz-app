package de.kronhardt.vorsatz.trigger

import de.kronhardt.vorsatz.lock.LockReason
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** How the fallback times are entered (FR-TRG-3): the same every day, weekdays vs. weekend, or per day. */
enum class FallbackMode { SAME, WEEKDAY_WEEKEND, EACH }

/** Trigger settings (FR-TRG-1…4). [fallback] has one time per weekday, Monday first. */
data class TriggerSettings(
    /** Clock app chosen in setup; null = accept any alarm (FR-TRG-2). */
    val clockPackage: String? = null,
    val windowStart: LocalTime = LocalTime.of(4, 0),
    val windowEnd: LocalTime = LocalTime.of(12, 0),
    val fallbackMode: FallbackMode = FallbackMode.SAME,
    val fallback: List<LocalTime> = List(7) { LocalTime.of(10, 0) },
) {
    fun fallbackFor(day: LocalDate): LocalTime = fallback[day.dayOfWeek.value - 1]
}

/** The system's next alarm (AlarmManager.getNextAlarmClock), with its creator if known. */
data class NextAlarm(val at: Instant, val creatorPackage: String?)

/** When and why a day's lock engages. */
data class Trigger(val day: LocalDate, val at: Instant, val reason: LockReason)

/**
 * The trigger rules (FR-TRG-1/2/3/7), pure and unit-tested. All instants come from local wall-clock times through
 * [ZoneId], so DST days work like any other day.
 */
object TriggerPlanner {

    /** FR-TRG-2: only alarms from the chosen clock app, if Android tells us who created the alarm. */
    fun accepts(a: NextAlarm, s: TriggerSettings): Boolean =
        s.clockPackage == null || a.creatorPackage == null || a.creatorPackage == s.clockPackage

    /** The trigger of [day]: its alarm if one falls into the morning window, otherwise the fallback time (FR-TRG-1, -3). */
    fun forDay(day: LocalDate, alarm: NextAlarm?, s: TriggerSettings, zone: ZoneId): Trigger {
        if (alarm != null && accepts(alarm, s)) {
            val local = alarm.at.atZone(zone)
            val t = local.toLocalTime()
            if (local.toLocalDate() == day && !t.isBefore(s.windowStart) && t.isBefore(s.windowEnd)) return Trigger(day, alarm.at, LockReason.ALARM)
        }
        return Trigger(day, day.atTime(s.fallbackFor(day)).atZone(zone).toInstant(), LockReason.FALLBACK)
    }

    /**
     * The next trigger to schedule: today's, unless it already fired, today is already planned, or its time has
     * passed; otherwise tomorrow's. [firedDay] = day whose trigger already fired; [doneDay] = day already planned.
     */
    fun next(now: Instant, zone: ZoneId, alarm: NextAlarm?, s: TriggerSettings, firedDay: LocalDate?, doneDay: LocalDate?): Trigger {
        val today = now.atZone(zone).toLocalDate()
        if (firedDay != today && doneDay != today) {
            val t = forDay(today, alarm, s, zone)
            if (t.at.isAfter(now)) return t
        }
        var day = today.plusDays(1)
        // a session done in advance (evening pre-planning doesn't count as done, FR-TRG-5) skips that day's lock
        if (doneDay == day) day = day.plusDays(1)
        return forDay(day, alarm, s, zone)
    }

    /**
     * FR-TRG-7 catch-up: the trigger scheduled for today has passed without firing (phone off, app killed) and today
     * isn't planned yet → lock now. Returns the trigger to apply, or null.
     */
    fun missed(now: Instant, zone: ZoneId, scheduled: Trigger?, firedDay: LocalDate?, doneDay: LocalDate?): Trigger? {
        val today = now.atZone(zone).toLocalDate()
        val t = scheduled ?: return null
        return t.takeIf { it.day == today && !it.at.isAfter(now) && firedDay != today && doneDay != today }
    }

    /** Times entered in setup → one per weekday (Monday first). */
    fun expand(mode: FallbackMode, entered: List<LocalTime>): List<LocalTime> = when (mode) {
        FallbackMode.SAME -> List(7) { entered[0] }
        FallbackMode.WEEKDAY_WEEKEND -> List(7) { if (it < 5) entered[0] else entered[1] }
        FallbackMode.EACH -> entered.take(7)
    }

    /**
     * FR-PLN-13: evening reminder time = median start time of the last 7 evening sessions, clamped to 17:00–23:00,
     * 20:00 until there are 3 of them. Rounded to 5 minutes.
     */
    fun eveningReminder(starts: List<LocalTime>): LocalTime {
        val last = starts.takeLast(7)
        if (last.size < 3) return LocalTime.of(20, 0)
        val mins = last.map { it.toSecondOfDay() / 60 }.sorted()
        val m = if (mins.size % 2 == 1) mins[mins.size / 2] else (mins[mins.size / 2 - 1] + mins[mins.size / 2]) / 2
        val r = ((m + 2) / 5 * 5).coerceIn(17 * 60, 23 * 60)
        return LocalTime.of(r / 60, r % 60)
    }

    val WEEKDAYS: List<DayOfWeek> = DayOfWeek.entries
}
