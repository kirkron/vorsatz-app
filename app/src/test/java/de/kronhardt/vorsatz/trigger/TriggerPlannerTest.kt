package de.kronhardt.vorsatz.trigger

import de.kronhardt.vorsatz.lock.LockReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** M6 trigger rules (FR-TRG-1/2/3/7, FR-PLN-13). 2026-11-27 is a Friday. */
class TriggerPlannerTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val fri = LocalDate.of(2026, 11, 27)
    private fun at(d: LocalDate, hhmm: String): Instant = LocalDateTime.of(d, LocalTime.parse(hhmm)).atZone(zone).toInstant()
    private val s = TriggerSettings(clockPackage = "com.google.android.deskclock")
    private fun alarm(d: LocalDate, hhmm: String, pkg: String? = "com.google.android.deskclock") = NextAlarm(at(d, hhmm), pkg)

    @Test fun alarmInTheMorningWindowIsTheTrigger() {
        val t = TriggerPlanner.next(at(fri, "22:00"), zone, alarm(fri.plusDays(1), "07:00"), s, firedDay = fri, doneDay = fri)
        assertEquals(Trigger(fri.plusDays(1), at(fri.plusDays(1), "07:00"), LockReason.ALARM), t)
    }

    @Test fun noAlarmTomorrowMeansFallback() {
        // next alarm only on Monday → Saturday falls back to 10:00
        val t = TriggerPlanner.next(at(fri, "22:00"), zone, alarm(fri.plusDays(3), "07:00"), s, fri, fri)
        assertEquals(Trigger(fri.plusDays(1), at(fri.plusDays(1), "10:00"), LockReason.FALLBACK), t)
    }

    @Test fun alarmsOutsideTheWindowOrFromAnotherAppDontCount() {
        val sat = fri.plusDays(1)
        assertEquals(LockReason.FALLBACK, TriggerPlanner.forDay(sat, alarm(sat, "13:30"), s, zone).reason)          // afternoon nap
        assertEquals(LockReason.FALLBACK, TriggerPlanner.forDay(sat, alarm(sat, "03:59"), s, zone).reason)
        assertEquals(LockReason.FALLBACK, TriggerPlanner.forDay(sat, alarm(sat, "07:00", "com.other.timer"), s, zone).reason)
        // creator unknown → accepted (FR-TRG-2)
        assertEquals(LockReason.ALARM, TriggerPlanner.forDay(sat, alarm(sat, "07:00", null), s, zone).reason)
        // any clock app accepted when none was chosen
        assertEquals(LockReason.ALARM, TriggerPlanner.forDay(sat, alarm(sat, "07:00", "com.other.timer"), s.copy(clockPackage = null), zone).reason)
    }

    @Test fun todaysTriggerStillAheadIsScheduledToday() {
        val t = TriggerPlanner.next(at(fri, "06:00"), zone, alarm(fri, "07:00"), s, firedDay = null, doneDay = null)
        assertEquals(at(fri, "07:00"), t.at)
    }

    @Test fun firedOrPlannedTodayMovesOnToTomorrow() {
        // snoozing changes the next alarm to 07:10 today, but today already fired → tomorrow (snooze opens no window)
        val snoozed = TriggerPlanner.next(at(fri, "07:01"), zone, alarm(fri, "07:10"), s, firedDay = fri, doneDay = null)
        assertEquals(fri.plusDays(1), snoozed.day)
        // planned before the alarm (voluntary session at 06:30) → today doesn't lock
        val planned = TriggerPlanner.next(at(fri, "06:40"), zone, alarm(fri, "07:00"), s, firedDay = null, doneDay = fri)
        assertEquals(fri.plusDays(1), planned.day)
    }

    @Test fun tomorrowAlreadyPlannedIsSkipped() {
        val t = TriggerPlanner.next(at(fri, "22:00"), zone, null, s, firedDay = fri, doneDay = fri.plusDays(1))
        assertEquals(fri.plusDays(2), t.day)
    }

    @Test fun setupAfterTodaysFallbackDoesNotLockImmediately() {
        val t = TriggerPlanner.next(at(fri, "11:00"), zone, null, s, firedDay = null, doneDay = null)
        assertEquals(fri.plusDays(1), t.day)
    }

    @Test fun missedTriggerIsCaughtUp() {
        val sch = Trigger(fri, at(fri, "07:00"), LockReason.ALARM)
        assertEquals(sch, TriggerPlanner.missed(at(fri, "08:30"), zone, sch, firedDay = null, doneDay = null))
        assertNull(TriggerPlanner.missed(at(fri, "06:59"), zone, sch, null, null))                       // not yet
        assertNull(TriggerPlanner.missed(at(fri, "08:30"), zone, sch, firedDay = fri, doneDay = null))   // already fired
        assertNull(TriggerPlanner.missed(at(fri, "08:30"), zone, sch, null, doneDay = fri))              // already planned
        assertNull(TriggerPlanner.missed(at(fri.plusDays(1), "08:30"), zone, sch, null, null))           // yesterday's
    }

    @Test fun dstMorningsUseLocalTime() {
        val springForward = LocalDate.of(2026, 3, 29)
        val fallBack = LocalDate.of(2026, 10, 25)
        assertEquals(LocalTime.of(10, 0), TriggerPlanner.forDay(springForward, null, s, zone).at.atZone(zone).toLocalTime())
        assertEquals(LocalTime.of(10, 0), TriggerPlanner.forDay(fallBack, null, s, zone).at.atZone(zone).toLocalTime())
        val a = NextAlarm(LocalDateTime.of(springForward, LocalTime.of(7, 0)).atZone(zone).toInstant(), null)
        assertEquals(LockReason.ALARM, TriggerPlanner.forDay(springForward, a, s, zone).reason)
    }

    @Test fun fallbackModes() {
        val wk = TriggerPlanner.expand(FallbackMode.WEEKDAY_WEEKEND, listOf(LocalTime.of(9, 0), LocalTime.of(11, 0)))
        val st = s.copy(fallback = wk)
        assertEquals(LocalTime.of(9, 0), st.fallbackFor(fri))
        assertEquals(LocalTime.of(11, 0), st.fallbackFor(fri.plusDays(1)))
        assertEquals(LocalTime.of(11, 0), st.fallbackFor(fri.plusDays(2)))
        assertEquals(List(7) { LocalTime.of(8, 30) }, TriggerPlanner.expand(FallbackMode.SAME, listOf(LocalTime.of(8, 30))))
    }

    @Test fun eveningReminderLearnsFromActualStarts() {
        assertEquals(LocalTime.of(20, 0), TriggerPlanner.eveningReminder(listOf(LocalTime.of(21, 0), LocalTime.of(21, 30))))
        assertEquals(LocalTime.of(21, 30), TriggerPlanner.eveningReminder(listOf("21:00", "21:30", "22:10").map(LocalTime::parse)))
        assertEquals(LocalTime.of(23, 0), TriggerPlanner.eveningReminder(listOf("23:40", "23:50", "23:55").map(LocalTime::parse)))   // clamped
        assertEquals(LocalTime.of(17, 0), TriggerPlanner.eveningReminder(listOf("16:00", "16:10", "16:20").map(LocalTime::parse)))
        // only the last 7 count
        val old = List(10) { LocalTime.of(17, 0) } + List(7) { LocalTime.of(21, 0) }
        assertEquals(LocalTime.of(21, 0), TriggerPlanner.eveningReminder(old))
    }

    @Test fun eveningStartsAfterMidnightCountAsLate() {
        // the backup's starts: the median is 23:08, not 22:34
        val starts = listOf("22:34", "23:27", "00:25", "23:09", "00:03", "23:08", "21:26").map(LocalTime::parse)
        assertEquals(LocalTime.of(23, 0), TriggerPlanner.eveningReminder(starts))       // 23:10, clamped to 23:00
        assertEquals(LocalTime.of(22, 0), TriggerPlanner.eveningReminder(listOf("21:30", "22:00", "00:30").map(LocalTime::parse)))
    }

    @Test fun nightBelongsToTheDayBefore() {
        val z = java.time.ZoneId.of("Europe/Berlin")
        val d = java.time.LocalDate.of(2026, 12, 23)
        fun at(h: Int, m: Int) = java.time.ZonedDateTime.of(d, LocalTime.of(h, m), z)
        val lock = at(7, 0)
        assertEquals(d.minusDays(1), TriggerPlanner.planningDay(at(0, 25), lock, null, null))   // "Plan tomorrow" → the 23rd
        assertEquals(d, TriggerPlanner.planningDay(at(4, 0), lock, null, null))
        assertEquals(d, TriggerPlanner.planningDay(at(2, 0), at(1, 30), null, null))           // the lock came first
        assertEquals(d, TriggerPlanner.planningDay(at(0, 25), lock, d, null))                  // already fired
        assertEquals(d, TriggerPlanner.planningDay(at(0, 25), lock, null, d))                  // already planned
        assertEquals(d, TriggerPlanner.planningDay(at(17, 0), null, null, null))
    }
}
