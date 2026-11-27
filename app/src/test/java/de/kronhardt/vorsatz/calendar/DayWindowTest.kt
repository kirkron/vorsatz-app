package de.kronhardt.vorsatz.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class DayWindowTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val newYork = ZoneId.of("America/New_York")
    private val day = LocalDate.of(2026, 11, 27)

    private fun timed(start: String, end: String, zone: ZoneId = berlin, title: String = "t") = EventInstance(
        instanceKey = title + start, eventId = 1, calendarId = 1, title = title,
        begin = LocalDateTime.parse(start).atZone(zone).toInstant(),
        end = LocalDateTime.parse(end).atZone(zone).toInstant(),
        allDay = false, showsAsFree = false, declined = false, color = 0,
    )

    /** All-day as the provider stores it: UTC midnight, exclusive end date. */
    private fun allDay(first: String, endExclusive: String, title: String = "a") = EventInstance(
        instanceKey = title + first, eventId = 2, calendarId = 1, title = title,
        begin = LocalDate.parse(first).atStartOfDay().toInstant(ZoneOffset.UTC),
        end = LocalDate.parse(endExclusive).atStartOfDay().toInstant(ZoneOffset.UTC),
        allDay = true, showsAsFree = true, declined = false, color = 0,
    )

    @Test fun timedEventInsideDay() = assertTrue(DayWindow.isOnDay(timed("2026-11-27T09:00", "2026-11-27T10:30"), day, berlin))

    @Test fun timedEventOnOtherDay() = assertFalse(DayWindow.isOnDay(timed("2026-11-28T09:00", "2026-11-28T10:00"), day, berlin))

    @Test fun eventSpanningMidnightBelongsToBothDays() {
        val e = timed("2026-11-27T23:00", "2026-11-28T01:00")
        assertTrue(DayWindow.isOnDay(e, day, berlin))
        assertTrue(DayWindow.isOnDay(e, day.plusDays(1), berlin))
    }

    @Test fun eventEndingExactlyAtMidnightIsNotOnNextDay() =
        assertFalse(DayWindow.isOnDay(timed("2026-11-26T22:00", "2026-11-27T00:00"), day, berlin))

    @Test fun zeroLengthEventBelongsToItsStartDay() = assertTrue(DayWindow.isOnDay(timed("2026-11-27T00:00", "2026-11-27T00:00"), day, berlin))

    @Test fun allDayTodayIsIncludedInBerlin() = assertTrue(DayWindow.isOnDay(allDay("2026-11-27", "2026-11-28"), day, berlin))

    @Test fun yesterdaysAllDayDoesNotLeakIntoTodayEastOfUtc() =
        // ends at 2026-11-27T00:00Z = 01:00 Berlin; a naive local overlap check would include it
        assertFalse(DayWindow.isOnDay(allDay("2026-11-26", "2026-11-27"), day, berlin))

    @Test fun todaysAllDayIsNotLostWestOfUtc() =
        // starts at 2026-11-27T00:00Z = 19:00 the evening before in New York
        assertTrue(DayWindow.isOnDay(allDay("2026-11-27", "2026-11-28"), day, newYork))

    @Test fun multiDayAllDayCoversEveryDayExceptTheExclusiveEnd() {
        val e = allDay("2026-11-26", "2026-11-29")
        assertTrue(DayWindow.isOnDay(e, LocalDate.of(2026, 11, 26), berlin))
        assertTrue(DayWindow.isOnDay(e, LocalDate.of(2026, 11, 28), berlin))
        assertFalse(DayWindow.isOnDay(e, LocalDate.of(2026, 11, 29), berlin))
    }

    @Test fun dstSpringForwardDayHas23HoursAndKeepsLateEvents() {
        val dst = LocalDate.of(2026, 3, 29) // Europe/Berlin: 02:00 -> 03:00
        assertTrue(DayWindow.isOnDay(timed("2026-03-29T23:30", "2026-03-29T23:59"), dst, berlin))
        assertFalse(DayWindow.isOnDay(timed("2026-03-30T00:00", "2026-03-30T01:00"), dst, berlin))
    }

    @Test fun dstFallBackDayHas25Hours() {
        val dst = LocalDate.of(2026, 10, 25) // Europe/Berlin: 03:00 -> 02:00
        val (start, end) = DayWindow.queryRange(dst, berlin)
        assertEquals(24 + 25 + 24, java.time.Duration.between(start, end).toHours())
        assertTrue(DayWindow.isOnDay(timed("2026-10-25T23:00", "2026-10-25T23:30"), dst, berlin))
    }

    @Test fun forDaySortsAllDayFirstThenByStart() {
        val list = listOf(
            timed("2026-11-27T14:00", "2026-11-27T15:00", title = "late"),
            allDay("2026-11-27", "2026-11-28", title = "allday"),
            timed("2026-11-27T09:00", "2026-11-27T10:00", title = "early"),
            timed("2026-11-28T09:00", "2026-11-28T10:00", title = "tomorrow"),
        )
        assertEquals(listOf("allday", "early", "late"), DayWindow.forDay(list, day, berlin).map { it.title })
    }

    @Test fun blocksTimeRules() {
        assertTrue(timed("2026-11-27T09:00", "2026-11-27T10:00").blocksTime)
        assertFalse(timed("2026-11-27T09:00", "2026-11-27T10:00").copy(showsAsFree = true).blocksTime)
        assertFalse(timed("2026-11-27T09:00", "2026-11-27T10:00").copy(declined = true).blocksTime)
        assertFalse(allDay("2026-11-27", "2026-11-28").blocksTime)
    }

    @Test fun accountKinds() {
        assertEquals(AccountKind.GOOGLE, AccountKind.of("com.google"))
        assertEquals(AccountKind.EXCHANGE, AccountKind.of("com.google.android.gm.exchange"))
        assertEquals(AccountKind.LOCAL, AccountKind.of("LOCAL"))
        assertEquals(AccountKind.OTHER, AccountKind.of("org.dmfs.caldav.account"))
    }
}
