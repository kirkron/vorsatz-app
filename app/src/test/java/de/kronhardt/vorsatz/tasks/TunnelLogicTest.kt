package de.kronhardt.vorsatz.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TunnelLogicTest {
    private fun walk(vararg answers: (TaskDraft) -> TaskDraft): TunnelState =
        answers.fold(TunnelState()) { s, f -> TunnelLogic.answer(s, f(s.draft)) }

    @Test fun fullPathForAClearRecurringTaskWithDeadline() {
        val s = walk(
            { it.copy(title = "Clean the oven") },
            { it.copy(needsPlanning = false) },
            { it.copy(estimateMin = 45) },
            { it.copy(deadline = LocalDate.of(2026, 11, 28)) },
            { it },                                   // TIME: any time that day
            { it.copy(repeat = RepeatKind.AFTER) },
            { it.copy(afterDays = 4) },
            { it.copy(firstStep = "Take out the racks") },
            { it },                                   // NOTES skipped
        )
        assertEquals(Step.SUMMARY, s.step)
        assertTrue(TunnelLogic.canSave(s))
    }

    @Test fun needsPlanningSkipsEstimate() {
        val s = walk({ it.copy(title = "Tax return") }, { it.copy(needsPlanning = true) })
        assertEquals(Step.DEADLINE, s.step)
    }

    @Test fun noDeadlineSkipsTime() {
        val s = walk({ it.copy(title = "x") }, { it.copy(needsPlanning = true) }, { it.copy(deadline = null) })
        assertEquals(Step.REPEAT, s.step)
    }

    @Test fun progressCountsQuestionStepsOnly() {
        val s = walk({ it.copy(title = "x") })
        // title, plan, deadline, repeat, notes = 5 (no first step, D-67); the estimate step only exists once "clear" is answered
        assertEquals(2 to 5, TunnelLogic.progress(s))
        val clear = TunnelLogic.answer(s, s.draft.copy(needsPlanning = false))
        assertEquals(3 to 6, TunnelLogic.progress(clear))
    }

    @Test fun cannotSwipeForwardOverUnansweredStep() {
        val s = walk({ it.copy(title = "x") })
        assertEquals(Step.PLAN, s.step)
        assertFalse(TunnelLogic.canSwipeForward(s))
        assertNull(TunnelLogic.swipeForward(s))
    }

    @Test fun swipeForwardOnTitleCommitsIt() {
        val s = TunnelState(draft = TaskDraft(title = "  Desk tidy "))
        val n = TunnelLogic.swipeForward(s)!!
        assertEquals(Step.PLAN, n.step)
        assertEquals("Desk tidy", n.draft.title)
    }

    @Test fun backFromFirstStepLeaves() = assertNull(TunnelLogic.back(TunnelState()))

    @Test fun backThenForwardKeepsAnswers() {
        val s = walk({ it.copy(title = "x") }, { it.copy(needsPlanning = false) })
        val b = TunnelLogic.back(s)!!
        assertEquals(Step.PLAN, b.step)
        assertEquals(Step.ESTIMATE, TunnelLogic.swipeForward(b)!!.step)
    }

    @Test fun summaryJumpReturnsToSummaryAndAsksSubStepFirst() {
        val summary = TunnelLogic.forEdit(7, TaskDraft(title = "x", needsPlanning = true, repeat = RepeatKind.NONE))
        val atRepeat = TunnelLogic.jumpTo(summary, Step.REPEAT)
        val afterRepeat = TunnelLogic.answer(atRepeat, atRepeat.draft.copy(repeat = RepeatKind.FIXED))
        assertEquals(Step.FIXED, afterRepeat.step)
        val back = TunnelLogic.answer(afterRepeat, afterRepeat.draft.copy(fixedRule = FixedRule.Daily))
        assertEquals(Step.SUMMARY, back.step)
    }

    @Test fun switchingToClearFromSummaryAsksEstimateIfNeverAnswered() {
        val s = walk({ it.copy(title = "x") }, { it.copy(needsPlanning = true) }, { it }, { it.copy(repeat = RepeatKind.NONE) }, { it }, { it })
        assertEquals(Step.SUMMARY, s.step)
        val toSummary = s.copy(toSummary = true)
        val atPlan = TunnelLogic.jumpTo(toSummary, Step.PLAN)
        assertEquals(Step.ESTIMATE, TunnelLogic.answer(atPlan, atPlan.draft.copy(needsPlanning = false)).step)
    }

    @Test fun cannotSaveWithoutTitle() =
        assertFalse(TunnelLogic.canSave(TunnelState(draft = TaskDraft(needsPlanning = true), step = Step.SUMMARY)))

    // D-102: Back while editing returns to the summary, and from the summary leaves the editor
    @Test fun backFromEditSummaryLeaves() =
        assertNull(TunnelLogic.back(TunnelLogic.forEdit(7, TaskDraft(title = "x", needsPlanning = true, repeat = RepeatKind.NONE))))

    @Test fun backFromAStepOpenedInTheSummaryReturnsToIt() {
        val summary = TunnelLogic.forEdit(7, TaskDraft(title = "x", needsPlanning = false, estimateMin = 30, repeat = RepeatKind.NONE))
        assertEquals(Step.SUMMARY, TunnelLogic.back(TunnelLogic.jumpTo(summary, Step.DEADLINE))!!.step)
        assertEquals(Step.SUMMARY, TunnelLogic.back(TunnelLogic.jumpTo(summary, Step.NOTES))!!.step)
    }

    @Test fun backFromAScheduleWithoutRuleGoesToRepeat() {
        val summary = TunnelLogic.forEdit(7, TaskDraft(title = "x", needsPlanning = true, repeat = RepeatKind.NONE))
        val atFixed = TunnelLogic.answer(TunnelLogic.jumpTo(summary, Step.REPEAT), summary.draft.copy(repeat = RepeatKind.FIXED))
        assertEquals(Step.FIXED, atFixed.step)
        assertEquals(Step.REPEAT, TunnelLogic.back(atFixed)!!.step)
    }

    @Test fun backFromANewTasksSummaryStillGoesToTheLastQuestion() {
        val s = walk({ it.copy(title = "x") }, { it.copy(needsPlanning = true) }, { it.copy(deadline = null) }, { it.copy(repeat = RepeatKind.NONE) }, { it })
        assertEquals(Step.SUMMARY, s.step)
        assertEquals(Step.NOTES, TunnelLogic.back(s)!!.step)
    }
}
