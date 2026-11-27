package de.kronhardt.vorsatz.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RecurrenceTest {
    private val fri = LocalDate.of(2026, 11, 27) // a Friday

    // --- M2 exit criterion: dog bowls re-due 3 days after completion ---
    @Test fun dogBowlsDueThreeDaysAfterCompletion() {
        val r = Recurrence.AfterCompletion(3)
        assertEquals(fri, Schedule.firstDue(r, fri))
        assertEquals(fri.plusDays(3), Schedule.nextDue(r, due = fri, completedOn = fri))
    }

    @Test fun afterCompletionCountsFromActualCompletionNotFromDueDate() {
        val r = Recurrence.AfterCompletion(3)
        // due Friday, done 2 days late on Sunday -> next Wednesday, missed repetitions don't pile up
        assertEquals(LocalDate.of(2026, 12, 2), Schedule.nextDue(r, due = fri, completedOn = fri.plusDays(2)))
    }

    @Test fun weeklyFirstDueIsTodayIfSameWeekday() =
        assertEquals(fri, Schedule.firstDue(Recurrence.Fixed(FixedRule.Weekly(DayOfWeek.FRIDAY)), fri))

    @Test fun weeklyNextIsAWeekLater() =
        assertEquals(fri.plusWeeks(1), Schedule.nextDue(Recurrence.Fixed(FixedRule.Weekly(DayOfWeek.FRIDAY)), fri, fri))

    @Test fun weeklyCompletedLateSkipsMissedWeeks() =
        // due Fri 27 Nov, done Sat 12 Dec -> next Fri 18 Dec, not Fri 4 Dec
        assertEquals(LocalDate.of(2026, 12, 18), Schedule.nextDue(Recurrence.Fixed(FixedRule.Weekly(DayOfWeek.FRIDAY)), fri, LocalDate.of(2026, 12, 12)))

    @Test fun weekdaysSkipWeekend() =
        assertEquals(LocalDate.of(2026, 11, 30), Schedule.nextDue(Recurrence.Fixed(FixedRule.Weekdays), fri, fri))

    @Test fun dailyCompletedEarlyStillMovesPastDue() =
        assertEquals(fri.plusDays(1), Schedule.nextDue(Recurrence.Fixed(FixedRule.Daily), due = fri, completedOn = fri.minusDays(1)))

    @Test fun everyTwoWeeksKeepsParity() {
        val r = Recurrence.Fixed(FixedRule.EveryTwoWeeks(DayOfWeek.FRIDAY))
        assertEquals(fri.plusWeeks(2), Schedule.nextDue(r, fri, fri))
        // done 3 weeks late -> the next date on the 2-week grid after completion: +4 weeks
        assertEquals(fri.plusWeeks(4), Schedule.nextDue(r, fri, fri.plusWeeks(3)))
    }

    @Test fun monthlyOn31stClampsToShortMonths() {
        val r = Recurrence.Fixed(FixedRule.Monthly(31))
        assertEquals(LocalDate.of(2026, 11, 30), Schedule.firstDue(r, fri))
        assertEquals(LocalDate.of(2026, 12, 31), Schedule.nextDue(r, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30)))
        assertEquals(LocalDate.of(2027, 2, 28), Schedule.nextDue(r, LocalDate.of(2027, 1, 31), LocalDate.of(2027, 1, 31)))
    }

    @Test fun monthlyFirstDueNextMonthIfDayPassed() =
        assertEquals(LocalDate.of(2026, 12, 15), Schedule.firstDue(Recurrence.Fixed(FixedRule.Monthly(15)), fri))

    @Test fun noneHasNoDueDates() {
        assertNull(Schedule.firstDue(Recurrence.None, fri))
        assertNull(Schedule.nextDue(Recurrence.None, fri, fri))
    }

    @Test fun rruleRoundTrip() {
        val rules = listOf(FixedRule.Daily, FixedRule.Weekdays, FixedRule.Weekly(DayOfWeek.MONDAY),
            FixedRule.EveryTwoWeeks(DayOfWeek.SUNDAY), FixedRule.Monthly(27))
        rules.forEach { assertEquals(it, FixedRule.fromRRule(it.toRRule())) }
    }

    @Test fun rruleOutsideSubsetIsRejected() {
        assertNull(FixedRule.fromRRule("FREQ=YEARLY"))
        assertNull(FixedRule.fromRRule("FREQ=WEEKLY;INTERVAL=3;BYDAY=MO"))
        assertNull(FixedRule.fromRRule("FREQ=DAILY;COUNT=5"))
        assertNull(FixedRule.fromRRule("garbage"))
    }
}
