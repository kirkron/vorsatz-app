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
}
