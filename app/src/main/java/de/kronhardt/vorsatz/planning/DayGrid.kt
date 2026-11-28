package de.kronhardt.vorsatz.planning

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.engine.Engine
import de.kronhardt.vorsatz.engine.Interval
import de.kronhardt.vorsatz.engine.Layout
import de.kronhardt.vorsatz.tasks.TaskFormat
import de.kronhardt.vorsatz.ui.calendarTint
import de.kronhardt.vorsatz.ui.rememberTimeFormatter
import de.kronhardt.vorsatz.ui.textOnCalendarTint
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.roundToLong

/** Grid scale: 1.6 dp per minute (96 dp per hour), so a 64 dp suggestion card spans 40 minutes (D-31). */
const val DP_PER_MIN = 1.6f

/** Minutes a suggestion card needs on screen at [fontScale] (64 dp, growing with the font up to 200 %, FR-UI-5). */
fun cardMinMinutes(fontScale: Float): Long = (ceil(64f * fontScale.coerceIn(1f, 2f) / DP_PER_MIN / 5f) * 5).toLong()

private val GUTTER = 56.dp
private val TOP = 12.dp

private fun Instant.plusMin(m: Long): Instant = plus(Duration.ofMinutes(m))

/**
 * The today step's true-scale day calendar (FR-PLN-3/4, D-31/32/33/40/41): hour grid, events side by side,
 * added blocks (hold and drag to move, drag the bottom edge to resize), suggestion cards (drag handle; other
 * suggestions make room live), current-time line, past dimmed, "Free · …" labels.
 */
@Composable
fun DayGrid(
    s: SessionUi,
    vm: SessionViewModel,
    scroll: ScrollState,
    why: (PlanItem) -> String,
    onEventTap: (EventInstance) -> Unit,
    onBlockTap: (PlanItem) -> Unit,
) {
    val grid = s.grid ?: return
    val time = rememberTimeFormatter(s.zone)
    val density = LocalDensity.current
    val pxPerMin = with(density) { DP_PER_MIN.dp.toPx() }
    fun y(i: Instant): Dp = (Duration.between(grid.start, i).seconds / 60f * DP_PER_MIN).dp
    fun snapMin(px: Float): Long = (px / pxPerMin / 5f).roundToLong() * 5

    // live drag of a suggestion (D-41): the preview shows where the others would go
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    val dragged = s.plan.proposals.find { it.id == dragId }
    val dragWant = dragged?.start?.plusMin(snapMin(dragDy))
    val preview = remember(dragId, dragWant, s.plan) { if (dragged != null && dragWant != null) vm.previewDrop(dragged.id, dragWant) else null }

    val cardMinDp = (s.config.visualMinMin * DP_PER_MIN).dp

    Box(Modifier.fillMaxWidth().verticalScroll(scroll)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(y(grid.end) + TOP + 24.dp)) {
            val contentW = maxWidth - GUTTER - 8.dp

            // hour lines and labels
            var h = grid.start.atZone(s.zone).truncatedTo(ChronoUnit.HOURS).let { if (it.toInstant().isBefore(grid.start)) it.plusHours(1) else it }
            while (!h.toInstant().isAfter(grid.end)) {
                val yy = TOP + y(h.toInstant())
                Box(Modifier.offset(x = GUTTER, y = yy).width(contentW + 8.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Text(
                    time(h.toInstant()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, softWrap = false,          // "10:00 PM" must not wrap in 12-hour format
                    modifier = Modifier.offset(x = 4.dp, y = yy - 8.dp).width(GUTTER - 4.dp),
                )
                h = h.plusHours(1)
            }

            // events + added blocks, side by side per overlap cluster (D-40)
            // committed blocks in the plan are drawn as editable blocks, not as calendar events (D-73)
            val hidden = s.hiddenEventIds
            val evs = s.events.filter { !it.allDay && it.end.isAfter(grid.start) && it.begin.isBefore(grid.end) && it.eventId !in hidden }
            val intervals = evs.map { Interval(maxOf(it.begin, grid.start), minOf(maxOf(it.end, it.begin), grid.end)) } + s.plan.accepted.map { it.interval }
            val lanes = Layout.lanes(intervals)
            fun place(i: Int): Pair<Dp, Dp> = (GUTTER + contentW * lanes[i].lane / lanes[i].lanes) to (contentW / lanes[i].lanes - 2.dp)

            evs.forEachIndexed { i, e ->
                val (x, w) = place(i)
                val iv = intervals[i]
                val hgt = maxOf(y(iv.end) - y(iv.start) - 2.dp, 14.dp)
                EventBox(e, planned = e.eventId in s.plannedEventIds, time = time,
                    modifier = Modifier.offset(x = x, y = TOP + y(iv.start)).width(w).height(hgt), onTap = { onEventTap(e) })
            }

            // time before "now" dimmed, drawn over past events
            if (s.now.isAfter(grid.start)) {
                Box(Modifier.offset(x = GUTTER, y = TOP).width(contentW + 8.dp).height(y(minOf(s.now, grid.end)))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)))
            }

            // "Free · 1 h 20 min" in larger gaps
            s.window?.let { w ->
                val occupied = s.ctx().busy + s.plan.accepted.map { it.interval } + s.plan.proposals.map { it.footprint(s.config.visualMinMin) }
                val ctx = LocalContext.current
                Engine.freeSlots(occupied, w, s.config).filter { it.minutes >= 45 }.forEach { slot ->
                    Text(
                        stringResource(R.string.free_label, TaskFormat.duration(ctx, slot.minutes.toInt())),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.offset(x = GUTTER + 8.dp, y = TOP + y(slot.start) + 4.dp),
                    )
                }
            }

            s.plan.accepted.forEachIndexed { j, item ->
                val (x, w) = place(evs.size + j)
                AddedBlock(item, vm.blockTitle(item), time, x, w, TOP + y(item.start), pxPerMin, vm, onBlockTap)
            }

            // current-time line
            if (s.now.isAfter(grid.start) && s.now.isBefore(grid.end)) {
                val yy = TOP + y(s.now)
                Box(Modifier.offset(x = GUTTER - 4.dp, y = yy - 4.dp).size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape).zIndex(2f))
                Box(Modifier.offset(x = GUTTER, y = yy - 1.dp).width(contentW + 8.dp).height(2.dp).background(MaterialTheme.colorScheme.primary).zIndex(2f))
            }

            // suggestion cards (D-31): min height for the controls, darker band = real length
            s.plan.proposals.forEach { p ->
                val isDragged = p.id == dragId
                val target = if (isDragged) p.start else preview?.proposals?.find { it.id == p.id }?.start ?: p.start
                val animY by animateDpAsState(TOP + y(target), label = "sug")
                val yy = if (isDragged) TOP + y(p.start) + with(density) { dragDy.toDp() } else animY
                SuggestionCard(
                    p = p, title = vm.blockTitle(p), why = why(p), time = time, cardMin = cardMinDp,
                    modifier = Modifier.offset(x = GUTTER, y = yy).width(contentW).zIndex(if (isDragged) 4f else 3f)
                        .let { if (isDragged) it.shadow(6.dp, RoundedCornerShape(12.dp)) else it },
                    onAdd = { vm.accept(p.id) }, onReject = { vm.reject(p.id) },
                    onMove = { m -> vm.dropSuggestion(p.id, p.start.plusMin(m)) },
                    handle = Modifier.pointerInput(p.id, p.start) {
                        detectDragGestures(
                            onDragStart = { dragId = p.id; dragDy = 0f },
                            onDragEnd = { val m = snapMin(dragDy); dragId = null; dragDy = 0f; if (m != 0L) vm.dropSuggestion(p.id, p.start.plusMin(m)) },
                            onDragCancel = { dragId = null; dragDy = 0f },
                            onDrag = { change, amount -> change.consume(); dragDy += amount.y },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun EventBox(e: EventInstance, planned: Boolean, time: (Instant) -> String, modifier: Modifier, onTap: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    val blocks = e.blocksTime
    val bg = when {
        planned -> MaterialTheme.colorScheme.tertiaryContainer
        blocks -> calendarTint(e.color)
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        planned -> MaterialTheme.colorScheme.onTertiaryContainer
        blocks -> textOnCalendarTint(bg)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val title = e.title ?: stringResource(R.string.no_title)
    val range = stringResource(R.string.event_time_range, time(e.begin), time(e.end))
    val notes = listOfNotNull(
        stringResource(R.string.planned_label).takeIf { planned },
        stringResource(R.string.shows_as_free).takeIf { e.showsAsFree },
        stringResource(R.string.declined).takeIf { e.declined },
    )
    Box(
        modifier.clip(shape).background(bg)
            .let { if (!blocks && !planned) it.border(1.dp, MaterialTheme.colorScheme.outline, shape) else it }
            .clickable(onClick = onTap)
            .semantics(mergeDescendants = true) { contentDescription = (listOf(title, range) + notes).joinToString(", ") }
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        BoxWithConstraints {
            Column {
                Text(title, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (e.declined) TextDecoration.LineThrough else null)
                if (this@BoxWithConstraints.maxHeight > 30.dp) Text((listOf(range) + notes).joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AddedBlock(
    item: PlanItem, title: String, time: (Instant) -> String, x: Dp, w: Dp, top: Dp, pxPerMin: Float,
    vm: SessionViewModel, onTap: (PlanItem) -> Unit,
) {
    val density = LocalDensity.current
    var moveDy by remember(item.id) { mutableFloatStateOf(0f) }
    var resizeDy by remember(item.id) { mutableFloatStateOf(0f) }
    var resizing by remember(item.id) { mutableStateOf(false) }
    var maxDur by remember(item.id) { mutableLongStateOf(item.durationMin) }
    val shownDur = if (resizing) ((item.durationMin + resizeDy / pxPerMin) / 5f).roundToLong().times(5).coerceIn(PlanOps.MIN_BLOCK_MIN, maxOf(maxDur, PlanOps.MIN_BLOCK_MIN)) else item.durationMin
    val shownStart = item.start
    val range = stringResource(R.string.event_time_range, time(shownStart), time(shownStart.plusMin(shownDur)))
    val shape = RoundedCornerShape(6.dp)
    val c = LocalContext.current
    val a11y = stringResource(R.string.block_cd, title, range)
    Box(
        Modifier.offset(x = x, y = top + with(density) { moveDy.toDp() }).width(w).height(maxOf((shownDur * DP_PER_MIN).dp - 2.dp, 20.dp))   // like calendar apps: short blocks get a readable minimum
            .zIndex(if (moveDy != 0f || resizing) 5f else 1f)
            .clip(shape).background(MaterialTheme.colorScheme.tertiaryContainer).border(2.dp, MaterialTheme.colorScheme.tertiary, shape)
            .pointerInput(item.id, item.start) {
                detectDragGesturesAfterLongPress(
                    onDragEnd = { val m = (moveDy / pxPerMin / 5f).roundToLong() * 5; moveDy = 0f; if (m != 0L) vm.moveAccepted(item.id, item.start.plusMin(m)) },
                    onDragCancel = { moveDy = 0f },
                    onDrag = { change, amount -> change.consume(); moveDy += amount.y },
                )
            }
            .clickable { onTap(item) }
            .semantics {
                contentDescription = a11y
                customActions = listOf(
                    CustomAccessibilityAction(c.getString(R.string.a11y_earlier)) { vm.moveAccepted(item.id, item.start.plusMin(-15)); true },
                    CustomAccessibilityAction(c.getString(R.string.a11y_later)) { vm.moveAccepted(item.id, item.start.plusMin(15)); true },
                    CustomAccessibilityAction(c.getString(R.string.a11y_longer)) { vm.resizeAccepted(item.id, item.durationMin + 5); true },
                    CustomAccessibilityAction(c.getString(R.string.a11y_shorter)) { vm.resizeAccepted(item.id, item.durationMin - 5); true },
                )
            },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 1.dp)) {
            val tiny = this.maxHeight < 26.dp
            // short blocks (10–15 min): one small centred line instead of a clipped title
            Column(Modifier.fillMaxSize(), verticalArrangement = if (tiny) Arrangement.Center else Arrangement.Top) {
                Text(title, style = if (tiny) MaterialTheme.typography.labelSmall.copy(lineHeight = 12.sp) else MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (this@BoxWithConstraints.maxHeight > 30.dp) Text("$range · ${stringResource(if (item.committed != null) R.string.planned_label else R.string.block_new)}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // resize handle: the bottom edge (D-33)
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(14.dp)
                .pointerInput(item.id, item.durationMin) {
                    detectVerticalDragGestures(
                        onDragStart = { maxDur = vm.maxDuration(item.id); resizing = true; resizeDy = 0f },
                        onDragEnd = { vm.resizeAccepted(item.id, shownDurFor(item.durationMin, resizeDy, pxPerMin, maxDur)); resizing = false; resizeDy = 0f },
                        onDragCancel = { resizing = false; resizeDy = 0f },
                        onVerticalDrag = { change, dy -> change.consume(); resizeDy += dy },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(24.dp).height(3.dp).background(MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.6f), CircleShape))
        }
    }
}

private fun shownDurFor(base: Long, dy: Float, pxPerMin: Float, max: Long): Long =
    ((base + dy / pxPerMin) / 5f).roundToLong().times(5).coerceIn(PlanOps.MIN_BLOCK_MIN, maxOf(max, PlanOps.MIN_BLOCK_MIN))

@Composable
private fun SuggestionCard(
    p: PlanItem, title: String, why: String, time: (Instant) -> String, cardMin: Dp, modifier: Modifier,
    onAdd: () -> Unit, onReject: () -> Unit, onMove: (Long) -> Unit, handle: Modifier,
) {
    val c = LocalContext.current
    val realDp = (p.durationMin * DP_PER_MIN).dp
    val shape = RoundedCornerShape(12.dp)
    val range = stringResource(R.string.event_time_range, time(p.start), time(p.end))
    val dur = TaskFormat.duration(c, p.durationMin.toInt()) + if (p.noEstimate) " (" + stringResource(R.string.no_estimate_note) + ")" else ""
    Surface(
        modifier = modifier.height(maxOf(cardMin, realDp)),
        shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
    ) {
        Box {
            // the real length of the block
            Box(Modifier.fillMaxWidth().height(realDp).background(MaterialTheme.colorScheme.secondaryContainer))
            Row(
                Modifier.fillMaxSize().padding(start = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                    customActions = listOf(
                        CustomAccessibilityAction(c.getString(R.string.a11y_earlier)) { onMove(-15); true },
                        CustomAccessibilityAction(c.getString(R.string.a11y_later)) { onMove(15); true },
                    )
                }) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // time on its own line so it never truncates; duration goes with the reason
                    Text(range, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$dur · $why", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // D-65: icon buttons (labelled for TalkBack) leave the width to the title; [Add] stays the filled, nudged default
                androidx.compose.material3.IconButton(onClick = onReject) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.not_today_cd, title), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.FilledIconButton(onClick = onAdd) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_cd, title))
                }
                Box(
                    Modifier.size(36.dp, 48.dp).then(handle)
                        .semantics { contentDescription = c.getString(R.string.drag_cd, title) },
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_drag_indicator), contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}
