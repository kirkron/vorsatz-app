package de.kronhardt.vorsatz.tasks

import de.kronhardt.vorsatz.tasks.Adaptation.Change
import de.kronhardt.vorsatz.tasks.Adaptation.OccurrenceFacts
import de.kronhardt.vorsatz.tasks.Adaptation.TaskFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptationTest {
    private val dogBowls = TaskFacts(Recurrence.AfterCompletion(3), estimateMin = 15, leadDays = 0, baselineEstimateMin = 15, baselineIntervalDays = 3)
    private fun occ(late: Int, planned: Int? = 15, actual: Int? = null) = OccurrenceFacts(late, planned, actual)

    @Test fun needsThreeOccurrences() =
        assertFalse(Adaptation.evaluate(dogBowls, listOf(occ(2), occ(2))).adapted)

    /** Same scenario as the prototype's seeded dog-bowls history (FR-TSK-9). */
    @Test fun prototypeScenarioRaisesEstimateAndLead() {
        val r = Adaptation.evaluate(dogBowls, listOf(occ(2, actual = 15), occ(1, actual = 25), occ(2, actual = 20), occ(0)))
        assertEquals(listOf(Change.EstimateRaised(15, 20), Change.LeadRaised(1)), r.changes)
        assertEquals(20, r.updated.estimateMin)
        assertEquals(1, r.updated.leadDays)
    }

    @Test fun estimateCappedAtTwiceBaseline() {
        val t = dogBowls.copy(estimateMin = 28, baselineEstimateMin = 15)
        val r = Adaptation.evaluate(t, listOf(occ(0, 28, 60), occ(0, 28, 60), occ(0, 28, 60)))
        assertEquals(30, r.updated.estimateMin)
    }

    @Test fun noRaiseWithoutActualMinutes() =
        assertTrue(Adaptation.evaluate(dogBowls, listOf(occ(0), occ(0), occ(0))).changes.none { it is Change.EstimateRaised })

    @Test fun leadCappedAtIntervalMinusOneThenIntervalGrows() {
        val atMaxLead = dogBowls.copy(leadDays = 2)  // 3-day interval -> max lead 2
        val r = Adaptation.evaluate(atMaxLead, listOf(occ(1), occ(2), occ(1)))
        assertEquals(listOf(Change.IntervalRaised(4)), r.changes)
        assertEquals(Recurrence.AfterCompletion(4), r.updated.recurrence)
    }

    @Test fun intervalCappedAtTwiceBaseline() {
        val t = dogBowls.copy(recurrence = Recurrence.AfterCompletion(6), leadDays = 5, baselineIntervalDays = 3)
        assertFalse(Adaptation.evaluate(t, listOf(occ(1), occ(1), occ(1))).adapted)
    }

    @Test fun fixedScheduleNeverChangesInterval() {
        val t = TaskFacts(Recurrence.Fixed(FixedRule.Daily), 10, leadDays = 6, baselineEstimateMin = 10, baselineIntervalDays = null)
        assertFalse(Adaptation.evaluate(t, listOf(occ(1), occ(1), occ(1))).adapted)
    }

    @Test fun onTimeStreakLowersLead() {
        val r = Adaptation.evaluate(dogBowls.copy(leadDays = 2), listOf(occ(0), occ(0), occ(0), occ(0)))
        assertEquals(listOf(Change.LeadLowered(1)), r.changes)
    }

    @Test fun onTimeStreakNeedsFour() =
        assertFalse(Adaptation.evaluate(dogBowls.copy(leadDays = 2), listOf(occ(0), occ(0), occ(0))).adapted)

    @Test fun twoOfFourLateIsNotEnough() =
        assertFalse(Adaptation.evaluate(dogBowls, listOf(occ(1), occ(0), occ(1), occ(0))).adapted)

    @Test fun ceil5() {
        assertEquals(20, Adaptation.ceil5(18.75)); assertEquals(20, Adaptation.ceil5(20.0)); assertEquals(5, Adaptation.ceil5(0.1))
    }
}
