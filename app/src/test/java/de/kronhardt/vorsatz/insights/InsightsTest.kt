package de.kronhardt.vorsatz.insights

import de.kronhardt.vorsatz.engine.Pace
import de.kronhardt.vorsatz.monitor.CheckInRules.Sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** D-115: the statistics screen shows what the rules use. */
class InsightsTest {
    @Test fun ratiosLandInTheirBins() {
        val s = listOf(Sample(30, 15), Sample(30, 27), Sample(30, 30), Sample(30, 40), Sample(30, 50), Sample(30, 90), Sample(0, 10))
        assertEquals(listOf(1, 1, 1, 1, 1, 1), InsightsRules.bins(s))
    }

    @Test fun paceViewUsesTheSameDaysAsTheRule() {
        val day = Pace.Day(600, 4, 4, 3.0, 120.0)
        val skipped = Pace.Day(600, 4, 1, 1.0, 30.0)         // under half answered: not used
        val v = InsightsRules.pace(true, List(5) { day } + skipped, 600)
        assertEquals(5, v.points.size)
        assertEquals(0.3, v.perHour!!, 1e-9)
        assertEquals(Pace.learn(List(5) { day } + skipped, 600), v.today)
        assertNull(InsightsRules.pace(true, List(4) { day }, null).perHour)
    }

    @Test fun marksAndChanges() {
        val m = InsightsRules.marks(listOf(Triple(0, 30, 30), Triple(0, 30, 30), Triple(1, 30, 30), Triple(0, 30, 40), Triple(2, 30, 45)))
        assertEquals(listOf(RecurringView.Mark.ON_TIME, RecurringView.Mark.LATE, RecurringView.Mark.LONGER, RecurringView.Mark.LATE_AND_LONGER), m)
        assertEquals(listOf(RecurringView.Change.Estimate(35, 45), RecurringView.Change.Lead(1)), InsightsRules.changes(45, 35, 3, 3, 1))
        assertEquals(emptyList<RecurringView.Change>(), InsightsRules.changes(30, null, 3, null, 0))
    }

    @Test fun doneByDayCountsEachCompletionOnce() {
        val d1 = java.time.LocalDate.of(2026, 12, 9); val d2 = d1.plusDays(1)
        val blocks = listOf(
            InsightsRules.BlockFact(1, d1, partly = false, minutes = 30.0),
            InsightsRules.BlockFact(2, d1, partly = true, minutes = 60.0),
        )
        val completions = listOf(
            InsightsRules.Completion(1, d1, 30.0),      // the Done block above already counted it
            InsightsRules.Completion(3, d1, 10.0),      // ticked off without a block
            InsightsRules.Completion(2, d2, 20.0),      // finished the next day
        )
        val m = InsightsRules.doneByDay(blocks, completions)
        assertEquals(DayGrid.Done(2.5, 70.0), m[d1])
        assertEquals(DayGrid.Done(1.0, 20.0), m[d2])
    }

    @Test fun levelsAreRelativeAndEmptyStaysEmpty() {
        assertEquals(0, InsightsRules.level(0.0, 4.0))
        assertEquals(1, InsightsRules.level(0.5, 4.0))
        assertEquals(2, InsightsRules.level(2.0, 4.0))
        assertEquals(4, InsightsRules.level(4.0, 4.0))
        assertEquals(0, InsightsRules.level(1.0, 0.0))
    }

    @Test fun marksShowUpToN() {
        val occ = List(10) { Triple(0, 30, 30) }
        assertEquals(8, InsightsRules.marks(occ, n = 8).size)
        assertEquals(4, InsightsRules.marks(occ).size)
    }
}
