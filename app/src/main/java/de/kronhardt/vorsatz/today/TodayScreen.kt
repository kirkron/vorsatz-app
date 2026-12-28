package de.kronhardt.vorsatz.today

import de.kronhardt.vorsatz.ui.scaledWithFont
import de.kronhardt.vorsatz.ui.TabTopBar
import de.kronhardt.vorsatz.ui.rememberTabScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.ui.calendarTint
import de.kronhardt.vorsatz.ui.rememberTimeFormatter
import de.kronhardt.vorsatz.ui.textOnCalendarTint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** M1: today's agenda across all visible device calendars (Google + Exchange …). Read-only (D-40). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(state: TodayState, a: TodayActions, snackbar: androidx.compose.material3.SnackbarHostState) {
    val dateText = remember(state.day) { state.day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) }
    val scroll = rememberTabScroll()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            // same header as every tab (D-61); the date is the first line of the content
            TabTopBar(stringResource(R.string.today_title), scroll)
        },
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.today_loading), modifier = Modifier.padding(top = 16.dp))
                }
                state.error != null -> Text(stringResource(R.string.today_error, state.error), modifier = Modifier.padding(24.dp))
                else -> Agenda(state, dateText, a)
            }
        }
    }
}

@Composable
private fun Agenda(state: TodayState, dateText: String, a: TodayActions) {
    var editing by remember { mutableStateOf<de.kronhardt.vorsatz.data.PlannedBlockEntity?>(null) }
    editing?.let { b -> BlockEditDialog(b, state.zone, a, onDismiss = { editing = null }) }
    var eventTap by remember { mutableStateOf<String?>(null) }
    eventTap?.let { key -> state.events.find { it.instanceKey == key }?.let { e -> EventDialog(e, state, a, onDismiss = { eventTap = null }) } }
    val allDay = state.events.filter { it.allDay }
    val timed = state.events.filterNot { it.allDay }
    val time = rememberTimeFormatter(state.zone)
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(dateText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (state.lockHint != LockHint.NONE) item { LockHintCard(state, time, a) }
        else state.serviceOffSince?.let { since ->
            item {
                // FR-LCK-7: neutral, once; never nags
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.service_off_notice, time(since)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        androidx.compose.material3.TextButton(onClick = a.onTurnOnBlocker) { Text(stringResource(R.string.service_off_turn_on)) }
                    }
                }
            }
        }
        item { PlanCard(state, a.onPlan) }
        state.due?.let { d -> item { DueCard(d, a) } }
        if (state.eveningOffer) item { EveningCard(state, a.onPlanTomorrow) }
        state.calibration?.let { o -> item { CalibrationCard(o, a) } }
        if (state.events.isEmpty() && state.doneWithoutBlock.isEmpty()) item {
            Text(
                stringResource(R.string.today_empty), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp),
            )
        }
        if (allDay.isNotEmpty()) item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // non-interactive (read-only in M1), so a plain outlined label rather than a clickable chip
                allDay.forEach { e ->
                    Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Text(
                            stringResource(R.string.all_day) + " · " + (e.title ?: stringResource(R.string.no_title)),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        // D-130: tasks done without a block sit between the events at the time they were done
        val rows: List<Any> = (timed + state.doneWithoutBlock).sortedBy { r ->
            if (r is EventInstance) r.begin else (r as de.kronhardt.vorsatz.data.TaskEntity).lastCompletedAt
        }
        items(rows, key = { r -> if (r is EventInstance) r.instanceKey else "done-" + (r as de.kronhardt.vorsatz.data.TaskEntity).id }) { r ->
            if (r is EventInstance) {
                val block = state.blocks[r.eventId]
                EventRow(r, time, planned = r.eventId in state.plannedEventIds, block = block,
                    onTap = { if (block != null) editing = block else eventTap = r.instanceKey },
                    onCheck = { block?.let(a.onCheck) })
            } else {
                val t = r as de.kronhardt.vorsatz.data.TaskEntity
                DoneRow(t, time, onTap = { a.onOpenTask(t.id) }, onUncheck = { a.onUncomplete(t) })
            }
        }
    }
}

@Composable
private fun EventRow(
    e: EventInstance, time: (Instant) -> String, planned: Boolean,
    block: de.kronhardt.vorsatz.data.PlannedBlockEntity?, onTap: () -> Unit, onCheck: () -> Unit,
) {
    // blocks written by Vorsatz are "planned": tertiary (brand/STYLEGUIDE.md, orange = planned only)
    val bg = if (planned) MaterialTheme.colorScheme.tertiaryContainer else calendarTint(e.color)
    val fg = if (planned) MaterialTheme.colorScheme.onTertiaryContainer else textOnCalendarTint(bg)
    val shape = RoundedCornerShape(12.dp)
    val range = stringResource(R.string.event_time_range, time(e.begin), time(e.end))
    val notes = buildList {
        if (e.showsAsFree) add(stringResource(R.string.shows_as_free))
        if (e.unlocked) add(stringResource(R.string.event_unlocked_note))
        if (e.declined) add(stringResource(R.string.declined))
        if (planned) add(stringResource(R.string.planned_label))
        if (block?.outcome == de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL) add(stringResource(R.string.partly_done).lowercase())   // D-108
        if (block?.outcome == de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE) add(stringResource(R.string.outcome_not_done).lowercase())   // D-112, neutral
    }
    val done = block?.outcome == de.kronhardt.vorsatz.data.BlockOutcome.DONE
    val partly = block?.outcome == de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(
            time(e.begin),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(scaledWithFont(52.dp)).padding(top = 12.dp),
        )
        val box = Modifier.weight(1f)
            .clip(shape)
            .let { if (e.blocksTime) it.background(bg, shape) else it.border(1.dp, MaterialTheme.colorScheme.outline, shape) }
            .clickable(onClick = onTap)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(e.title, range, notes.joinToString().ifEmpty { null }).joinToString(", ") }
        Column(box) {
            Text(
                e.title ?: stringResource(R.string.no_title),
                style = MaterialTheme.typography.titleSmall,
                color = if (e.blocksTime) fg else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (e.declined || done) TextDecoration.LineThrough else null,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                (listOf(range) + notes).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (e.blocksTime) fg else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // planned blocks can be completed right here (same as answering the check-in "Done", FR-MON-2)
        if (block != null) {
            val title = block.title
            IconButton(onClick = onCheck, modifier = Modifier.padding(top = 4.dp)) {
                Icon(
                    painterResource(when { done -> R.drawable.ic_check_circle; partly -> R.drawable.ic_partly; else -> R.drawable.ic_circle }),
                    contentDescription = stringResource(when { done -> R.string.today_undo_done_cd; partly -> R.string.today_partly_cd; else -> R.string.complete_task }, title),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** D-130: a task done today without a block, at its completion time; the ✓ takes it back. */
@Composable
private fun DoneRow(t: de.kronhardt.vorsatz.data.TaskEntity, time: (Instant) -> String, onTap: () -> Unit, onUncheck: () -> Unit) {
    val at = t.lastCompletedAt ?: return
    val shape = RoundedCornerShape(12.dp)
    val sub = stringResource(R.string.today_done_at, time(at))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Text(time(at), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(scaledWithFont(52.dp)).padding(top = 12.dp))
        Column(
            Modifier.weight(1f).clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).clickable(onClick = onTap)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .semantics(mergeDescendants = true) { contentDescription = t.title + ", " + sub },
        ) {
            Text(t.title, style = MaterialTheme.typography.titleSmall, textDecoration = TextDecoration.LineThrough,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onUncheck, modifier = Modifier.padding(top = 4.dp)) {
            Icon(painterResource(R.drawable.ic_check_circle), contentDescription = stringResource(R.string.today_undo_done_cd, t.title),
                tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Callbacks of the Today tab. */
data class TodayActions(
    val onPlan: () -> Unit,
    val onPlanTomorrow: () -> Unit,
    val onTurnOnBlocker: () -> Unit,
    val onOpenTask: (Long) -> Unit,
    val onOpenEvent: (Long) -> Unit,
    val onCheck: (de.kronhardt.vorsatz.data.PlannedBlockEntity) -> Unit,
    val onCalibrationAccept: (de.kronhardt.vorsatz.monitor.Calibration.Offer) -> Unit,
    val onCalibrationDecline: (de.kronhardt.vorsatz.monitor.Calibration.Offer) -> Unit,
    val onEditBlock: (de.kronhardt.vorsatz.data.PlannedBlockEntity, Instant, Long) -> Unit,
    val onRemoveBlock: (de.kronhardt.vorsatz.data.PlannedBlockEntity) -> Unit,
    /** D-112: Done / Partly / Not done (or taken back) from the block dialog. */
    val onAnswer: (de.kronhardt.vorsatz.data.PlannedBlockEntity, de.kronhardt.vorsatz.data.BlockOutcome) -> Unit = { _, _ -> },
    /** D-105: "I can plan during this" for a calendar event. */
    val onUnlockEvent: (Long, Boolean) -> Unit = { _, _ -> },
    /** D-87 */
    val onSetUpLock: () -> Unit = {},
    val onDismissLockHint: () -> Unit = {},
    /** D-130 */
    val onUncomplete: (de.kronhardt.vorsatz.data.TaskEntity) -> Unit = {},
    /** D-127 */
    val onPlanIn: (DueOffer) -> Unit = {},
    val onDismissDue: (DueOffer) -> Unit = {},
)

/** D-127: a task due today (or on the pre-planned tomorrow) that the plan doesn't have yet. Neutral; "Not now" hides it. */
@Composable
private fun DueCard(d: DueOffer, a: TodayActions) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if (d.tomorrow) R.string.due_card_tomorrow else R.string.due_card_today, d.task.title), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { a.onPlanIn(d) }) { Text(stringResource(if (d.tomorrow) R.string.due_card_add_tomorrow else R.string.due_card_plan_in)) }
                androidx.compose.material3.TextButton(onClick = { a.onDismissDue(d) }) { Text(stringResource(R.string.due_card_not_now)) }
            }
        }
    }
}

/** Tapping a calendar event on Today: when and where, "I can plan during this" (D-105), and open it in the calendar. */
@Composable
private fun EventDialog(e: EventInstance, state: TodayState, a: TodayActions, onDismiss: () -> Unit) {
    val time = rememberTimeFormatter(state.zone)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(e.title ?: stringResource(R.string.no_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(listOfNotNull(stringResource(R.string.event_time_range, time(e.begin), time(e.end)), state.calendarOf(e)?.displayName).joinToString(" · "))
                if (!e.allDay && !e.showsAsFree && !e.declined) UnlockEventRow(e.unlocked) { on -> a.onUnlockEvent(e.eventId, on) }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { onDismiss(); a.onOpenEvent(e.eventId) }) { Text(stringResource(R.string.edit_in_calendar)) } },
    )
}

/**
 * D-105: a switch "I can plan during this" for a calendar event: off by default (an event blocks its time), on for
 * events one only wants to know about. Applies to the event, so to every time a recurring event repeats.
 */
@Composable
fun UnlockEventRow(unlocked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .toggleable(value = unlocked, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.event_unlock), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.event_unlock_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = unlocked, onCheckedChange = null)
    }
}

/** D-87: the lock isn't set up, or the blocker isn't running. Neutral, with "Not now"; Settings → Lock has the same. */
@Composable
private fun LockHintCard(state: TodayState, time: (Instant) -> String, a: TodayActions) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            val setUp = state.lockHint == LockHint.SET_UP
            Text(stringResource(if (setUp) R.string.lock_hint_setup_title else R.string.lock_hint_off_title), style = MaterialTheme.typography.titleMedium)
            Text(
                if (setUp) stringResource(R.string.lock_hint_setup_body)
                else state.serviceOffSince?.let { stringResource(R.string.service_off_notice, time(it)) + " " + stringResource(R.string.lock_hint_off_body) }
                    ?: stringResource(R.string.lock_hint_off_body),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, end = 8.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                androidx.compose.material3.TextButton(onClick = a.onDismissLockHint) { Text(stringResource(R.string.not_now)) }
                androidx.compose.material3.TextButton(onClick = if (setUp) a.onSetUpLock else a.onTurnOnBlocker) {
                    Text(stringResource(if (setUp) R.string.lock_hint_setup_action else R.string.service_off_turn_on))
                }
            }
        }
    }
}

/** Tapping a Vorsatz block on Today (D-73): change start or length, remove it from the calendar, or open its task. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BlockEditDialog(b: de.kronhardt.vorsatz.data.PlannedBlockEntity, zone: java.time.ZoneId, a: TodayActions, onDismiss: () -> Unit) {
    val c = LocalContext.current
    val time = rememberTimeFormatter(zone)
    val origMin = java.time.Duration.between(b.start, b.end).toMinutes()
    var start by remember(b.id) { mutableStateOf(b.start) }
    var minutes by remember(b.id) { mutableStateOf(origMin) }
    var pickTime by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(b.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.ListItem(
                    modifier = Modifier.clickable { pickTime = true },
                    headlineContent = { Text(stringResource(R.string.block_start)) },
                    trailingContent = { Text(time(start), style = MaterialTheme.typography.titleMedium) },
                )
                Text(stringResource(R.string.block_length), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf(15L, 30L, 45L, 60L, 90L, 120L) + origMin).distinct().sorted().forEach { m ->
                        androidx.compose.material3.FilterChip(selected = minutes == m, onClick = { minutes = m },
                            label = { Text(de.kronhardt.vorsatz.tasks.TaskFormat.duration(c, m.toInt())) })
                    }
                }
                // D-112: the same three answers as the check-in, changeable here; tapping the chosen one takes it back.
                // The check circle on the row stays one-tap Done.
                Text(stringResource(R.string.block_answer), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        de.kronhardt.vorsatz.data.BlockOutcome.DONE to R.string.outcome_done,
                        de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL to R.string.outcome_partly,
                        de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE to R.string.outcome_not_done,
                    ).forEach { (o, label) ->
                        val chosen = b.outcome == o
                        androidx.compose.material3.FilterChip(
                            selected = chosen, modifier = Modifier.heightIn(min = 48.dp),
                            onClick = { onDismiss(); a.onAnswer(b, if (chosen) de.kronhardt.vorsatz.data.BlockOutcome.NONE else o) },
                            label = { Text(stringResource(label)) },
                            leadingIcon = if (chosen) { { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)) } } else null,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.TextButton(onClick = { onDismiss(); a.onOpenTask(b.taskId) }) { Text(stringResource(R.string.block_open_task)) }
                    androidx.compose.material3.TextButton(onClick = { onDismiss(); a.onRemoveBlock(b) }) { Text(stringResource(R.string.remove_from_calendar)) }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = start != b.start || minutes != origMin, onClick = { onDismiss(); a.onEditBlock(b, start, minutes) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (pickTime) de.kronhardt.vorsatz.lock.TimeDialog(start.atZone(zone).toLocalTime(), onDismiss = { pickTime = false }) { t ->
        pickTime = false
        start = b.start.atZone(zone).toLocalDate().atTime(t).atZone(zone).toInstant()
    }
}

/** FR-MON-3: the measured ratio, offered once with a choice; never applied silently. */
@Composable
private fun CalibrationCard(o: de.kronhardt.vorsatz.monitor.Calibration.Offer, a: TodayActions) {
    val (from, to) = de.kronhardt.vorsatz.monitor.CheckInRules.example(o.ratio)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.calib_title, from, to), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.calib_body, o.samples), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { a.onCalibrationAccept(o) }) { Text(stringResource(R.string.calib_use)) }
                androidx.compose.material3.TextButton(onClick = { a.onCalibrationDecline(o) }) { Text(stringResource(R.string.calib_not_now)) }
            }
        }
    }
}

/** Plan status card (FR-PLN-14, FR-PLN-8): start a session, or what today's session did. */
@Composable
private fun PlanCard(state: TodayState, onPlan: () -> Unit) {
    val done = state.plannedToday
    // D-64: the brand hero of the main screen: Violet → Dusk with a large, faint leap. Fixed brand colors (both
    // dark), so the content is white in light and dark theme alike; the buttons are white with Violet text.
    val onBrand = Color.White
    val brandButton = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF6A40A5))
    Box(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF6A40A5), Color(0xFF4F3F68)))),
    ) {
        Image(
            painterResource(R.drawable.ic_launcher_monochrome), contentDescription = null,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White.copy(alpha = 0.12f)),
            modifier = Modifier.align(Alignment.BottomEnd).requiredSize(220.dp).offset(x = 48.dp, y = 56.dp),
        )
        CompositionLocalProvider(LocalContentColor provides onBrand) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (done == null && state.locked) {
                Text(stringResource(R.string.today_locked_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.today_locked_body), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onPlan, colors = brandButton) { Text(stringResource(R.string.plan_card_start)) }
            } else if (done == null) {
                Text(stringResource(R.string.plan_card_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    state.usualMinutes?.let { stringResource(R.string.plan_time_usual, it) } ?: stringResource(R.string.plan_time_few),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = onPlan, colors = brandButton) { Text(stringResource(R.string.plan_card_start)) }
            } else {
                Text(stringResource(R.string.planned_card_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    if (done.blocksWritten > 0) pluralStringResource(R.plurals.planned_card_blocks, done.blocksWritten, done.blocksWritten)
                    else stringResource(R.string.planned_card_confirmed),
                    style = MaterialTheme.typography.bodyMedium,
                )
                androidx.compose.material3.OutlinedButton(onClick = onPlan, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text(stringResource(R.string.plan_again)) }
            }
            if (!state.locked) state.nextLock?.let { t ->
                val time = rememberTimeFormatter(state.zone)
                val c = LocalContext.current
                Text(
                    stringResource(if (t.reason == de.kronhardt.vorsatz.lock.LockReason.ALARM) R.string.next_lock_alarm else R.string.next_lock_fallback,
                        de.kronhardt.vorsatz.tasks.TaskFormat.relative(c, t.day, state.day), time(t.at)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        }
    }
}

/** Evening card (FR-PLN-10, prototype home): plan tomorrow tonight, so the morning is a quick check. */
@Composable
private fun EveningCard(state: TodayState, onPlanTomorrow: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_nights), null, Modifier.padding(end = 8.dp))
                // D-128: after midnight "tomorrow" is ambiguous, so the card names the day
                val wd = state.afterMidnight.takeIf { it }?.let { state.day.plusDays(1).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) }
                Text(when {
                    wd != null && state.tomorrowPlanned -> stringResource(R.string.evening_card_done_day, wd)
                    wd != null -> stringResource(R.string.evening_card_title_day, wd)
                    state.tomorrowPlanned -> stringResource(R.string.evening_card_done)
                    else -> stringResource(R.string.evening_card_title)
                }, style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(if (state.tomorrowPlanned) R.string.evening_card_done_body else R.string.evening_card_body), style = MaterialTheme.typography.bodyMedium)
            if (state.tomorrowPlanned) FilledTonalButton(onClick = onPlanTomorrow) { Text(stringResource(R.string.evening_card_change) ) }
            else Button(onClick = onPlanTomorrow) {
                Text(if (state.afterMidnight) stringResource(R.string.evening_plan_day,
                    state.day.plusDays(1).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())) else stringResource(R.string.evening_plan))
            }
        }
    }
}
