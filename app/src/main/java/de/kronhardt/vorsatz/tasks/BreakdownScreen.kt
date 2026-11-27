package de.kronhardt.vorsatz.tasks

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.data.TaskEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One step of the breakdown tunnel (FR-TSK-3): per subtask title → estimate → first step, then "Another one?". */
enum class PartStep { TITLE, ESTIMATE, FIRST, MORE }

data class BreakdownState(
    val parent: TaskEntity? = null,
    val parts: List<TaskDraft> = emptyList(),
    val current: TaskDraft = TaskDraft(),
    val step: PartStep = PartStep.TITLE,
    val saved: Boolean = false,
)

/** Breaking a needs-planning task down into subtasks (FR-TSK-3, D-18). */
class BreakdownViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as VorsatzApp).tasks
    private val _state = MutableStateFlow(BreakdownState())
    val state: StateFlow<BreakdownState> = _state.asStateFlow()
    private var openFor: Long? = null

    fun open(parentId: Long) {
        if (openFor == parentId && !_state.value.saved) return
        openFor = parentId
        _state.value = BreakdownState()
        viewModelScope.launch { _state.value = _state.value.copy(parent = repo.get(parentId)) }
    }

    fun setTitle(t: String) { _state.value = _state.value.copy(current = _state.value.current.copy(title = t)) }
    fun titleDone() { if (_state.value.current.title.isNotBlank()) _state.value = _state.value.copy(step = PartStep.ESTIMATE) }
    fun estimate(min: Int?) { _state.value = _state.value.copy(current = _state.value.current.copy(estimateMin = min), step = PartStep.FIRST) }
    fun setFirst(t: String) { _state.value = _state.value.copy(current = _state.value.current.copy(firstStep = t)) }
    fun firstDone() { val s = _state.value; _state.value = s.copy(parts = s.parts + s.current, current = TaskDraft(), step = PartStep.MORE) }
    fun another() { _state.value = _state.value.copy(step = PartStep.TITLE) }

    fun back(): Boolean {
        val s = _state.value
        _state.value = when (s.step) {
            PartStep.TITLE -> if (s.parts.isEmpty()) return false else s.copy(step = PartStep.MORE)
            PartStep.ESTIMATE -> s.copy(step = PartStep.TITLE)
            PartStep.FIRST -> s.copy(step = PartStep.ESTIMATE)
            PartStep.MORE -> s.copy(current = s.parts.last(), parts = s.parts.dropLast(1), step = PartStep.FIRST)
        }
        return true
    }

    /** "No more": the subtasks are saved, the parent loses its needs-planning flag. */
    fun save(onDone: (Int) -> Unit) {
        val s = _state.value
        val p = s.parent ?: return
        viewModelScope.launch {
            repo.addSubtasks(p.id, s.parts)
            _state.value = s.copy(saved = true)
            onDone(s.parts.size)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BreakdownScreen(vm: BreakdownViewModel, onClose: () -> Unit, onSaved: (Int) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = LocalContext.current
    var confirmLeave by remember { mutableStateOf(false) }
    fun close() { if (s.parts.isNotEmpty() || s.current.title.isNotBlank()) confirmLeave = true else onClose() }
    BackHandler { if (!vm.back()) close() }
    val partNo = s.parts.size + if (s.step == PartStep.MORE) 0 else 1
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.breakdown_title)) },
                    navigationIcon = { IconButton(onClick = ::close) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) } },
                )
                LinearProgressIndicator(progress = { (s.step.ordinal + 1f) / PartStep.entries.size }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                s.parent?.let { Text(stringResource(R.string.breakdown_for, it.title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                when (s.step) {
                    PartStep.TITLE -> {
                        Text(stringResource(if (s.parts.isEmpty()) R.string.breakdown_q_first else R.string.breakdown_q_next, partNo), style = MaterialTheme.typography.headlineMedium)
                        val focus = remember { FocusRequester() }
                        var text by rememberSaveable(partNo) { mutableStateOf(s.current.title) }
                        OutlinedTextField(
                            value = text, onValueChange = { text = it; vm.setTitle(it) }, singleLine = true,
                            label = { Text(stringResource(R.string.label_task)) },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                        LaunchedEffect(partNo) { focus.requestFocus() }
                    }
                    PartStep.ESTIMATE -> {
                        Text(stringResource(R.string.q_estimate), style = MaterialTheme.typography.headlineMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 15, 30, 45, 60, 90, 120).forEach { m ->
                                FilterChip(selected = s.current.estimateMin == m, onClick = { vm.estimate(m) }, label = { Text(TaskFormat.duration(c, m)) })
                            }
                            FilterChip(selected = false, onClick = { vm.estimate(null) }, label = { Text(stringResource(R.string.a_not_sure)) })
                        }
                    }
                    PartStep.FIRST -> {
                        Text(stringResource(R.string.q_first), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.q_first_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        var text by rememberSaveable(partNo) { mutableStateOf(s.current.firstStep) }
                        OutlinedTextField(value = text, onValueChange = { text = it; vm.setFirst(it) }, label = { Text(stringResource(R.string.label_first)) },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    PartStep.MORE -> {
                        Text(stringResource(R.string.breakdown_more_q), style = MaterialTheme.typography.headlineMedium)
                        s.parts.forEachIndexed { i, p ->
                            Text("${i + 1}. ${p.title}" + (p.estimateMin?.let { " · " + TaskFormat.duration(c, it) } ?: ""), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(16.dp)) {
                when (s.step) {
                    PartStep.TITLE -> { Spacer(Modifier.weight(1f)); Button(onClick = vm::titleDone, enabled = s.current.title.isNotBlank()) { Text(stringResource(R.string.next)) } }
                    PartStep.ESTIMATE -> {}
                    PartStep.FIRST -> {
                        TextButton(onClick = { vm.setFirst(""); vm.firstDone() }) { Text(stringResource(R.string.skip)) }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = vm::firstDone, enabled = s.current.firstStep.isNotBlank()) { Text(stringResource(R.string.next)) }
                    }
                    PartStep.MORE -> {
                        OutlinedButton(onClick = vm::another) { Text(stringResource(R.string.breakdown_another)) }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = { vm.save(onSaved) }) { Text(stringResource(R.string.breakdown_save)) }
                    }
                }
            }
        }
    }
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text(stringResource(R.string.breakdown_leave_title)) },
        text = { Text(stringResource(R.string.discard_body)) },
        confirmButton = { TextButton(onClick = { confirmLeave = false; onClose() }) { Text(stringResource(R.string.discard)) } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.keep_editing)) } },
    )
}
