package de.kronhardt.vorsatz.monitor

import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.engine.EngineConfig
import de.kronhardt.vorsatz.engine.Interval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** D-122: the free-time prompt's timing and choice. */
class NudgeRulesTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.of(2026, 12, 11)
    private val c = EngineConfig(zone = zone)
    private fun at(hhmm: String, d: LocalDate = day): Instant = LocalDateTime.of(d, LocalTime.parse(hhmm)).atZone(zone).toInstant()
    private fun task(id: Long, est: Int?, startMin: Int? = null) =
        TaskEntity(id = id, title = "t$id", estimateMin = est, startMin = startMin, nudgeFree = true, createdAt = at("07:00"))

    @Test fun checksEveryHalfHourInsideTheWindow() {
        assertEquals(at("10:30"), NudgeRules.nextCheck(at("10:07"), zone, c))
        assertEquals(at("11:00"), NudgeRules.nextCheck(at("10:30"), zone, c))
        assertEquals(at("11:00"), NudgeRules.nextCheck(at("10:45"), zone, c))
    }

    @Test fun beforeAndAfterTheWindow() {
        assertEquals(at("08:00"), NudgeRules.nextCheck(at("06:10"), zone, c))
        assertEquals(at("08:00", day.plusDays(1)), NudgeRules.nextCheck(at("21:40"), zone, c))
    }

    @Test fun onlyWhenTheSlotStartsNow() {
        val t = listOf(task(1, 30))
        assertNull(NudgeRules.pick(t, Interval(at("11:00"), at("12:00")), day, emptySet(), c, now = at("10:30")))
        assertEquals(1L to 30, NudgeRules.pick(t, Interval(at("10:32"), at("12:00")), day, emptySet(), c, now = at("10:30"))
            ?.let { it.first.id to it.second })
    }

    @Test fun onlyWhatFitsAndIsNotPlannedYet() {
        val slot = Interval(at("10:30"), at("11:00"))
        val now = at("10:30")
        assertNull(NudgeRules.pick(listOf(task(1, 60)), slot, day, emptySet(), c, now))
        assertNull(NudgeRules.pick(listOf(task(1, 20)), slot, day, setOf(1L), c, now))
        // "just start for 10 min" makes a long task fit
        assertEquals(10, NudgeRules.pick(listOf(task(1, 60, startMin = 10)), slot, day, emptySet(), c, now)?.second)
    }
}
