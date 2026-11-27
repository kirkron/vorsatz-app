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

/** Grouping of the task list (FR-TSK-8, prototype "Due / Needs planning / Other"). Pure, so it's testable. */
object TaskGroups {
    data class Groups(val due: List<TaskEntity>, val planning: List<TaskEntity>, val other: List<TaskEntity>)

    fun isDue(t: TaskEntity, today: LocalDate): Boolean {
        val deadlineSoon = t.deadline != null && !t.deadline.isAfter(today.plusDays(7))
        val recurringDue = t.recurrence() != Recurrence.None && t.nextDueDate != null && !t.nextDueDate.minusDays(t.leadDays.toLong()).isAfter(today)
        return deadlineSoon || recurringDue
    }

    fun of(tasks: List<TaskEntity>, today: LocalDate): Groups {
        val (due, rest) = tasks.partition { isDue(it, today) }
        val (planning, other) = rest.partition { it.needsPlanning }
        val byDate = compareBy<TaskEntity, LocalDate?>(nullsLast()) { it.deadline ?: it.nextDueDate }.thenBy { it.createdAt }
        return Groups(due.sortedWith(byDate), planning.sortedWith(byDate), other.sortedWith(byDate))
    }
}

sealed interface TaskEvent {
    data class Completed(val outcome: CompletionOutcome) : TaskEvent
    data class Deleted(val title: String, val undo: UndoSnapshot) : TaskEvent
    data class Saved(val edited: Boolean) : TaskEvent
}

class TasksViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as VorsatzApp).tasks
    private val today = MutableStateFlow(LocalDate.now())

    val groups: StateFlow<TaskGroups.Groups?> = combine(repo.observeOpen(), today) { tasks, d -> TaskGroups.of(tasks, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = MutableSharedFlow<TaskEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    fun refreshDay() { today.value = LocalDate.now() }
    fun today(): LocalDate = today.value

    fun complete(id: Long) = viewModelScope.launch { _events.emit(TaskEvent.Completed(repo.complete(id))) }

    fun delete(id: Long, title: String) = viewModelScope.launch { _events.emit(TaskEvent.Deleted(title, repo.delete(id))) }

    fun undo(s: UndoSnapshot) = viewModelScope.launch { repo.undo(s) }

    fun announceSaved(edited: Boolean) { _events.tryEmit(TaskEvent.Saved(edited)) }
}
