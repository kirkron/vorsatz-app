package de.kronhardt.vorsatz.tasks

import java.time.LocalDate
import java.time.LocalTime

/** The steps of the task tunnel (FR-TSK-7, D-26/D-38). One question per screen. */
enum class Step { TITLE, PLAN, ESTIMATE, DEADLINE, TIME, REPEAT, FIXED, AFTER, FIRST, NOTES, SUMMARY }

enum class RepeatKind { NONE, FIXED, AFTER }

/** Everything entered so far. `null` = not answered yet (answering "no"/"not sure" is an explicit value). */
data class TaskDraft(
    val title: String = "",
    val needsPlanning: Boolean? = null,
    val estimateMin: Int? = null,               // null + ESTIMATE answered = "not sure"
    val deadline: LocalDate? = null,            // null + DEADLINE answered = "no deadline"
    val deadlineTime: LocalTime? = null,        // null + TIME answered = "any time that day"
    val repeat: RepeatKind? = null,
    val fixedRule: FixedRule? = null,
    val afterDays: Int = 3,
    val firstStep: String = "",
    val notes: String = "",
    val prepForEventId: Long? = null,
    /** Images attached to the task (D-52), as files in the app's attachment store. */
    val attachments: List<DraftAttachment> = emptyList(),
)

data class DraftAttachment(val fileName: String, val mimeType: String)

data class TunnelState(
    val draft: TaskDraft = TaskDraft(),
    val step: Step = Step.TITLE,
    val answered: Set<Step> = emptySet(),
    /** After visiting the summary (or when editing), answering a step returns to the summary. */
    val toSummary: Boolean = false,
    val editId: Long? = null,
)

/** Pure navigation rules of the tunnel, unit-tested (FR-TSK-7, FR-UI-8). */
object TunnelLogic {

    fun steps(d: TaskDraft): List<Step> = buildList {
        add(Step.TITLE); add(Step.PLAN)
        if (d.needsPlanning == false) add(Step.ESTIMATE)
        add(Step.DEADLINE)
        if (d.deadline != null) add(Step.TIME)
        add(Step.REPEAT)
        when (d.repeat) { RepeatKind.FIXED -> add(Step.FIXED); RepeatKind.AFTER -> add(Step.AFTER); else -> {} }
        // D-67: the first-tiny-step question was dropped (it stayed empty in practice); notes remain
        add(Step.NOTES); add(Step.SUMMARY)
    }

    /** "3 / 7" style progress: index of the current step and number of question steps (excl. summary). */
    fun progress(s: TunnelState): Pair<Int, Int> {
        val list = steps(s.draft)
        return (list.indexOf(s.step) + 1).coerceAtLeast(1) to (list.size - 1)
    }

    /** Record an answer for the current step (already applied to [newDraft]) and move on. */
    fun answer(s: TunnelState, newDraft: TaskDraft): TunnelState {
        val answered = s.answered + s.step
        val list = steps(newDraft)
        val next = if (s.toSummary) followUp(s.step, newDraft, answered) ?: Step.SUMMARY
                   else list.getOrElse(list.indexOf(s.step) + 1) { Step.SUMMARY }
        return s.copy(draft = newDraft, answered = answered, step = next)
    }

    /** When returning to the summary, a changed answer may need its sub-step first. */
    private fun followUp(step: Step, d: TaskDraft, answered: Set<Step>): Step? = when (step) {
        Step.PLAN -> Step.ESTIMATE.takeIf { d.needsPlanning == false && Step.ESTIMATE !in answered }
        Step.DEADLINE -> Step.TIME.takeIf { d.deadline != null }
        Step.REPEAT -> when (d.repeat) { RepeatKind.FIXED -> Step.FIXED; RepeatKind.AFTER -> Step.AFTER; else -> null }
        else -> null
    }

    /**
     * Back: previous step, or null = leave the tunnel (FR-UI-8: swipe right always works). D-102: a step opened from
     * the summary returns to the summary (a schedule without its rule goes back to the repeat question first), and an
     * edited task's summary is where it started, so Back leaves instead of walking into the questions.
     */
    fun back(s: TunnelState): TunnelState? {
        if (s.editId != null && s.step == Step.SUMMARY) return null
        if (s.toSummary && s.step != Step.SUMMARY) {
            val ruleMissing = s.step == Step.FIXED && s.draft.fixedRule == null
            return s.copy(step = if (ruleMissing) Step.REPEAT else Step.SUMMARY)
        }
        val list = steps(s.draft)
        val i = list.indexOf(s.step)
        return if (i <= 0) null else s.copy(step = list[i - 1])
    }

    /** Swipe forward only on an already answered step (or a non-blank title) — FR-UI-8. */
    fun canSwipeForward(s: TunnelState): Boolean = when (s.step) {
        Step.SUMMARY -> false
        Step.TITLE -> s.draft.title.isNotBlank()
        else -> s.step in s.answered
    }

    fun swipeForward(s: TunnelState): TunnelState? {
        if (!canSwipeForward(s)) return null
        if (s.step == Step.TITLE && Step.TITLE !in s.answered) return answer(s, s.draft.copy(title = s.draft.title.trim()))
        val list = steps(s.draft)
        return s.copy(step = list.getOrElse(list.indexOf(s.step) + 1) { Step.SUMMARY })
    }

    fun jumpTo(s: TunnelState, step: Step): TunnelState = s.copy(step = step, toSummary = true)

    /** Editing an existing task opens on the summary with every step answered (FR-TSK-7). */
    fun forEdit(id: Long, d: TaskDraft): TunnelState = TunnelState(draft = d, step = Step.SUMMARY, answered = Step.entries.toSet(), toSummary = true, editId = id)

    fun canSave(s: TunnelState): Boolean = s.step == Step.SUMMARY && s.draft.title.isNotBlank() && s.draft.needsPlanning != null
}
