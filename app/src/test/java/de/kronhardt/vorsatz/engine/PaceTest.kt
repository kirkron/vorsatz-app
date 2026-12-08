package de.kronhardt.vorsatz.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** D-114: the learned number of suggestions. */
class PaceTest {
    private fun days(n: Int, d: Pace.Day) = List(n) { d }
    private val typical = Pace.Day(freeMin = 600, planned = 4, answered = 4, done = 3.0, doneMin = 120.0)

    @Test fun tooFewDaysKeepsTheDefault() {
        assertNull(Pace.learn(days(Pace.MIN_DAYS - 1, typical), 600))
    }

    @Test fun sameFreeTimeGivesWhatWasDonePlusOne() {
        val r = Pace.learn(days(6, typical), 600)!!
        assertEquals(4, r.count)                     // 3 done + 1
        assertEquals(150L, r.budgetMin)              // 120 min × 1.25
        assertEquals(6, r.days)
    }

    @Test fun aBusierDayGetsFewer() {
        val r = Pace.learn(days(6, typical), 300)!!   // half the free time
        assertEquals(3, r.count)                     // 1.5 → 2, + 1
        assertEquals(75L, r.budgetMin)
    }

    @Test fun boundsHold() {
        assertEquals(Pace.MIN, Pace.learn(days(6, typical.copy(done = 0.0, doneMin = 0.0)), 600)!!.count)
        assertEquals(Pace.MAX, Pace.learn(days(6, typical.copy(planned = 12, answered = 12, done = 12.0)), 600)!!.count)
        assertEquals(Pace.MIN_BUDGET_MIN, Pace.learn(days(6, typical.copy(doneMin = 0.0)), 600)!!.budgetMin)
    }

    @Test fun unansweredBlocksGoLikeTheAnsweredOnes() {
        // 2 of 4 answered, both done: counts as 4 done
        val r = Pace.learn(days(6, typical.copy(answered = 2, done = 2.0, doneMin = 60.0)), 600)!!
        assertEquals(5, r.count)
        // days with fewer than half answered say nothing
        assertNull(Pace.learn(days(6, typical.copy(answered = 1, done = 1.0)), 600))
    }

    @Test fun usesTheMedianOfTheLastTwoWeeks() {
        val old = days(10, typical.copy(done = 8.0, planned = 8, answered = 8))
        val recent = days(14, typical.copy(done = 1.0, planned = 4, answered = 4))
        assertEquals(2, Pace.learn(old + recent, 600)!!.count)
    }

    @Test fun placementStopsAtTheBudgetButLetsShorterTasksIn() {
        val start = Instant.parse("2026-12-08T08:00:00Z")
        val slots = listOf(Interval(start, start.plusSeconds(10 * 3600)))
        fun cand(id: Long, min: Int) = Candidate(id, BlockKind.FULL, min, false, 100.0 - id, null)
        val r = Engine.place(listOf(cand(1, 60), cand(2, 60), cand(3, 30)), slots, LocalDate.of(2026, 12, 8), EngineConfig(), budgetMin = 100)
        assertEquals(listOf(1L, 3L), r.proposals.map { it.taskId })
    }
}
