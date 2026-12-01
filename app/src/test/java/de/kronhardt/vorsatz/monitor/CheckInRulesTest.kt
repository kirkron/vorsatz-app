package de.kronhardt.vorsatz.monitor

import de.kronhardt.vorsatz.data.BlockOutcome.DONE
import de.kronhardt.vorsatz.data.BlockOutcome.NONE
import de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE
import de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL
import de.kronhardt.vorsatz.monitor.CheckInRules.Sample
import de.kronhardt.vorsatz.monitor.TaskEffect.BREAKDOWN
import de.kronhardt.vorsatz.monitor.TaskEffect.CARRY_OVER
import de.kronhardt.vorsatz.monitor.TaskEffect.COMPLETE
import de.kronhardt.vorsatz.monitor.TaskEffect.REOPEN
import de.kronhardt.vorsatz.monitor.TaskEffect.UNCARRY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M7: check-in effects (FR-MON-2, FR-TSK-3, changeable answers FR-PLN-2) and calibration (FR-MON-3). */
class CheckInRulesTest {

    @Test fun firstAnswers() {
        assertEquals(listOf(COMPLETE), CheckInRules.effects(NONE, DONE, planning = false))
        assertEquals(listOf(CARRY_OVER), CheckInRules.effects(NONE, PARTIAL, false))
        assertEquals(listOf(CARRY_OVER), CheckInRules.effects(NONE, NOT_DONE, false))
        assertEquals(listOf(BREAKDOWN), CheckInRules.effects(NONE, DONE, planning = true))
    }

    @Test fun changedAnswersRevertTheOldEffect() {
        assertEquals(listOf(REOPEN, CARRY_OVER), CheckInRules.effects(DONE, NOT_DONE, false))
        assertEquals(listOf(UNCARRY, COMPLETE), CheckInRules.effects(PARTIAL, DONE, false))
        assertEquals(emptyList<TaskEffect>(), CheckInRules.effects(PARTIAL, NOT_DONE, false))   // still carried over once
        assertEquals(emptyList<TaskEffect>(), CheckInRules.effects(DONE, DONE, false))
        // a planning block's Done doesn't complete the task, so there's nothing to reopen
        assertEquals(listOf(CARRY_OVER), CheckInRules.effects(DONE, NOT_DONE, planning = true))
    }

    @Test fun calibrationNeedsTenSamples() {
        assertNull(CheckInRules.ratio(List(9) { Sample(30, 40) }))
        assertEquals(40.0 / 30, CheckInRules.ratio(List(10) { Sample(30, 40) })!!, 1e-9)
    }

    @Test fun calibrationIsTheMedianRatio() {
        val s = listOf(Sample(30, 30), Sample(30, 45), Sample(60, 60), Sample(10, 20), Sample(30, 36)) +
            List(5) { Sample(20, 30) } + Sample(0, 30)                       // a zero estimate is ignored
        assertEquals(1.5, CheckInRules.ratio(s)!!, 1e-9)
        assertEquals(30 to 45, CheckInRules.example(1.5))
    }

    @Test fun offeredOnlyWhenItMattersAndNotNagging() {
        assertFalse(CheckInRules.shouldOffer(null, 1.0, 5, null))
        assertFalse(CheckInRules.shouldOffer(1.05, 1.0, 12, null))           // within 10 %
        assertTrue(CheckInRules.shouldOffer(1.3, 1.0, 12, null))
        assertFalse(CheckInRules.shouldOffer(1.3, 1.0, 15, declinedAtSamples = 12))
        assertTrue(CheckInRules.shouldOffer(1.3, 1.0, 22, declinedAtSamples = 12))
        assertFalse(CheckInRules.shouldOffer(1.3, 1.3, 30, null))            // already applied
    }

    // D-96: "compared to the plan?" as approximate minutes, and back
    @Test fun timingAnswers() {
        assertEquals(45, Timing.SHORTER.minutes(60))
        assertEquals(60, Timing.AS_PLANNED.minutes(60))
        assertEquals(90, Timing.LONGER.minutes(60))
        assertEquals(5, Timing.SHORTER.minutes(5))
        for (t in Timing.entries) assertEquals(t, Timing.of(60, t.minutes(60)))
        assertNull(Timing.of(60, null))
        assertEquals(Timing.LONGER, Timing.of(30, 40))                    // exact minutes from older versions
    }
}
