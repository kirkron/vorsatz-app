package de.kronhardt.vorsatz.engine

import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.data.RecurrenceKind
import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.data.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** §8.5 test list (M3 exit criterion) + parity with the prototype's seeded day. */
class EngineTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.of(2026, 11, 27)
    private val c = EngineConfig()

    private fun at(d: LocalDate, hhmm: String): Instant = LocalDateTime.of(d, LocalTime.parse(hhmm)).atZone(zone).toInstant()
    private fun at(hhmm: String) = at(day, hhmm)
    private fun hm(i: Instant) = i.atZone(zone).toLocalTime().toString()
    private var eid = 0L
    private fun ev(from: Instant, to: Instant, free: Boolean = false, declined: Boolean = false, allDay: Boolean = false) =
        EventInstance("e${++eid}", eid, 1, "e$eid", from, to, allDay, free, declined, 0)
    private fun ev(from: String, to: String, free: Boolean = false) = ev(at(from), at(to), free)
    private fun task(id: Long, title: String, est: Int? = null, deadlineIn: Long? = null, plan: Boolean = false, ageDays: Long = 0,
                     recurringDueIn: Long? = null, lead: Int = 0, status: TaskStatus = TaskStatus.OPEN, parentId: Long? = null, rejected: Int = 0) =
        TaskEntity(
            id = id, title = title, estimateMin = est, needsPlanning = plan, deadline = deadlineIn?.let { day.plusDays(it) },
            recurrenceKind = if (recurringDueIn != null) RecurrenceKind.AFTER_COMPLETION else RecurrenceKind.NONE,
            intervalDays = recurringDueIn?.let { 3 }, nextDueDate = recurringDueIn?.let { day.plusDays(it) }, leadDays = lead,
            status = status, parentId = parentId, rejectedCount = rejected,
            createdAt = day.minusDays(ageDays).atStartOfDay().toInstant(ZoneOffset.UTC),
        )

    // ---------- parity with the prototype (prototype/index.html seed, session at 07:00) ----------
    @Test fun prototypeSeedDayGivesSameFourSuggestions() {
        val events = listOf(
            ev(at("00:00"), at(day.plusDays(1), "00:00"), allDay = true),        // paper bin collection (all-day)
            ev("09:00", "10:30"), ev("12:00", "12:45"),
            ev("13:00", "14:00", free = true),                                      // office hours shown as free
            ev("14:00", "15:00"), ev("18:30", "19:30"),
        )
        val tasks = listOf(
            task(1, "Clean the dog bowls", est = 15, recurringDueIn = 0, ageDays = 6),
            task(2, "Write seminar feedback", est = 60, deadlineIn = 3, ageDays = 4),
            task(3, "Tax return 2025", plan = true, deadlineIn = 20, ageDays = 12),
            task(4, "Reply to landlord", est = 15, ageDays = 4),
            task(5, "Order printer ink", est = 5, ageDays = 2),
            task(6, "Prepare lecture slides", plan = true, deadlineIn = 18, ageDays = 3),
            task(7, "Water the plants", est = 10, recurringDueIn = 2, ageDays = 1),
        )
        val p = Engine.suggest(day, zone, at("07:00"), events, tasks, scheduledTaskIds = emptySet())
        assertEquals(
            listOf("1@08:00-08:15", "2@10:35-11:35", "3@12:50-13:20", "6@15:05-15:35"),
            p.proposals.map { "${it.taskId}@${hm(it.interval.start)}-${hm(it.interval.end)}" },
        )
        assertEquals(BlockKind.PLAN, p.proposals[2].kind)
    }

    // ---------- §8.5 test list ----------
    @Test fun emptyCalendarIsOneSlotFromNowRoundedUp() {
        val w = Engine.window(day, zone, at("09:02"), c)!!
        assertEquals("09:05", hm(w.start))
        assertEquals(listOf("09:05-22:00"), Engine.freeSlots(emptyList(), w, c).map { "${hm(it.start)}-${hm(it.end)}" })
    }

    @Test fun sessionAfterMidnightStartsAtDayStart() =
        assertEquals("08:00", hm(Engine.window(day, zone, at("00:30"), c)!!.start))

    @Test fun eveningPlanningOfTomorrowGetsFullWindow() {
        val w = Engine.window(day.plusDays(1), zone, at("20:30"), c)!!
        assertEquals(at(day.plusDays(1), "08:00"), w.start)
        assertEquals(at(day.plusDays(1), "22:00"), w.end)
    }

    @Test fun noWindowLeftLateInTheEvening() = assertNull(Engine.window(day, zone, at("21:58"), c))

    @Test fun allDayFreeAndDeclinedDoNotBlock() {
        val w = Engine.window(day, zone, at("07:00"), c)!!
        val busy = Engine.busy(listOf(
            ev(at("00:00"), at(day.plusDays(1), "00:00"), allDay = true),
            ev("10:00", "11:00", free = true),
            ev(at("12:00"), at("13:00"), declined = true),
        ), w)
        assertTrue(busy.isEmpty())
    }

    @Test fun overlappingEventsMergeWithBuffer() {
        val w = Engine.window(day, zone, at("07:00"), c)!!
        val slots = Engine.freeSlots(Engine.busy(listOf(ev("09:00", "10:00"), ev("09:30", "11:00"), ev("11:05", "12:00")), w), w, c)
        // 11:00 + 5 buffer and 11:05 - 5 buffer touch -> one busy block 08:55..12:05
        assertEquals(listOf("08:00-08:55", "12:05-22:00"), slots.map { "${hm(it.start)}-${hm(it.end)}" })
    }

    @Test fun eventSpanningMidnightBlocksTheMorning() {
        val w = Engine.window(day, zone, at("07:00"), c)!!
        val slots = Engine.freeSlots(Engine.busy(listOf(ev(at(day.minusDays(1), "23:00"), at("09:00"))), w), w, c)
        assertEquals("09:05", hm(slots.first().start))
    }

    @Test fun gapsShorterThanMinSlotAreDropped() {
        val w = Engine.window(day, zone, at("07:00"), c)!!
        // 10:00-10:20 gap minus 2x5 buffer = 10 min < 15
        val slots = Engine.freeSlots(Engine.busy(listOf(ev("08:00", "10:00"), ev("10:20", "22:00")), w), w, c)
        assertTrue(slots.isEmpty())
    }

    @Test fun fullyBookedDayReportsUrgentTasksAsNotFitting() {
        val tasks = listOf(task(1, "urgent", est = 30, deadlineIn = 1), task(2, "later", est = 30, deadlineIn = 10))
        val p = Engine.suggest(day, zone, at("07:00"), listOf(ev("07:00", "23:00")), tasks, emptySet())
        assertTrue(p.proposals.isEmpty())
        // urgent first; D-94: on a fully booked day every task is reported, not only those with a near deadline
        assertEquals(listOf(1L, 2L), p.doesntFit.map { it.taskId })
    }

    @Test fun dstSpringForwardDayHasOneHourLess() {
        val dst = LocalDate.of(2026, 3, 29)                            // 02:00 -> 03:00 in Europe/Berlin
        val cfg = c.copy(dayStart = LocalTime.of(1, 0))
        val w = Engine.window(dst, zone, at(dst, "00:00"), cfg)!!
        assertEquals((21 - 1) * 60L, w.minutes)                        // 01:00–22:00 local = 20 h on this day
    }

    @Test fun dstFallBackDayHasOneHourMore() {
        val dst = LocalDate.of(2026, 10, 25)                           // 03:00 -> 02:00
        val cfg = c.copy(dayStart = LocalTime.of(1, 0))
        assertEquals((21 + 1) * 60L, Engine.window(dst, zone, at(dst, "00:00"), cfg)!!.minutes)
    }

    @Test fun dayEndAfterMidnight() {
        val cfg = c.copy(dayEnd = LocalTime.of(1, 0))
        assertEquals(at(day.plusDays(1), "01:00"), Engine.window(day, zone, at("07:00"), cfg)!!.end)
    }

    // ---------- candidates ----------
    @Test fun candidateRules() {
        val tasks = listOf(
            task(1, "scheduled today", est = 15),
            task(2, "parent", plan = true), task(3, "part", est = 20, parentId = 2),
            task(4, "recurring not due", est = 10, recurringDueIn = 2),
            task(5, "recurring due via lead", est = 10, recurringDueIn = 1, lead = 1),
            task(6, "done", est = 10, status = TaskStatus.DONE),
            task(7, "set aside", est = 10),
        )
        val ids = Engine.candidates(tasks, day, scheduledTaskIds = setOf(1), exclude = setOf(7), c).map { it.taskId }.toSet()
        assertEquals(setOf(3L, 5L), ids)
    }

    @Test fun durations() {
        val cands = Engine.candidates(listOf(task(1, "plan", plan = true), task(2, "no est"), task(3, "17 min", est = 17)), day, emptySet(), emptySet(), c)
        val byId = cands.associateBy { it.taskId }
        assertEquals(30, byId.getValue(1).durationMin); assertEquals(BlockKind.PLAN, byId.getValue(1).kind)
        assertEquals(30, byId.getValue(2).durationMin); assertTrue(byId.getValue(2).noEstimate)
        assertEquals(20, byId.getValue(3).durationMin)                  // rounded up to 5
        val calibrated = Engine.candidates(listOf(task(3, "17 min", est = 17)), day, emptySet(), emptySet(), c.copy(calibration = 1.3))
        assertEquals(25, calibrated.single().durationMin)               // 22.1 -> 25
    }

    /** D-122: "Not today" means today; it no longer lowers the rank. */
    @Test fun rejectionsDontLowerTheRank() {
        val cands = Engine.candidates(listOf(task(1, "a", est = 10, ageDays = 10, rejected = 5), task(2, "b", est = 10, ageDays = 9)), day, emptySet(), emptySet(), c)
        assertEquals(listOf(1L, 2L), cands.map { it.taskId })
    }

    /** D-122: "just start" plans only the first minutes. */
    @Test fun startMinReplacesTheEstimate() {
        val t = task(1, "a", est = 90).copy(startMin = 10)
        assertEquals(10, Engine.candidates(listOf(t), day, emptySet(), emptySet(), c.copy(calibration = 1.3)).single().durationMin)
    }

    @Test fun suggestionsReserveTheirCardFootprint() {
        val p = Engine.suggest(day, zone, at("07:00"), emptyList(),
            listOf(task(1, "a", est = 10, deadlineIn = 1), task(2, "b", est = 10, deadlineIn = 2)), emptySet())
        val (a, b) = p.proposals
        assertEquals("08:00", hm(a.interval.start)); assertEquals("08:10", hm(a.interval.end))
        assertEquals("08:45", hm(b.interval.start))                     // 08:00 + 40 footprint + 5 buffer
    }

    @Test fun limitOfFourSuggestions() =
        assertEquals(4, Engine.suggest(day, zone, at("07:00"), emptyList(), (1L..10L).map { task(it, "t$it", est = 15) }, emptySet()).proposals.size)

    @Test fun taskCreatedJustAfterMidnightIsNotADayOld() {
        // 00:30 in Berlin is 23:30 UTC of the previous day: the age must use the user's zone (bug found in review)
        val justNow = task(1, "new", est = 15).copy(createdAt = at("00:30"))
        val yesterday = task(2, "old", est = 15).copy(createdAt = at(day.minusDays(1), "12:00"))
        val cfg = c.copy(zone = zone)
        assertEquals(0.0, Engine.score(justNow, day, cfg)!!, 1e-9)
        assertEquals(0.5, Engine.score(yesterday, day, cfg)!!, 1e-9)
    }

    // D-103: a full day window doesn't hide what's due: it goes into the rest of the day (evening first)
    @Test fun dueTaskOnAFullDayGoesAfterTheWindow() {
        val tasks = listOf(task(1, "shower", est = 20, recurringDueIn = 0), task(2, "someday", est = 20))
        val busy = Engine.busy(listOf(ev("07:00", "22:00")), Interval(at("07:00"), at(day.plusDays(1), "00:00")))
        val w = Engine.window(day, zone, at("07:00"), c)!!
        val whole = Interval(at("07:00"), at(day.plusDays(1), "00:00"))
        val over = Engine.outside(Engine.freeSlots(busy, whole, c), w, c)
        val p = Engine.place(Engine.candidates(tasks, day, emptySet(), emptySet(), c), Engine.freeSlots(busy, w, c), day, c, overflow = over)
        assertEquals(listOf(1L), p.proposals.map { it.taskId })
        assertEquals("22:05", hm(p.proposals.single().interval.start))
    }

    @Test fun overflowPutsTheEveningBeforeTheEarlyMorning() {
        val w = Interval(at("08:00"), at("22:00"))
        val over = Engine.outside(listOf(Interval(at("06:00"), at("09:00")), Interval(at("21:00"), at("23:00"))), w, c)
        assertEquals(listOf("22:00", "06:00"), over.map { hm(it.start) })
    }

    @Test fun recurringDueCountsAsDue() {
        assertTrue(Engine.isDue(task(1, "x", recurringDueIn = 0), day, c))
        assertTrue(!Engine.isDue(task(2, "y", recurringDueIn = 2), day, c))
        assertTrue(Engine.isDue(task(3, "z", deadlineIn = 2), day, c))
    }

    // D-107: a habit done again and again without a block yields to other tasks, up to a cap
    @Test fun unplannedCompletionsLowerTheScore() {
        val base = task(1, "shower", est = 20, recurringDueIn = 0)
        val s0 = Engine.score(base, day, c)!!
        assertEquals(s0 - 20.0, Engine.score(base.copy(unplannedStreak = 2), day, c)!!, 0.001)
        assertEquals(s0 - 30.0, Engine.score(base.copy(unplannedStreak = 9), day, c)!!, 0.001)
    }

    // D-108: a partly done task is planned with what is left, not its whole estimate
    @Test fun partlyDoneIsPlannedWithWhatIsLeft() {
        val t = task(1, "report", est = 120).copy(leftMin = 30)
        val cand = Engine.candidates(listOf(t), day, emptySet(), emptySet(), c).single()
        assertEquals(30, cand.durationMin)
    }

    // ---------- D-125 .. D-127 ----------
    @Test fun recurringTaskIgnoresItsOldDeadline() {
        val t = task(1, "dishes", est = 15, recurringDueIn = 2, deadlineIn = -20)
        assertNull(Engine.score(t, day, c))                       // not due yet: the stale deadline doesn't make it a candidate
        assertTrue(!Engine.isDue(t, day, c))
    }

    @Test fun recurringOverduePointsAreCapped() {
        val s5 = Engine.score(task(1, "a", est = 15, recurringDueIn = -5), day, c)!!
        val s30 = Engine.score(task(2, "b", est = 15, recurringDueIn = -30), day, c)!!
        assertEquals(s5, s30, 0.001)
        assertEquals(100.0, s5, 0.001)                            // 50 due + 5 × 10, capped
    }

    @Test fun deadlinePressureFollowsFreeTime() {
        val t = task(1, "report", est = 60, deadlineIn = 3)
        val roomy = Engine.score(t, day, c)!!
        val full = Engine.score(t, day, c.copy(freeByDay = (0L..2L).associate { day.plusDays(it) to 30L }))!!
        assertEquals(20.0 + 60.0 / 3 / 2, roomy, 0.001)           // no calendar data: same as the old rule
        assertEquals(90.0, full, 0.001)                           // 60 min of work in 90 free minutes: capped
    }

    @Test fun recentlyAddedShortDeadlineGetsBonusThatFades() {
        val now = at("08:00")
        val fresh = task(1, "fresh", est = 15, deadlineIn = 1).copy(createdAt = now.minusSeconds(3600))
        val older = fresh.copy(id = 2, createdAt = now.minusSeconds(3 * 86400))
        val far = fresh.copy(id = 3, deadline = day.plusDays(5))
        val cn = c.copy(now = now)
        val bonus = Engine.score(fresh, day, cn)!! - Engine.score(fresh, day, c)!!
        assertTrue(bonus > 55 && bonus <= 60)
        assertEquals(Engine.score(older, day, c)!!, Engine.score(older, day, cn)!!, 0.001)
        assertEquals(Engine.score(far, day, c)!!, Engine.score(far, day, cn)!!, 0.001)
    }

    @Test fun focusedTaskComesFirst() {
        val tasks = listOf(task(1, "overdue chore", est = 15, recurringDueIn = -9), task(2, "small", est = 10))
        val cands = Engine.candidates(tasks, day, emptySet(), emptySet(), c.copy(focusTaskId = 2))
        assertEquals(2L, cands.first().taskId)
    }
}
