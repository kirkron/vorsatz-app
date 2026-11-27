package de.kronhardt.vorsatz.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Which instances belong to a local calendar day (FR-PLN-3, §8.5 test list). Pure Kotlin, unit-tested.
 *
 * - Timed events belong to every local day they overlap: [begin, end) ∩ [00:00, next 00:00) in [zone].
 *   A zero-length event belongs to the day it starts in.
 * - All-day events are stored by the provider as UTC midnights with an exclusive end date; their date
 *   must be read in UTC, not in the local zone. Otherwise yesterday's all-day event leaks into today
 *   east of UTC (and today's is lost west of UTC).
 */
object DayWindow {

    /** The provider query range: one extra day on both sides so all-day/UTC edge cases are fetched. */
    fun queryRange(day: LocalDate, zone: ZoneId): Pair<Instant, Instant> =
        day.minusDays(1).atStartOfDay(zone).toInstant() to day.plusDays(2).atStartOfDay(zone).toInstant()

    fun isOnDay(instance: EventInstance, day: LocalDate, zone: ZoneId): Boolean {
        if (instance.allDay) {
            val first = instance.begin.atOffset(ZoneOffset.UTC).toLocalDate()
            val endExclusive = instance.end.atOffset(ZoneOffset.UTC).toLocalDate().let { if (it.isAfter(first)) it else first.plusDays(1) }
            return !day.isBefore(first) && day.isBefore(endExclusive)
        }
        val dayStart = day.atStartOfDay(zone).toInstant()
        val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant()
        if (instance.end == instance.begin) return !instance.begin.isBefore(dayStart) && instance.begin.isBefore(dayEnd)
        return instance.begin.isBefore(dayEnd) && instance.end.isAfter(dayStart)
    }

    /** Instances on [day], all-day first, then by start time, then by title. */
    fun forDay(instances: List<EventInstance>, day: LocalDate, zone: ZoneId): List<EventInstance> =
        instances.filter { isOnDay(it, day, zone) }
            .sortedWith(compareByDescending<EventInstance> { it.allDay }.thenBy { it.begin }.thenBy { it.title.orEmpty() })
}
