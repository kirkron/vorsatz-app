package de.kronhardt.vorsatz.planning

import androidx.compose.material3.SegmentedButton
import de.kronhardt.vorsatz.ui.a11yHeading
import de.kronhardt.vorsatz.ui.a11yLive
import de.kronhardt.vorsatz.ui.scaledWithFont
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.calendar.DeviceCalendar
import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.data.RecurrenceKind
import de.kronhardt.vorsatz.data.TodayResult
import de.kronhardt.vorsatz.engine.BlockKind
import de.kronhardt.vorsatz.tasks.TaskDraft
import de.kronhardt.vorsatz.tasks.TaskFormat
import de.kronhardt.vorsatz.ui.BrandMark
import de.kronhardt.vorsatz.ui.calendarTint
import de.kronhardt.vorsatz.ui.rememberTimeFormatter
import de.kronhardt.vorsatz.ui.textOnCalendarTint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** Write flow (D-3/D-20): permission → (choose calendar) → confirm → write. */
private enum class WriteStage { NONE, CHOOSE, CONFIRM, NO_TARGET, DENIED }

/** The planning session tunnel (FR-PLN-1): today (or minimal) → foresight → end note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    s: SessionUi, vm: SessionViewModel, onClose: () -> Unit, onNewTask: (TaskDraft) -> Unit,
    returnLabel: String? = null, onContinueTo: () -> Unit = onClose, onBreakdown: (Long) -> Unit = {},
) {
    LaunchedEffect(vm) { vm.breakdown.collect { onBreakdown(it) } }
    val c = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var leaving by remember { mutableStateOf(false) }
    var tooMuch by remember { mutableStateOf(false) }
    var write by remember { mutableStateOf(WriteStage.NONE) }
    var chosen by remember { mutableStateOf<DeviceCalendar?>(null) }

    LaunchedEffect(vm) {
        // D-92: one message at a time, a new one replaces the old one at once (they used to queue up)
        vm.snacks.collect { sn ->
            snackbar.currentSnackbarData?.dismiss()
            launch {
                val r = snackbar.showSnackbar(sn.text, actionLabel = sn.undo?.let { c.getString(R.string.undo) }, withDismissAction = true,
                    duration = SnackbarDuration.Short)
                if (r == SnackbarResult.ActionPerformed) sn.undo?.invoke()
            }
        }
    }
    // keep "now" (time line, dimming) current while the session is open
    LaunchedEffect(Unit) { while (true) { delay(30_000); vm.tick() } }

    fun proceedToWrite() {
        val target = vm.writeTarget()
        write = when {
            // only changes to blocks already in the calendar: no calendar to choose (D-73)
            // read the plan as it is now: minimal mode sets it right before this call (the composed `s` is older)
            vm.ui.value.plan.newBlocks.isEmpty() -> { chosen = null; WriteStage.CONFIRM }
            target != null -> { chosen = target; WriteStage.CONFIRM }
            vm.ui.value.writeTargets.isEmpty() -> WriteStage.NO_TARGET
            else -> WriteStage.CHOOSE
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) proceedToWrite() else write = WriteStage.DENIED }
    fun startWrite() {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED) proceedToWrite()
        else permission.launch(Manifest.permission.WRITE_CALENDAR)
    }

    if (s.step == SessionStep.DONE) { DoneNote(s, onClose, returnLabel, onContinueTo); return }

    BackHandler { leaving = true }
    val first = if (s.showsYesterday) 2 else 1
    val (stepNo, title) = when (s.step) {
        SessionStep.YESTERDAY -> 1 to R.string.step_yesterday
        SessionStep.RECHECK -> first to R.string.step_recheck
        SessionStep.TODAY -> first to if (s.evening) R.string.step_tomorrow else R.string.step_today
        SessionStep.MINIMAL -> first to R.string.step_minimal
        else -> s.totalSteps to R.string.step_foresight
    }
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(title)) },
                    navigationIcon = { IconButton(onClick = { leaving = true }) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.session_leave_cd)) } },
                    actions = {
                        val stepCd = stringResource(R.string.step_of, stepNo, s.totalSteps)
                        Text(stringResource(R.string.session_progress, stepNo, s.totalSteps), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 16.dp).semantics { contentDescription = stepCd })
                    },
                )
                LinearProgressIndicator(progress = { (stepNo - 0.5f) / s.totalSteps }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                s.loading -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(); Text(stringResource(R.string.session_loading), modifier = Modifier.padding(top = 16.dp))
                }
                s.step == SessionStep.YESTERDAY -> YesterdayStep(s, vm, snackbar)
                s.step == SessionStep.RECHECK -> RecheckStep(s, vm, snackbar)
                s.step == SessionStep.TODAY -> TodayStep(s, vm, snackbar, onContinue = {
                    when {
                        s.plan.hasWrites && vm.ui.value.tooFull() -> tooMuch = true          // D-74
                        s.plan.hasWrites -> startWrite()
                        else -> vm.continueChanged()
                    }
                })
                s.step == SessionStep.MINIMAL -> MinimalStep(s, vm, snackbar, onWrite = ::startWrite)
                s.step == SessionStep.FORESIGHT -> ForesightStep(s, vm, snackbar, onNewTask)
                else -> {}
            }
        }
    }

    // D-122: after the third "Not today" within 14 days
    s.askMissing?.let { id -> s.tasks[id] }?.let { t ->
        de.kronhardt.vorsatz.tasks.WhatsMissingSheet(t, afterNotToday = true, onDismiss = vm::dismissMissing,
            onHelp = { vm.applyHelp(t.id, it) }, onBreakdown = { vm.missingBreakdown(t.id) })
    }
    if (tooMuch) AlertDialog(
        onDismissRequest = { tooMuch = false },
        title = { Text(stringResource(R.string.too_much_title)) },
        text = { Text(stringResource(if (s.evening) R.string.too_much_body_tomorrow else R.string.too_much_body)) },
        confirmButton = { TextButton(onClick = { tooMuch = false; startWrite() }) { Text(stringResource(R.string.too_much_keep)) } },
        dismissButton = { TextButton(onClick = { tooMuch = false }) { Text(stringResource(R.string.too_much_change)) } },
    )

    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(R.string.session_leave_title)) },
        text = { Text(stringResource(R.string.session_leave_body)) },
        confirmButton = { TextButton(onClick = { leaving = false; onClose() }) { Text(stringResource(R.string.session_leave)) } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.session_stay)) } },
    )

    when (write) {
        WriteStage.CHOOSE -> AlertDialog(
            onDismissRequest = { write = WriteStage.NONE },
            title = { Text(stringResource(R.string.choose_calendar_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.choose_calendar_body))
                    s.writeTargets.forEach { cal ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(chosen?.id == cal.id, role = Role.RadioButton) { chosen = cal },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = chosen?.id == cal.id, onClick = null)
                            Text(de.kronhardt.vorsatz.calendar.WriteTarget.label(cal), modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(enabled = chosen != null, onClick = { chosen?.let { vm.rememberWriteTarget(it.id) }; write = WriteStage.CONFIRM }) { Text(stringResource(R.string.next)) } },
            dismissButton = { TextButton(onClick = { write = WriteStage.NONE }) { Text(stringResource(R.string.cancel)) } },
        )
        WriteStage.CONFIRM -> {
            val target = chosen
            val items = s.plan.newBlocks.sortedBy { it.start }
            val changedItems = s.plan.changedBlocks.sortedBy { it.start }
            val time = rememberTimeFormatter(s.zone)
            if ((target == null && items.isNotEmpty()) || !s.plan.hasWrites) write = WriteStage.NONE
            else AlertDialog(
                onDismissRequest = { write = WriteStage.NONE },
                icon = { Icon(painterResource(R.drawable.ic_event), contentDescription = null) },
                title = {
                    Text(if (items.isNotEmpty() && target != null) pluralStringResource(R.plurals.write_title, items.size, items.size, de.kronhardt.vorsatz.calendar.WriteTarget.label(target))
                         else stringResource(R.string.write_changes_title))
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items.forEach { p ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(time(p.start), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(56.dp))
                                Text("${vm.blockTitle(p)} (${TaskFormat.duration(c, p.durationMin.toInt())})", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        // D-73: what changes for blocks already in the calendar
                        changedItems.forEach { p ->
                            Text(stringResource(R.string.write_moved, vm.blockTitle(p), time(p.start), TaskFormat.duration(c, p.durationMin.toInt())), style = MaterialTheme.typography.bodyMedium)
                        }
                        s.plan.removed.forEach { p -> Text(stringResource(R.string.write_removed, vm.blockTitle(p)), style = MaterialTheme.typography.bodyMedium) }
                        Text(stringResource(R.string.write_reminder, SessionViewModel.REMINDER_MIN), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                        // a wrong pick must have a way back (user feedback on M5)
                        if (items.isNotEmpty() && s.writeTargets.size > 1) TextButton(onClick = { write = WriteStage.CHOOSE }, modifier = Modifier.padding(top = 4.dp)) {
                            Text(stringResource(R.string.write_other_calendar))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { write = WriteStage.NONE; vm.writeAccepted(target) }) { Text(stringResource(R.string.add)) } },
                dismissButton = { TextButton(onClick = { write = WriteStage.NONE }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        WriteStage.NO_TARGET -> AlertDialog(
            onDismissRequest = { write = WriteStage.NONE },
            title = { Text(stringResource(R.string.no_target_title)) }, text = { Text(stringResource(R.string.no_target_body)) },
            confirmButton = { TextButton(onClick = { write = WriteStage.NONE }) { Text(stringResource(R.string.ok)) } },
        )
        WriteStage.DENIED -> AlertDialog(
            onDismissRequest = { write = WriteStage.NONE },
            text = { Text(stringResource(R.string.write_permission_denied)) },
            confirmButton = {
                TextButton(onClick = {
                    write = WriteStage.NONE
                    c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null)))
                }) { Text(stringResource(R.string.open_app_settings)) }
            },
            dismissButton = { TextButton(onClick = { write = WriteStage.NONE }) { Text(stringResource(R.string.cancel)) } },
        )
        WriteStage.NONE -> {}
    }
}

/** Snackbars sit above the step's bottom bar, never over Continue/Done (user feedback on M4). */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.StepSnackbar(state: SnackbarHostState) {
    SnackbarHost(state, Modifier.align(Alignment.BottomCenter))
}

// ---------------------------------------------------------------- today step

@Composable
private fun TodayStep(s: SessionUi, vm: SessionViewModel, snackbar: SnackbarHostState, onContinue: () -> Unit) {
    val c = LocalContext.current
    val time = rememberTimeFormatter(s.zone)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    var showAside by remember { mutableStateOf(false) }
    var nofitTap by remember { mutableStateOf<Long?>(null) }
    var eventTap by remember { mutableStateOf<EventInstance?>(null) }
    var blockTap by remember { mutableStateOf<PlanItem?>(null) }
    var suggestionTap by remember { mutableStateOf<PlanItem?>(null) }
    var armed by remember { mutableStateOf(false) }

    // the grid opens scrolled to "now" (FR-PLN-3); D-111: planning another day (tomorrow, in the evening), "now" lies
    // before the grid, so it opens at the start of the day window (e.g. 8:00), never at 00:00
    LaunchedEffect(s.grid) {
        val g = s.grid ?: return@LaunchedEffect
        val anchor = if (s.now.isAfter(g.start) && s.now.isBefore(g.end)) s.now else (s.window?.start ?: g.start)
        val min = Duration.between(g.start, maxOf(g.start, minOf(anchor, g.end))).toMinutes()
        scroll.scrollTo(with(density) { ((min * DP_PER_MIN).dp - 48.dp).coerceAtLeast(0.dp).roundToPx() })
    }

    // D-110: the part of the grid on screen; a new suggestion goes there if it fits, otherwise the grid scrolls to it
    val pxPerMin = with(density) { DP_PER_MIN.dp.toPx() }
    fun view(): de.kronhardt.vorsatz.engine.Interval? {
        val g = s.grid ?: return null
        if (scroll.viewportSize <= 0) return null
        val from = g.start.plusSeconds((scroll.value / pxPerMin * 60).toLong())
        val to = minOf(g.end, from.plusSeconds((scroll.viewportSize / pxPerMin * 60).toLong()))
        return if (to.isAfter(from)) de.kronhardt.vorsatz.engine.Interval(from, to) else null
    }
    var revealNew by remember { mutableStateOf(false) }
    LaunchedEffect(s.plan.nextId) {
        if (!revealNew) return@LaunchedEffect
        revealNew = false
        val g = s.grid ?: return@LaunchedEffect
        val item = s.plan.proposals.find { it.id == s.plan.nextId - 1 } ?: return@LaunchedEffect
        val v = view() ?: return@LaunchedEffect
        val end = item.start.plusSeconds(maxOf(item.durationMin, s.config.visualMinMin) * 60)
        if (item.start.isBefore(v.start) || end.isAfter(v.end)) {
            val min = Duration.between(g.start, item.start).toMinutes()
            scroll.animateScrollTo(with(density) { ((min * DP_PER_MIN).dp - 48.dp).coerceAtLeast(0.dp).roundToPx() })
        }
    }

    fun why(p: PlanItem): String {
        val t = s.tasks[p.taskId] ?: return ""
        // D-122: what the user noted to help (why it matters, what to do alongside) says more than the rule
        listOfNotNull(t.whyNote?.let { c.getString(R.string.help_why, it) }, t.withNote?.let { c.getString(R.string.help_with, it) })
            .takeIf { it.isNotEmpty() && p.kind != BlockKind.PLAN }?.let { return it.joinToString(" · ") }
        return when {
            p.kind == BlockKind.PLAN -> c.getString(R.string.why_planning)
            t.recurrenceKind != RecurrenceKind.NONE && t.nextDueDate != null ->
                if (t.nextDueDate.isAfter(s.day)) c.getString(R.string.why_due_on, TaskFormat.relative(c, t.nextDueDate, s.realToday)) else c.getString(R.string.why_due)
            t.deadline != null -> c.getString(R.string.why_deadline, TaskFormat.relative(c, t.deadline, s.realToday))
            else -> c.getString(R.string.why_list)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // D-90: wraps with a large font instead of squeezing the heading
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.Bottom) {
                Text(stringResource(if (s.evening) R.string.tomorrow_heading else R.string.today_heading), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.a11yHeading().padding(end = 12.dp))
                Text(stringResource(R.string.today_sub, TaskFormat.fullDate(s.day)), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Bottom))
            }
            val allDay = s.events.filter { it.allDay }
            if (allDay.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                allDay.forEach { e ->
                    Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), onClick = { eventTap = e }) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_event), null, Modifier.size(18.dp))
                            Text(e.title ?: stringResource(R.string.no_title), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            // D-114: the learned number of suggestions, stated (disclosure, §5.5); Settings turns it off
            s.pace?.let { p -> Text(stringResource(R.string.pace_line, s.config.maxSuggestions, p.days), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            // D-129: a lighter day, set in the look-ahead, stated like the pace
            s.lightFor?.let { Text(stringResource(R.string.light_day_line, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.window != null) AssistChip(onClick = { revealNew = true; vm.more(view()) }, label = { Text(stringResource(R.string.chip_suggestion)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp)) })
                if (s.plan.setAside.isNotEmpty()) AssistChip(onClick = { showAside = true }, label = { Text(stringResource(R.string.chip_set_aside, s.plan.setAside.size)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_inventory), null, Modifier.size(18.dp)) })
                AssistChip(onClick = { openCalendarAt(c, s.now) }, label = { Text(stringResource(R.string.chip_calendar)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_open_in_new), null, Modifier.size(18.dp)) })
                if (!s.evening) AssistChip(onClick = vm::openMinimal, label = { Text(stringResource(R.string.chip_minimal)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_looks_one), null, Modifier.size(18.dp)) })
            }
            // D-94: every task that fits nowhere today, with its length; tap for what to do about it
            if (s.plan.nofit.any { it in s.tasks }) {
                Text(stringResource(R.string.nofit_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.plan.nofit.forEach { id ->
                        val t = s.tasks[id] ?: return@forEach
                        AssistChip(onClick = { nofitTap = id }, label = {
                            Text(listOfNotNull(t.title, t.estimateMin?.let { TaskFormat.duration(c, it) }).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        })
                    }
                }
            }
            if (s.window == null) Text(stringResource(R.string.window_over), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.weight(1f).padding(top = 8.dp)) {
            DayGrid(s, vm, scroll, ::why, onEventTap = { eventTap = it }, onBlockTap = { blockTap = it }, onSuggestionTap = { suggestionTap = it })
            StepSnackbar(snackbar)
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            // D-92: Undo steps back through the changes of this step, latest first
            s.undoLabel?.let { last ->
                val cd = stringResource(R.string.undo_cd, last)
                androidx.compose.material3.OutlinedIconButton(onClick = vm::undo, modifier = Modifier.padding(end = 8.dp)
                    .semantics { contentDescription = cd }) {
                    Icon(painterResource(R.drawable.ic_undo), null)
                }
            }
            Box(Modifier.weight(1f)) {
                when {
                    s.plan.hasWrites -> Text(listOfNotNull(
                            s.plan.newBlocks.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.new_blocks, it, it) },
                            s.plan.changedBlocks.size.takeIf { it > 0 }?.let { stringResource(R.string.changes_count, it) },
                            s.plan.removed.size.takeIf { it > 0 }?.let { stringResource(R.string.removed_count, it) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    s.changed -> Text(stringResource(R.string.changed_in_calendar), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // FR-PLN-6 (b): a deliberate two-step confirmation, never preselected (FR-UI-4)
                    armed -> FilledTonalButton(onClick = { armed = false; vm.confirmUnchanged() }) {
                        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.stays_same_confirm))
                    }
                    else -> OutlinedButton(onClick = { armed = true }) { Text(stringResource(if (s.evening) R.string.stays_same_tomorrow else R.string.stays_same)) }
                }
            }
            Button(onClick = onContinue, enabled = s.canContinue, modifier = Modifier.padding(start = 8.dp)) { Text(stringResource(R.string.continue_)) }
        }
    }

    nofitTap?.let { id ->
        val t = s.tasks[id]
        if (t == null) { nofitTap = null; return@let }
        val free = remember(id, s.plan) { vm.longestFree() }
        val canShorten = free >= PlanOps.MIN_BLOCK_MIN
        AlertDialog(
            onDismissRequest = { nofitTap = null },
            title = { Text(stringResource(R.string.nofit_title, t.title)) },
            text = {
                Text(if (canShorten) stringResource(R.string.nofit_body, t.estimateMin?.let { TaskFormat.duration(c, it) } ?: "?", TaskFormat.duration(c, free.toInt()))
                     else stringResource(R.string.nofit_body_none))
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { nofitTap = null; vm.breakDown(id) }) { Text(stringResource(R.string.breakdown_title)) }
                    if (canShorten) TextButton(onClick = { nofitTap = null; vm.placeShorter(id) }) {
                        Text(stringResource(R.string.nofit_shorter, TaskFormat.duration(c, (minOf(free, (t.estimateMin ?: 0).toLong()) / 5 * 5).toInt())))
                    }
                    TextButton(onClick = { nofitTap = null }) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
    }

    if (showAside) AlertDialog(
        onDismissRequest = { showAside = false },
        icon = { Icon(painterResource(R.drawable.ic_inventory), null) },
        title = { Text(stringResource(R.string.set_aside_title)) },
        text = {
            Column {
                s.plan.setAside.forEach { id ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.tasks[id]?.title.orEmpty(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        FilledTonalButton(onClick = { revealNew = true; vm.bringBack(id, view()) }) { Text(stringResource(R.string.bring_back)) }
                    }
                }
                Text(stringResource(R.string.set_aside_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { showAside = false }) { Text(stringResource(R.string.close)) } },
    )
    LaunchedEffect(s.plan.setAside.isEmpty()) { if (s.plan.setAside.isEmpty()) showAside = false }

    eventTap?.let { e ->
        val cal = s.calendars.find { it.id == e.calendarId }
        AlertDialog(
            onDismissRequest = { eventTap = null },
            title = { Text(e.title ?: stringResource(R.string.no_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(listOfNotNull(
                        if (e.allDay) stringResource(R.string.all_day) else stringResource(R.string.event_time_range, time(e.begin), time(e.end)),
                        cal?.displayName,
                    ).joinToString(" · "))
                    // D-105: an event one only wants to know about can give its time to the plan
                    val current = s.events.find { it.instanceKey == e.instanceKey } ?: e
                    if (!current.allDay && !current.showsAsFree && !current.declined)
                        de.kronhardt.vorsatz.today.UnlockEventRow(current.unlocked) { on -> vm.setEventUnlocked(e.eventId, on) }
                }
            },
            confirmButton = { TextButton(onClick = { eventTap = null }) { Text(stringResource(R.string.close)) } },
            dismissButton = { TextButton(onClick = { eventTap = null; openEvent(c, e.eventId) }) { Text(stringResource(R.string.edit_in_calendar)) } },
        )
    }

    // D-99: a suggestion can be moved with buttons before it's added, like an added block (no dragging needed)
    suggestionTap?.let { tapped ->
        val p = s.plan.proposals.find { it.id == tapped.id }
        if (p == null) { suggestionTap = null; return@let }
        AlertDialog(
            onDismissRequest = { suggestionTap = null },
            title = { Text(vm.blockTitle(p)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.event_time_range, time(p.start), time(p.end)) + " · " + TaskFormat.duration(c, p.durationMin.toInt()),
                        modifier = Modifier.a11yLive())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        androidx.compose.material3.AssistChip(onClick = { vm.nudge(p.id, -1) }, label = { Text(stringResource(R.string.a11y_earlier)) })
                        androidx.compose.material3.AssistChip(onClick = { vm.nudge(p.id, 1) }, label = { Text(stringResource(R.string.a11y_later)) })
                    }
                    Text(stringResource(R.string.suggestion_hint), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { Button(onClick = { suggestionTap = null; vm.accept(p.id) }) { Text(stringResource(R.string.add)) } },
            dismissButton = { TextButton(onClick = { suggestionTap = null; vm.reject(p.id) }) { Text(stringResource(R.string.not_today)) } },
        )
    }

    blockTap?.let { tapped ->
        val p = s.plan.accepted.find { it.id == tapped.id } ?: tapped
        AlertDialog(
            onDismissRequest = { blockTap = null },
            title = { Text(vm.blockTitle(p)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.event_time_range, time(p.start), time(p.end)) + " · " + TaskFormat.duration(c, p.durationMin.toInt()),
                        modifier = Modifier.a11yLive())
                    // D-90: everything dragging does, also as buttons (no fine motor control or screen reader needed)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        androidx.compose.material3.AssistChip(onClick = { vm.nudge(p.id, -1) }, label = { Text(stringResource(R.string.a11y_earlier)) })
                        androidx.compose.material3.AssistChip(onClick = { vm.nudge(p.id, 1) }, label = { Text(stringResource(R.string.a11y_later)) })
                        androidx.compose.material3.AssistChip(onClick = { vm.resizeBy(p.id, -5) }, label = { Text(stringResource(R.string.a11y_shorter)) })
                        androidx.compose.material3.AssistChip(onClick = { vm.resizeBy(p.id, 5) }, label = { Text(stringResource(R.string.a11y_longer)) })
                    }
                    Text(stringResource(R.string.block_hint), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { blockTap = null }) { Text(stringResource(R.string.keep)) } },
            dismissButton = { TextButton(onClick = { blockTap = null; vm.unaccept(p.id) }) {
                Text(stringResource(if (p.committed != null) R.string.remove_from_calendar else R.string.remove_from_plan)) } },
        )
    }
}

private fun openCalendarAt(c: android.content.Context, at: Instant) {
    val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").also { ContentUris.appendId(it, at.toEpochMilli()) }.build()
    try { c.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: ActivityNotFoundException) { }
}

private fun openEvent(c: android.content.Context, eventId: Long) {
    try { c.startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId))) } catch (_: ActivityNotFoundException) { }
}

// ---------------------------------------------------------------- minimal mode

@Composable
private fun MinimalStep(s: SessionUi, vm: SessionViewModel, snackbar: SnackbarHostState, onWrite: () -> Unit) {
    val c = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.minimal_q), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.a11yHeading())
            Text(stringResource(R.string.minimal_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            s.minimalCandidates.forEach { cand ->
                val t = s.tasks[cand.taskId] ?: return@forEach
                val title = de.kronhardt.vorsatz.planning.BlockFormat.title(t.title, cand.kind, stringResource(R.string.plan_prefix))
                Choice(s.minimalPick == MinimalPick.Task(cand.taskId), title, TaskFormat.duration(c, cand.durationMin)) { vm.pickMinimal(MinimalPick.Task(cand.taskId)) }
            }
            Choice(s.minimalPick == MinimalPick.None, stringResource(R.string.minimal_none), null) { vm.pickMinimal(MinimalPick.None) }
        }
        StepSnackbar(snackbar)
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = vm::fullPlanning) { Text(stringResource(R.string.full_planning)) }
            Spacer(Modifier.weight(1f))
            Button(onClick = { if (vm.continueMinimal()) onWrite() }, enabled = s.minimalPick != null) { Text(stringResource(R.string.continue_)) }
        }
    }
}

@Composable
private fun Choice(selected: Boolean, title: String, sub: String?, onClick: () -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick),
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Column(Modifier.padding(start = 16.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------------------------------------------------------- foresight (FR-PLN-7)

@Composable
private fun ForesightStep(s: SessionUi, vm: SessionViewModel, snackbar: SnackbarHostState, onNewTask: (TaskDraft) -> Unit) {
    val c = LocalContext.current
    val list = rememberLazyListState()
    var reachedEnd by rememberSaveable { mutableStateOf(false) }
    val atEnd by remember { derivedStateOf { !list.canScrollForward } }
    LaunchedEffect(atEnd, s.foresight) { if (atEnd && s.foresight.isNotEmpty()) reachedEnd = true }
    val canFinish = reachedEnd && (s.quiz == null || s.quizSolved)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(if (s.evening) R.string.foresight_q_evening else R.string.foresight_q), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.a11yHeading())
                    Text(stringResource(R.string.foresight_sub), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (s.foresight.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            s.foresight.forEachIndexed { i, d ->
                if (i > 0) item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
                item { ForesightSection(s, d, vm, onNewTask) }
            }
            // D-72: one question at the end makes the dates actually read
            s.quiz?.let { q -> item { QuizCard(s, q, vm) } }
        }
        StepSnackbar(snackbar)
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(when {
                    canFinish -> ""
                    s.quiz != null && reachedEnd -> stringResource(R.string.quiz_hint)
                    else -> stringResource(R.string.scroll_to_finish)
                }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Button(onClick = vm::finish, enabled = canFinish) { Text(stringResource(R.string.done)) }
        }
    }
}

@Composable
private fun ForesightSection(s: SessionUi, d: ForesightDay, vm: SessionViewModel, onNewTask: (TaskDraft) -> Unit) {
    val c = LocalContext.current
    val time = rememberTimeFormatter(s.zone)
    var buffering by remember { mutableStateOf<EventInstance?>(null) }
    buffering?.let { e -> BufferDialog(e, onDismiss = { buffering = null }, onAdd = { before, min -> buffering = null; vm.addBuffer(e, before, min) }) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.padding(top = 8.dp)) {
            Text(offsetLabel(d.offsetDays, s.evening), style = MaterialTheme.typography.titleMedium)
            Text(TaskFormat.fullDate(d.date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        d.lightFor?.let { Text(stringResource(R.string.light_day_mark, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (d.events.isEmpty()) Text(stringResource(R.string.foresight_nothing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        d.events.forEach { e ->
            val bg = if (e.blocksTime) calendarTint(e.color) else MaterialTheme.colorScheme.surface
            val fg = if (e.blocksTime) textOnCalendarTint(bg) else MaterialTheme.colorScheme.onSurface
            val title = e.title ?: stringResource(R.string.no_title)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (e.allDay) stringResource(R.string.all_day) else time(e.begin), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(scaledWithFont(56.dp)))
                Surface(Modifier.weight(1f), shape = RoundedCornerShape(10.dp), color = bg,
                    border = if (e.blocksTime) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Text(title, style = MaterialTheme.typography.bodyMedium, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
                // D-129: what to do about it: a prep task, a buffer around it, or a lighter day before/after
                var menu by remember { mutableStateOf(false) }
                // a buffer Vorsatz wrote has nothing to prepare
                val bufferPrefix = stringResource(R.string.buffer_title, "")
                if (!title.startsWith(bufferPrefix)) Box {
                    IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.ic_add_task), stringResource(R.string.foresight_actions_cd, title)) }
                    androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.foresight_prep)) }, onClick = {
                            menu = false
                            onNewTask(TaskDraft(
                                title = c.getString(R.string.prep_title, title), deadline = d.date,
                                deadlineTime = if (e.allDay) null else e.begin.atZone(s.zone).toLocalTime(), prepForEventId = e.eventId,
                            ))
                        })
                        if (!e.allDay) androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.foresight_buffer)) }, onClick = { menu = false; buffering = e })
                        androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.foresight_light_before)) }, onClick = { menu = false; vm.addLightDay(e, d.date, before = true) })
                        androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(R.string.foresight_light_after)) }, onClick = { menu = false; vm.addLightDay(e, d.date, before = false) })
                    }
                }
            }
        }
        if (d.due.isNotEmpty()) Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_flag), null, Modifier.size(18.dp))
                    Text(stringResource(R.string.due_by_then), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 6.dp))
                }
                d.due.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${t.title} · ${TaskFormat.relative(c, t.deadline!!, s.realToday)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        // D-129: do it on the day being planned instead
                        TextButton(onClick = { vm.bringForward(t) }) { Text(stringResource(if (s.evening) R.string.bring_forward_tomorrow else R.string.bring_forward)) }
                    }
                }
            }
        }
        TextButton(onClick = { onNewTask(TaskDraft(deadline = d.date)) }) {
            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.task_for_day))
        }
    }
}

/** D-129: a buffer before or after an appointment: which side, how long. */
@Composable
private fun BufferDialog(e: EventInstance, onDismiss: () -> Unit, onAdd: (Boolean, Long) -> Unit) {
    var before by remember { mutableStateOf(true) }
    var minutes by remember { mutableStateOf(30L) }
    val c = LocalContext.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.buffer_dialog_title, e.title ?: stringResource(R.string.no_title))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(true, false).forEachIndexed { i, b ->
                        SegmentedButton(selected = before == b, onClick = { before = b },
                            shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(i, 2)) {
                            Text(stringResource(if (b) R.string.buffer_before else R.string.buffer_after))
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15L, 30L, 60L, 120L).forEach { m ->
                        androidx.compose.material3.FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text(TaskFormat.duration(c, m.toInt())) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(before, minutes) }) { Text(stringResource(R.string.buffer_add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------------------------------------------------------------- end note (FR-PLN-12, D-50)

@Composable
private fun DoneNote(s: SessionUi, onClose: () -> Unit, returnLabel: String?, onContinueTo: () -> Unit) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            de.kronhardt.vorsatz.ui.AnimatedBrandMark(96, decorative = true)
            Text(stringResource(if (s.evening) R.string.done_title_evening else R.string.done_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.a11yHeading().a11yLive(), textAlign = TextAlign.Center)
            Text(
                when {
                    s.written > 0 -> pluralStringResource(R.plurals.done_blocks, s.written, s.written)
                    s.result == TodayResult.CONFIRMED_UNCHANGED -> stringResource(R.string.done_confirmed)
                    else -> stringResource(R.string.done_changed)
                } + if (s.evening) " " + stringResource(R.string.done_evening_sub) else "",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
        // FR-PLN-12: back to where the user came from (the intercepted app), otherwise just close
        if (returnLabel != null) Button(onClick = onContinueTo, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(stringResource(R.string.done_continue, returnLabel)) }
        else Button(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(stringResource(R.string.close)) }
    }
}

// ---------------------------------------------------------------- re-check (FR-PLN-10, prototype "s_recheck")

@Composable
private fun RecheckStep(s: SessionUi, vm: SessionViewModel, snackbar: SnackbarHostState) {
    val time = rememberTimeFormatter(s.zone)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                item {
                    Text(stringResource(R.string.recheck_q), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.a11yHeading())
                    Text(stringResource(R.string.recheck_sub, TaskFormat.fullDate(s.day)), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                }
                if (s.events.isEmpty()) item { Text(stringResource(R.string.foresight_nothing), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                s.events.sortedWith(compareByDescending<EventInstance> { it.allDay }.thenBy { it.begin }).forEach { e ->
                    item {
                        val planned = e.eventId in s.plannedEventIds
                        val bg = when { planned -> MaterialTheme.colorScheme.tertiaryContainer; e.blocksTime -> calendarTint(e.color); else -> MaterialTheme.colorScheme.surface }
                        val fg = when { planned -> MaterialTheme.colorScheme.onTertiaryContainer; e.blocksTime -> textOnCalendarTint(bg); else -> MaterialTheme.colorScheme.onSurface }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp).semantics(mergeDescendants = true) {}) {
                            Text(if (e.allDay) stringResource(R.string.all_day) else time(e.begin), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(scaledWithFont(64.dp)))
                            Surface(Modifier.weight(1f), shape = RoundedCornerShape(10.dp), color = bg,
                                border = if (e.blocksTime || planned) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                // D-90: not by colour alone
                                Text((e.title ?: stringResource(R.string.no_title)) + if (planned) " · " + stringResource(R.string.planned_label) else "",
                                    style = MaterialTheme.typography.bodyMedium, color = fg, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                            }
                        }
                    }
                }
            }
            StepSnackbar(snackbar)
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = vm::recheckEdit) { Text(stringResource(R.string.recheck_edit)) }
            Spacer(Modifier.weight(1f))
            Button(onClick = vm::recheckOk) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.recheck_ok))
            }
        }
    }
}

// ---------------------------------------------------------------- Yesterday card (FR-PLN-2, prototype "s_yesterday")

@Composable
private fun YesterdayStep(s: SessionUi, vm: SessionViewModel, snackbar: SnackbarHostState) {
    val blocks = s.yesterday
    val count = { o: de.kronhardt.vorsatz.data.BlockOutcome -> blocks.count { it.outcome == o } }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Text(stringResource(R.string.yesterday_q), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.a11yHeading()) }
                item {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            // neutral counts, no failure colors (§5.4)
                            Text(listOfNotNull(
                                pluralStringResource(R.plurals.yesterday_planned, blocks.size, blocks.size),
                                stringResource(R.string.yesterday_done, count(de.kronhardt.vorsatz.data.BlockOutcome.DONE)),
                                count(de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL).takeIf { it > 0 }?.let { stringResource(R.string.yesterday_partly, it) },
                                count(de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE).takeIf { it > 0 }?.let { stringResource(R.string.yesterday_not_done, it) },
                                count(de.kronhardt.vorsatz.data.BlockOutcome.NONE).takeIf { it > 0 }?.let { stringResource(R.string.yesterday_open, it) },
                            ).joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                            if (s.yesterdayEmergency > 0) Text(stringResource(R.string.yesterday_emergency, s.yesterdayEmergency),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                blocks.forEach { b -> item(key = b.id) { YesterdayRow(b, vm, s.tasks[b.taskId]?.leftMin) } }
                item {
                    Text(stringResource(R.string.yesterday_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            StepSnackbar(snackbar)
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Spacer(Modifier.weight(1f))
            Button(onClick = { vm.yesterdayContinue() }) { Text(stringResource(R.string.continue_)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YesterdayRow(b: de.kronhardt.vorsatz.data.PlannedBlockEntity, vm: SessionViewModel, leftMin: Int?) {
    val outcomes = listOf(
        de.kronhardt.vorsatz.data.BlockOutcome.DONE to R.string.outcome_done,
        de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL to R.string.outcome_partly,
        de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE to R.string.outcome_not_done,
    )
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(b.title, style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                outcomes.forEach { (o, label) ->
                    androidx.compose.material3.FilterChip(
                        selected = b.outcome == o, onClick = { vm.answerYesterday(b.id, o) },
                        label = { Text(stringResource(label)) },
                        leadingIcon = if (b.outcome == o) { { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)) } } else null,
                    )
                }
            }
            // D-112: Partly asks what's left, as everywhere else (never required)
            if (b.kind == "FULL" && b.outcome == de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL) {
                val c = LocalContext.current
                var typing by remember { mutableStateOf(false) }
                Text(stringResource(R.string.left_custom), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120).forEach { m ->
                        androidx.compose.material3.FilterChip(selected = leftMin == m, onClick = { vm.yesterdayLeft(b.taskId, m) },
                            label = { Text(TaskFormat.duration(c, m)) })
                    }
                    val custom = leftMin?.takeIf { it !in listOf(15, 30, 60, 120) }
                    androidx.compose.material3.FilterChip(selected = custom != null, onClick = { typing = true },
                        label = { Text(custom?.let { TaskFormat.duration(c, it) } ?: stringResource(R.string.left_other)) })
                }
                if (typing) de.kronhardt.vorsatz.tasks.CustomLengthDialog(initial = leftMin, onDismiss = { typing = false }, title = R.string.left_custom) { m ->
                    typing = false; vm.yesterdayLeft(b.taskId, m)
                }
            }
            // D-96: optional "compared to the plan?" for Done (FR-MON-2), never required
            if (b.kind == "FULL" && b.outcome == de.kronhardt.vorsatz.data.BlockOutcome.DONE) {
                val planned = java.time.Duration.between(b.start, b.end).toMinutes().toInt()
                val current = de.kronhardt.vorsatz.monitor.Timing.of(planned, b.actualMin)
                Text(stringResource(R.string.yesterday_took), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        de.kronhardt.vorsatz.monitor.Timing.SHORTER to R.string.timing_shorter,
                        de.kronhardt.vorsatz.monitor.Timing.AS_PLANNED to R.string.timing_as_planned,
                        de.kronhardt.vorsatz.monitor.Timing.LONGER to R.string.timing_longer,
                    ).forEach { (t, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = current == t, onClick = { vm.yesterdayActual(b.id, if (current == t) null else t.minutes(planned)) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun offsetLabel(days: Int, evening: Boolean = false): String = when {
    // D-104: planning tomorrow in the evening, "tomorrow" means tomorrow, not the day after the planned day
    evening && days == 1 -> stringResource(R.string.rel_day_after_tomorrow).replaceFirstChar { it.uppercase() }
    evening -> pluralStringResource(R.plurals.weeks_after_tomorrow, days / 7, days / 7)
    days == 1 -> stringResource(R.string.rel_tomorrow).replaceFirstChar { it.uppercase() }
    else -> pluralStringResource(R.plurals.in_weeks, days / 7, days / 7)
}

/** "tomorrow" / "in 2 weeks" inside a sentence (German nouns keep their capital: "in 2 Wochen"). */
@Composable
private fun inPhrase(days: Int, evening: Boolean = false): String = when {
    evening && days == 1 -> stringResource(R.string.rel_day_after_tomorrow)
    evening -> pluralStringResource(R.plurals.weeks_after_tomorrow_phrase, days / 7, days / 7)
    days == 1 -> stringResource(R.string.rel_tomorrow)
    else -> pluralStringResource(R.plurals.in_weeks_phrase, days / 7, days / 7)
}

/** The look-ahead quiz (D-72): neutral wording; a wrong answer just brings another event. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuizCard(s: SessionUi, q: ForesightQuiz.Question, vm: SessionViewModel) {
    OutlinedCard(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.quizSolved) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.quiz_right, q.title, inPhrase(q.offsetDays, s.evening)), style = MaterialTheme.typography.titleSmall, modifier = Modifier.a11yLive())
                }
            } else {
                Text(stringResource(R.string.quiz_q, q.title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.a11yLive())
                if (s.quizMissed) Text(stringResource(R.string.quiz_other), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.a11yLive())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.foresight.map { it.offsetDays }.forEach { off ->
                        androidx.compose.material3.SuggestionChip(onClick = { vm.answerQuiz(off) }, label = { Text(offsetLabel(off, s.evening)) })
                    }
                }
            }
        }
    }
}
