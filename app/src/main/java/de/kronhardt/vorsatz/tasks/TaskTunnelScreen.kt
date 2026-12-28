package de.kronhardt.vorsatz.tasks

import de.kronhardt.vorsatz.ui.a11yHeading
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.contentDescription
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

private val ESTIMATES = listOf(5, 15, 30, 45, 60, 90, 120)

/**
 * The task tunnel (FR-TSK-7, D-26): one question per screen, no form. Swipe right = back, swipe left =
 * forward on answered steps (FR-UI-8). Shared-axis X motion between steps (FR-UI-6).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskTunnelScreen(
    vm: TaskEditorViewModel,
    state: TunnelState,
    today: LocalDate,
    onClose: () -> Unit,
    onSaved: (edited: Boolean, id: Long) -> Unit,
    onDelete: ((Long, String) -> Unit)?,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val answerFirst = stringResource(R.string.answer_first)
    var confirmDiscard by remember { mutableStateOf(false) }
    val d = state.draft

    fun close() {
        if (state.editId == null && d.title.isNotBlank()) confirmDiscard = true else { vm.finish(); onClose() }
    }
    BackHandler { if (!vm.back()) close() }

    val (index, total) = TunnelLogic.progress(state)
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(if (state.editId != null) R.string.tunnel_edit else R.string.tunnel_new)) },
                    navigationIcon = { IconButton(onClick = ::close) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) } },
                    actions = {
                        if (state.editId != null && onDelete != null) IconButton(onClick = { vm.finish(); onDelete(state.editId, d.title) }) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
                        }
                        val stepCd = if (state.step == Step.SUMMARY) stringResource(R.string.tunnel_check) else stringResource(R.string.step_of, index, total)
                        Text(
                            if (state.step == Step.SUMMARY) stringResource(R.string.tunnel_check) else stringResource(R.string.tunnel_progress, index, total),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 16.dp).semantics { contentDescription = stepCd },
                        )
                    },
                )
                LinearProgressIndicator(
                    progress = { if (state.step == Step.SUMMARY) 1f else (index - 1).toFloat() / total },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val density = LocalDensity.current
        val threshold = with(density) { 70.dp.toPx() }
        var dragX by remember { mutableFloatStateOf(0f) }
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding()
                .pointerInput(state.step) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragX = 0f },
                        onDragEnd = {
                            if (abs(dragX) >= threshold) {
                                if (dragX > 0) { if (!vm.back()) close() }
                                else if (!vm.swipeForward()) scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(answerFirst) }
                            }
                        },
                        onHorizontalDrag = { _, dx -> dragX += dx },
                    )
                },
        ) {
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val fwd = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally { w -> if (fwd) w / 6 else -w / 6 } + fadeIn()) togetherWith
                        (slideOutHorizontally { w -> if (fwd) -w / 6 else w / 6 } + fadeOut())
                },
                modifier = Modifier.weight(1f),
                label = "tunnel",
            ) { step ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { StepContent(step, state, vm, today) }
            }
            BottomBar(state, vm, onSaved)
        }
    }

    if (confirmDiscard) AlertDialog(
        onDismissRequest = { confirmDiscard = false },
        title = { Text(stringResource(R.string.discard_title)) },
        text = { Text(stringResource(R.string.discard_body)) },
        confirmButton = { TextButton(onClick = { confirmDiscard = false; vm.finish(); onClose() }) { Text(stringResource(R.string.discard)) } },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.keep_editing)) } },
    )
}

@Composable
private fun Question(textRes: Int, sub: String? = null) {
    Text(stringResource(textRes), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.a11yHeading())
    if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ChoiceCard(selected: Boolean, iconRes: Int?, title: String, sub: String? = null, onClick: () -> Unit) {
    val colors = if (selected) CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                 else CardDefaults.outlinedCardColors()
    // D-90: selection is announced ("selected") and visible without colour (a check mark and a stronger outline)
    OutlinedCard(
        colors = colors,
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.heightIn(min = 72.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (iconRes != null) Icon(painterResource(iconRes), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepContent(step: Step, s: TunnelState, vm: TaskEditorViewModel, today: LocalDate) {
    val c = LocalContext.current
    val d = s.draft
    when (step) {
        Step.TITLE -> {
            Question(R.string.q_title)
            val focus = remember { FocusRequester() }
            // Local text state: driving the field from the ViewModel's StateFlow lags one frame and
            // duplicated characters during fast input ("CClean"). The ViewModel only mirrors it.
            var text by rememberSaveable { mutableStateOf(d.title) }
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v; vm.update { s -> s.copy(draft = s.draft.copy(title = v)) } },
                label = { Text(stringResource(R.string.label_task)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { if (text.isNotBlank()) vm.answer(vm.state.value.draft.copy(title = text.trim())) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
        Step.PLAN -> {
            Question(R.string.q_plan)
            ChoiceCard(d.needsPlanning == false, R.drawable.ic_check, stringResource(R.string.a_plan_clear), stringResource(R.string.a_plan_clear_sub)) {
                vm.answer(d.copy(needsPlanning = false))
            }
            ChoiceCard(d.needsPlanning == true, R.drawable.ic_account_tree, stringResource(R.string.a_plan_needs), stringResource(R.string.a_plan_needs_sub)) {
                vm.answer(d.copy(needsPlanning = true, estimateMin = null))
            }
        }
        Step.ESTIMATE -> {
            Question(R.string.q_estimate, stringResource(R.string.q_estimate_sub))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ESTIMATES.forEach { m ->
                    BigChip(selected = Step.ESTIMATE in s.answered && d.estimateMin == m, label = TaskFormat.duration(c, m)) { vm.answer(d.copy(estimateMin = m)) }
                }
                // D-95: any length, not only the chips
                val custom = d.estimateMin?.takeIf { it !in ESTIMATES }
                var typing by remember { mutableStateOf(false) }
                BigChip(selected = Step.ESTIMATE in s.answered && custom != null,
                    label = custom?.let { TaskFormat.duration(c, it) } ?: stringResource(R.string.a_other_length)) { typing = true }
                BigChip(selected = Step.ESTIMATE in s.answered && d.estimateMin == null, label = stringResource(R.string.a_not_sure)) { vm.answer(d.copy(estimateMin = null)) }
                if (typing) CustomLengthDialog(initial = d.estimateMin, onDismiss = { typing = false }) { m -> typing = false; vm.answer(d.copy(estimateMin = m)) }
            }
        }
        Step.DEADLINE -> {
            Question(R.string.q_deadline)
            val endOfWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
            val options = listOf(
                stringResource(R.string.a_none) to null,
                stringResource(R.string.a_today) to today,
                stringResource(R.string.a_tomorrow) to today.plusDays(1),
                stringResource(R.string.a_end_of_week) to endOfWeek,
                stringResource(R.string.a_end_of_next_week) to endOfWeek.plusWeeks(1),
            ).let { o -> if (d.deadline != null && o.none { it.second == d.deadline }) o + (shortDate(d.deadline) to d.deadline) else o }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (label, date) ->
                    BigChip(selected = Step.DEADLINE in s.answered && d.deadline == date, label = label) {
                        vm.answer(d.copy(deadline = date, deadlineTime = if (date == null) null else d.deadlineTime))
                    }
                }
            }
            var picking by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { picking = true }) { Text(stringResource(R.string.a_pick_date)) }
            if (picking) {
                val pick = rememberDatePickerState(initialSelectedDateMillis = (d.deadline ?: today).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
                DatePickerDialog(
                    onDismissRequest = { picking = false },
                    confirmButton = {
                        TextButton(onClick = {
                            picking = false
                            pick.selectedDateMillis?.let { ms -> vm.answer(d.copy(deadline = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate())) }
                        }) { Text(stringResource(R.string.set)) }
                    },
                    dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } },
                ) { DatePicker(state = pick) }
            }
        }
        Step.TIME -> {
            Question(R.string.q_time, d.deadline?.let { stringResource(R.string.q_time_sub, TaskFormat.fullDate(it)) })
            ChoiceCard(Step.TIME in s.answered && d.deadlineTime == null, R.drawable.ic_today, stringResource(R.string.a_any_time)) {
                vm.answer(d.copy(deadlineTime = null))
            }
            var picking by remember { mutableStateOf(false) }
            ChoiceCard(d.deadlineTime != null, null, d.deadlineTime?.let { stringResource(R.string.a_by_time) + " · " + shortTime(it) } ?: stringResource(R.string.a_by_time)) { picking = true }
            if (picking) {
                val init = d.deadlineTime ?: LocalTime.NOON
                val tp = rememberTimePickerState(initialHour = init.hour, initialMinute = init.minute, is24Hour = android.text.format.DateFormat.is24HourFormat(c))
                AlertDialog(
                    onDismissRequest = { picking = false },
                    confirmButton = { TextButton(onClick = { picking = false; vm.answer(d.copy(deadlineTime = LocalTime.of(tp.hour, tp.minute))) }) { Text(stringResource(R.string.set)) } },
                    dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } },
                    text = { TimePicker(state = tp) },
                )
            }
        }
        Step.REPEAT -> {
            Question(R.string.q_repeat)
            ChoiceCard(Step.REPEAT in s.answered && d.repeat == RepeatKind.NONE, null, stringResource(R.string.a_once)) { vm.answer(d.copy(repeat = RepeatKind.NONE)) }
            ChoiceCard(d.repeat == RepeatKind.FIXED, R.drawable.ic_today, stringResource(R.string.a_schedule), stringResource(R.string.a_schedule_sub)) { vm.answer(d.copy(repeat = RepeatKind.FIXED)) }
            ChoiceCard(d.repeat == RepeatKind.AFTER, R.drawable.ic_repeat, stringResource(R.string.a_after), stringResource(R.string.a_after_sub)) { vm.answer(d.copy(repeat = RepeatKind.AFTER)) }
        }
        Step.FIXED -> {
            Question(R.string.q_fixed)
            val dow = today.dayOfWeek
            val rules = listOf(FixedRule.Daily, FixedRule.Weekdays, FixedRule.Weekly(dow), FixedRule.EveryTwoWeeks(dow), FixedRule.Monthly(today.dayOfMonth))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rules.forEach { r -> BigChip(selected = d.fixedRule == r, label = TaskFormat.fixedRule(c, r)) { vm.answer(d.copy(fixedRule = r)) } }
            }
        }
        Step.AFTER -> {
            Question(R.string.q_after, stringResource(R.string.q_after_sub))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FilledTonalIconButton(onClick = { vm.editDraft(d.copy(afterDays = (d.afterDays - 1).coerceAtLeast(1))) }) {
                    Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.fewer_days))
                }
                Text(
                    "${d.afterDays}", style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.widthIn(min = 64.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                FilledTonalIconButton(onClick = { vm.editDraft(d.copy(afterDays = (d.afterDays + 1).coerceAtMost(60))) }) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.more_days))
                }
                Text(c.resources.getQuantityString(R.plurals.days_unit, d.afterDays), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Step.FIRST -> TextStep(R.string.q_first, R.string.q_first_sub, R.string.label_first, d.firstStep) { v -> vm.update { s -> s.copy(draft = s.draft.copy(firstStep = v)) } }
        Step.NOTES -> {
            TextStep(R.string.q_notes, R.string.q_notes_sub, R.string.label_notes, d.notes, singleLine = false) { v -> vm.update { s -> s.copy(draft = s.draft.copy(notes = v)) } }
            if (d.attachments.isNotEmpty()) AttachmentStrip(d.attachments, onRemove = { vm.removeAttachment(it) })
        }
        Step.SUMMARY -> Summary(s, vm, today)
    }
}

@Composable
private fun TextStep(q: Int, sub: Int, label: Int, value: String, singleLine: Boolean = true, onChange: (String) -> Unit) {
    Question(q, stringResource(sub))
    val focus = remember { FocusRequester() }
    var text by rememberSaveable { mutableStateOf(value) }   // local state, see the title step
    OutlinedTextField(
        value = text, onValueChange = { v -> text = v; onChange(v) }, label = { Text(stringResource(label)) }, singleLine = singleLine, minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/** D-95: type a length: hours and minutes, anything from 5 minutes to 12 hours. */
@Composable
internal fun CustomLengthDialog(initial: Int?, onDismiss: () -> Unit, title: Int = R.string.q_custom_length, onDone: (Int) -> Unit) {
    var hours by remember { mutableStateOf(initial?.let { (it / 60).takeIf { h -> h > 0 }?.toString() }.orEmpty()) }
    var minutes by remember { mutableStateOf(initial?.let { (it % 60).takeIf { m -> m > 0 }?.toString() }.orEmpty()) }
    val total = (hours.toIntOrNull() ?: 0) * 60 + (minutes.toIntOrNull() ?: 0)
    val ok = total in 5..12 * 60
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(hours, { v -> hours = v.filter(Char::isDigit).take(2) }, Modifier.weight(1f), singleLine = true,
                    label = { Text(stringResource(R.string.unit_hours)) },
                    keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = ImeAction.Next))
                OutlinedTextField(minutes, { v -> minutes = v.filter(Char::isDigit).take(3) }, Modifier.weight(1f), singleLine = true,
                    label = { Text(stringResource(R.string.unit_minutes)) },
                    keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (ok) onDone(total) }))
            }
        },
        confirmButton = { TextButton(onClick = { onDone(total) }, enabled = ok) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun BigChip(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = if (selected) { { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp)) } } else null,
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@Composable
private fun Summary(s: TunnelState, vm: TaskEditorViewModel, today: LocalDate) {
    val c = LocalContext.current
    val d = s.draft
    Question(R.string.q_summary)
    Card(colors = CardDefaults.outlinedCardColors(), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        val rows = buildList {
            add(Triple(Step.TITLE, R.string.s_task, d.title))
            add(Triple(Step.PLAN, R.string.s_how, c.getString(if (d.needsPlanning == true) R.string.s_how_needs else R.string.s_how_clear)))
            if (d.needsPlanning == false) add(Triple(Step.ESTIMATE, R.string.s_takes, d.estimateMin?.let { TaskFormat.duration(c, it) } ?: c.getString(R.string.a_not_sure)))
            add(Triple(Step.DEADLINE, R.string.s_deadline, d.deadline?.let { dl ->
                val date = TaskFormat.relative(c, dl, today)
                d.deadlineTime?.let { c.getString(R.string.s_deadline_by, date, shortTime(it)) } ?: date
            } ?: c.getString(R.string.s_none)))
            add(Triple(Step.REPEAT, R.string.s_repeats, TaskFormat.recurrence(c, d.toRecurrence())))
            add(Triple(Step.NOTES, R.string.s_notes, d.notes.ifBlank { c.getString(R.string.s_none) } +
                if (d.attachments.isEmpty()) "" else " · " + c.resources.getQuantityString(R.plurals.images_count, d.attachments.size, d.attachments.size)))
        }
        rows.forEachIndexed { i, (step, label, value) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val labelText = stringResource(label)
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.edit_step, labelText), role = Role.Button) { vm.jumpTo(step) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(labelText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.bodyLarge)
                }
                Icon(painterResource(R.drawable.ic_edit), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (d.attachments.isNotEmpty()) AttachmentStrip(d.attachments, onRemove = null)
    // FR-TSK-9: the last automatic adaptation stays visible on the task
    vm.editing?.lastAdaptation?.let(AdaptationCodec::decode)?.let { (on, r) ->
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer, shape = MaterialTheme.shapes.medium) {
            Text(
                stringResource(R.string.adapt_note, shortDate(on), TaskFormat.adaptationChanges(c, r), TaskFormat.adaptationReasons(c, r)),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun BottomBar(s: TunnelState, vm: TaskEditorViewModel, onSaved: (Boolean, Long) -> Unit) {
    val d = s.draft
    val index = TunnelLogic.steps(d).indexOf(s.step)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (index > 0 && s.step != Step.SUMMARY) TextButton(onClick = { vm.back() }) { Text(stringResource(R.string.back)) }
        Spacer(Modifier.weight(1f))
        when (s.step) {
            Step.TITLE -> Button(onClick = { vm.answer(d.copy(title = d.title.trim())) }, enabled = d.title.isNotBlank()) { Text(stringResource(R.string.next)) }
            Step.AFTER -> Button(onClick = { vm.answer(d) }) { Text(stringResource(R.string.next)) }
            Step.FIRST -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.answer(d.copy(firstStep = "")) }) { Text(stringResource(R.string.skip)) }
                Button(onClick = { vm.answer(d.copy(firstStep = d.firstStep.trim())) }, enabled = d.firstStep.isNotBlank()) { Text(stringResource(R.string.next)) }
            }
            Step.NOTES -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.answer(d.copy(notes = "")) }) { Text(stringResource(R.string.skip)) }
                Button(onClick = { vm.answer(d.copy(notes = d.notes.trim())) }, enabled = d.notes.isNotBlank()) { Text(stringResource(R.string.next)) }
            }
            Step.SUMMARY -> Button(onClick = { vm.save(onSaved) }, enabled = TunnelLogic.canSave(s)) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text(stringResource(R.string.save))
            }
            else -> {}   // choice steps advance on selection
        }
    }
}

private fun shortDate(d: LocalDate) = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
private fun shortTime(t: LocalTime) = t.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
