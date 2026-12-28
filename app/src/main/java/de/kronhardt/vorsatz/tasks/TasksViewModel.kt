package de.kronhardt.vorsatz.tasks

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.data.TaskEntity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Order of the task list (D-68, user feedback): tasks without a date first (in practice the "soon" ones), then by
 * date (deadline, or the next due date of a recurring task), under light date headings. Needs planning and repeating
 * are tags on the card, not groups. A recurring task that is done until its next due date is marked as resting.
 * Pure, so it's testable.
 */
object TaskList {
    enum class Bucket { NO_DATE, TODAY, TOMORROW, THIS_WEEK, LATER }
    data class Section(val bucket: Bucket, val tasks: List<TaskEntity>)

    /** The date a task is ordered by: its deadline, or for recurring tasks the next due date. */
    fun dateOf(t: TaskEntity): LocalDate? = t.deadline ?: t.nextDueDate.takeIf { t.recurrence() != Recurrence.None }

    /** A recurring task that was done and isn't due yet (lead days counted): "Done until …". */
    fun resting(t: TaskEntity, today: LocalDate): Boolean =
        t.recurrence() != Recurrence.None && t.lastCompletedAt != null && t.nextDueDate != null &&
            t.nextDueDate.minusDays(t.leadDays.toLong()).isAfter(today)

    fun bucket(t: TaskEntity, today: LocalDate): Bucket {
        val d = dateOf(t) ?: return Bucket.NO_DATE
        return when {
            !d.isAfter(today) -> Bucket.TODAY                 // incl. overdue
            d == today.plusDays(1) -> Bucket.TOMORROW
            !d.isAfter(today.plusDays(7)) -> Bucket.THIS_WEEK
            else -> Bucket.LATER
        }
    }

    fun sections(tasks: List<TaskEntity>, today: LocalDate): List<Section> {
        val order = compareBy<TaskEntity, LocalDate?>(nullsFirst()) { dateOf(it) }
            .thenBy { resting(it, today) }                       // within a day, what's still to do comes first
            .thenBy { it.createdAt }
        return tasks.sortedWith(order).groupBy { bucket(it, today) }.toSortedMap().map { (b, l) -> Section(b, l) }
    }
}

sealed interface TaskEvent {
    data class Completed(val outcome: CompletionOutcome) : TaskEvent
    data class Deleted(val title: String, val undo: UndoSnapshot) : TaskEvent
    data class Saved(val edited: Boolean) : TaskEvent
    /** D-107: done in today's planned block: the same as its check-in "Done"; Undo takes the answer back. */
    data class BlockDone(val title: String, val blockId: Long, val before: de.kronhardt.vorsatz.data.BlockOutcome = de.kronhardt.vorsatz.data.BlockOutcome.NONE, val task: TaskEntity? = null) : TaskEvent
    /** D-108: partly done; Undo takes back the block answer ([blockId]) or restores the task as it was ([before]). */
    data class Partly(val title: String, val blockId: Long?, val before: TaskEntity?) : TaskEvent
    /** D-122: a help from "What's missing?" was applied. */
    data class Helped(val text: String, val undo: UndoSnapshot?) : TaskEvent
}

/** D-112: a block today that the list's Done / Partly answers: not answered yet, or answered Partly. */
private fun de.kronhardt.vorsatz.data.BlockOutcome.open() =
    this == de.kronhardt.vorsatz.data.BlockOutcome.NONE || this == de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL

class TasksViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as VorsatzApp).tasks
    private val today = MutableStateFlow(LocalDate.now())

    val sections: StateFlow<List<TaskList.Section>?> = combine(repo.observeOpen(), today) { tasks, d -> TaskList.sections(tasks, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = MutableSharedFlow<TaskEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    fun refreshDay() { today.value = LocalDate.now() }
    fun today(): LocalDate = today.value

    private val app get() = getApplication<de.kronhardt.vorsatz.VorsatzApp>()

    /** D-107: the question after finishing (timing for a planned block, length otherwise); null = none open. */
    private val _question = MutableStateFlow<FinishQuestion?>(null)
    val question: StateFlow<FinishQuestion?> = _question

    /**
     * Done from the list (FR-TSK-8). D-107: a task with an unanswered block today counts as that block done (check-in
     * "Done"); otherwise it was done without a block, which the planning learns from (unplanned streak), and the length
     * is asked if something can learn from it (a recurring task, or an estimate for calibration).
     */
    fun complete(id: Long) = viewModelScope.launch {
        val block = app.database.planning().blocksOn(app.trigger.planningDay())
            .firstOrNull { it.taskId == id && it.kind == "FULL" && it.outcome.open() }
        if (block != null) {
            val before = repo.get(id)
            app.checkIns.answer(block.id, de.kronhardt.vorsatz.data.BlockOutcome.DONE)
            ask(FinishQuestion.Timing(block.id, block.title), TaskEvent.BlockDone(block.title, block.id, block.outcome, before))
            return@launch
        }
        val t = repo.get(id)
        val done = TaskEvent.Completed(repo.complete(id, unplanned = true))
        if (t != null && (t.recurrence() != Recurrence.None || t.estimateMin != null)) ask(FinishQuestion.Length(id, t.title), done) else _events.emit(done)
    }

    /**
     * D-108: partly done from the list. With an unanswered block today it is that block's "Partly" (carried over, like
     * the check-in); otherwise just the marker. Then: how much is left?
     */
    fun partly(id: Long) = viewModelScope.launch {
        val t = repo.get(id) ?: return@launch
        val block = app.database.planning().blocksOn(app.trigger.planningDay())
            .firstOrNull { it.taskId == id && it.kind == "FULL" && it.outcome.open() }
        val event = if (block != null) {
            app.checkIns.answer(block.id, de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL)
            TaskEvent.Partly(t.title, block.id, t)
        } else TaskEvent.Partly(t.title, null, repo.markPartly(id, LocalDate.now()))
        ask(FinishQuestion.Left(id, t.title, canBreakdown = t.recurrence() == Recurrence.None && !t.needsPlanning, current = t.leftMin), event)
    }

    fun answerLeft(taskId: Long, minutes: Int) = viewModelScope.launch { closeQuestion(); repo.setLeft(taskId, minutes) }

    fun undoPartly(e: TaskEvent.Partly) = viewModelScope.launch {
        _question.value = null; afterQuestion = null
        e.blockId?.let { app.checkIns.answer(it, de.kronhardt.vorsatz.data.BlockOutcome.NONE) }
        e.before?.let { repo.undo(UndoSnapshot(listOf(it))) }
    }

    /** The "done" message with Undo waits until the question is answered or skipped, so its Undo isn't lost behind it. */
    private var afterQuestion: TaskEvent? = null
    private fun ask(q: FinishQuestion, then: TaskEvent) { afterQuestion = then; _question.value = q }
    private fun closeQuestion() {
        _question.value = null
        afterQuestion?.let { _events.tryEmit(it) }
        afterQuestion = null
    }

    /** Undo of a Done from the list: the block's earlier answer (D-112: possibly Partly) and the task as it was. */
    fun undoBlock(e: TaskEvent.BlockDone) = viewModelScope.launch {
        _question.value = null; afterQuestion = null
        app.checkIns.answer(e.blockId, e.before)
        e.task?.let { repo.undo(UndoSnapshot(listOf(it))) }
    }

    fun answerTiming(blockId: Long, timing: de.kronhardt.vorsatz.monitor.Timing) = viewModelScope.launch { closeQuestion(); app.checkIns.setTiming(blockId, timing) }
    fun answerLength(taskId: Long, minutes: Int) = viewModelScope.launch { closeQuestion(); repo.setUnplannedActual(taskId, minutes) }
    fun dismissQuestion() = closeQuestion()

    /** D-122: "What's missing?" from the task actions. */
    fun applyHelp(t: TaskEntity, help: Help) = viewModelScope.launch {
        val u = repo.applyHelp(t.id, help, today())
        if (help == Help.NudgeFree) (getApplication<Application>() as de.kronhardt.vorsatz.VorsatzApp).nudge.reschedule()
        _events.emit(TaskEvent.Helped(Helps.doneText(getApplication(), help, t.title), u))
    }

    fun delete(id: Long, title: String) = viewModelScope.launch { _events.emit(TaskEvent.Deleted(title, repo.delete(id))) }

    fun undo(s: UndoSnapshot) = viewModelScope.launch { _question.value = null; afterQuestion = null; repo.undo(s) }

    fun announceSaved(edited: Boolean) { _events.tryEmit(TaskEvent.Saved(edited)) }
}
