package de.kronhardt.vorsatz.tasks

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.data.TaskEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Holds the task tunnel's state across configuration changes (FR-TSK-7). */
class TaskEditorViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as VorsatzApp).tasks
    private val _state = MutableStateFlow(TunnelState())
    val state: StateFlow<TunnelState> = _state.asStateFlow()
    /** The task being edited, for the adaptation note on the summary (FR-TSK-9). */
    var editing: TaskEntity? = null
        private set
    private var sessionKey: String? = null

    /** Start a new session; repeated calls with the same key (e.g. after rotation) keep the state. */
    fun open(key: String, editId: Long? = null, prefill: TaskDraft = TaskDraft()) {
        if (sessionKey == key) return
        sessionKey = key
        editing = null
        _state.value = TunnelState(draft = prefill)
        if (editId != null) viewModelScope.launch {
            repo.get(editId)?.let { t -> editing = t; _state.value = TunnelLogic.forEdit(t.id, t.toDraft()) }
        }
    }

    fun update(transform: (TunnelState) -> TunnelState) { _state.value = transform(_state.value) }

    fun answer(newDraft: TaskDraft) = update { TunnelLogic.answer(it, newDraft) }
    fun editDraft(newDraft: TaskDraft) = update { it.copy(draft = newDraft) }

    /** Returns false if the tunnel should close instead. */
    fun back(): Boolean { val b = TunnelLogic.back(_state.value) ?: return false; _state.value = b; return true }

    fun swipeForward(): Boolean { val n = TunnelLogic.swipeForward(_state.value) ?: return false; _state.value = n; return true }

    fun jumpTo(step: Step) = update { TunnelLogic.jumpTo(it, step) }

    fun save(onDone: (edited: Boolean) -> Unit) {
        val s = _state.value
        if (!TunnelLogic.canSave(s)) return
        viewModelScope.launch {
            repo.save(s.draft, s.editId)
            sessionKey = null
            onDone(s.editId != null)
        }
    }

    fun finish() { sessionKey = null }
}
