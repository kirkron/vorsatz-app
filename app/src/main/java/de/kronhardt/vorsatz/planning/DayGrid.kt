package de.kronhardt.vorsatz.planning

import de.kronhardt.vorsatz.ui.scaledWithFont
import de.kronhardt.vorsatz.ui.largeFont
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.engine.Engine
import de.kronhardt.vorsatz.engine.Interval
import de.kronhardt.vorsatz.engine.Layout
import de.kronhardt.vorsatz.tasks.TaskFormat
import de.kronhardt.vorsatz.ui.calendarTint
import de.kronhardt.vorsatz.ui.rememberTimeFormatter
import de.kronhardt.vorsatz.ui.textOnCalendarTint
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Grid scale: 1.6 dp per minute (96 dp per hour), so a 64 dp suggestion card spans 40 minutes (D-31). */
const val DP_PER_MIN = 1.6f

/** Minutes a suggestion card needs on screen at [fontScale] (64 dp, growing with the font up to 200 %, FR-UI-5). */
fun cardMinMinutes(fontScale: Float): Long = (ceil(64f * fontScale.coerceIn(1f, 2f) / DP_PER_MIN / 5f) * 5).toLong()

private val GUTTER = 56.dp
private val TOP = 12.dp
private val HANDLE = 14.dp

/** D-85: dragging near the top/bottom edge scrolls the grid, faster the closer to the edge. */
private val EDGE = 72.dp
private const val EDGE_SPEED_DP_S = 900f
/** D-85: while the dragged item sits on a fixed calendar event, the grid glides on in the drag direction, carrying it across. */
private const val CROSS_SPEED_DP_S = 180f
/** Finger travel before any automatic scrolling starts (picking up near an edge shouldn't scroll right away). */
private val AUTO_SCROLL_SLOP = 8.dp

/** How things settle: soft, barely any overshoot (like calendar apps). */
private val SETTLE = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
private val SETTLE_DP = spring<Dp>(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)

private fun Instant.plusMin(m: Long): Instant = plus(Duration.ofMinutes(m))

private enum class DragKind { SUGGESTION, BLOCK, RESIZE }

/**
 * The one drag in progress (D-85). The finger and the scroll position are only read in the layout phase and in the
 * frame loop, so moving the finger doesn't recompose the grid; only crossing a 5-minute step does.
 */
@Stable
private class GridDrag {
    var id by mutableStateOf<Long?>(null); private set
    var kind by mutableStateOf(DragKind.BLOCK); private set
    /** Finger travel since the start (screen px). */
    var fingerDy by mutableFloatStateOf(0f)
    /** Direction of the last real finger movement: -1 up, 1 down, 0 none yet. */
    var dir = 0
    var startTopPx = 0f; private set
    var startScroll = 0; private set
    var startFingerRoot = 0f; private set
    var heightPx = 0f; private set
    var durationMin = 0L; private set
    var baseDur = 0L
    var maxDur = 0L

    fun begin(id: Long, kind: DragKind, topPx: Float, heightPx: Float, durationMin: Long, scroll: Int, fingerRoot: Float) {
        startTopPx = topPx; this.heightPx = heightPx; this.durationMin = durationMin
        startScroll = scroll; startFingerRoot = fingerRoot
        fingerDy = 0f; dir = 0
        this.kind = kind; this.id = id
    }

    fun move(dy: Float) {
        fingerDy += dy
        if (abs(dy) > 0.5f) dir = if (dy > 0) 1 else -1
    }

    fun end() { id = null; fingerDy = 0f; dir = 0 }
}

/**
 * The today step's true-scale day calendar (FR-PLN-3/4, D-31/32/33/40/41): hour grid, events side by side,
 * added blocks (hold and drag to move, drag the bottom edge to resize), suggestion cards (drag handle, or hold the
 * card; other suggestions make room live, also for a dragged block, D-84), current-time line, past dimmed,
 * "Free · …" labels. Dragging (D-85): the item follows the finger, an outline shows where it will land, the grid
 * scrolls at the edges and glides across fixed events, everything else moves on springs, haptic ticks per slot.
 */
@Composable
fun DayGrid(
    s: SessionUi,
    vm: SessionViewModel,
    scroll: ScrollState,
    why: (PlanItem) -> String,
    onEventTap: (EventInstance) -> Unit,
    onBlockTap: (PlanItem) -> Unit,
    onSuggestionTap: (PlanItem) -> Unit = {},
) {
    val grid = s.grid ?: return
    // D-90: the hour labels need more room with a large system font
    val gutter = scaledWithFont(GUTTER)
    val time = rememberTimeFormatter(s.zone)
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pxPerMin = with(density) { DP_PER_MIN.dp.toPx() }
    val topPx = with(density) { TOP.toPx() }
    fun y(i: Instant): Dp = (Duration.between(grid.start, i).seconds / 60f * DP_PER_MIN).dp
    fun yPx(i: Instant): Float = topPx + Duration.between(grid.start, i).seconds / 60f * pxPerMin
    val totalH = y(grid.end) + TOP + 24.dp
    val totalPx = with(density) { totalH.toPx() }

    val drag = remember { GridDrag() }
    var viewTop by remember { mutableFloatStateOf(0f) }
    var viewBottom by remember { mutableFloatStateOf(0f) }

    /** Where the dragged item's top is now (content px): finger travel plus any automatic scrolling. */
    fun dragTopPx(): Float =
        (drag.startTopPx + drag.fingerDy + (scroll.value - drag.startScroll)).coerceIn(0f, maxOf(0f, totalPx - drag.heightPx))

    // the snapped start / duration under the finger: these change per 5-minute step, and only then does the grid recompose
    val want by remember(grid, pxPerMin) {
        derivedStateOf {
            if (drag.id == null || drag.kind == DragKind.RESIZE) null
            else grid.start.plusMin((((dragTopPx() - topPx) / pxPerMin) / 5f).roundToLong() * 5)
        }
    }
    val wantDur by remember(pxPerMin) {
        derivedStateOf {
            if (drag.id == null || drag.kind != DragKind.RESIZE) null
            else (((drag.baseDur + (drag.fingerDy + scroll.value - drag.startScroll) / pxPerMin) / 5f).roundToLong() * 5)
                .coerceIn(PlanOps.MIN_BLOCK_MIN, maxOf(drag.maxDur, PlanOps.MIN_BLOCK_MIN))
        }
    }

    val dragId = drag.id
    val dragKind = drag.kind
    val preview = remember(dragId, dragKind, want, s.plan) {
        val w = want
        if (dragId == null || w == null) null else when (dragKind) {
            DragKind.SUGGESTION -> vm.previewDrop(dragId, w)
            DragKind.BLOCK -> vm.previewMoveAccepted(dragId, w)
            DragKind.RESIZE -> null
        }
    }
    // a light tick per slot, like a ruler under the finger
    var lastTick by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(want, wantDur) {
        val k = want ?: wantDur
        if (drag.id != null && k != null && lastTick != null && k != lastTick) haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        lastTick = k
    }

    // fixed things the dragged item can't land on (calendar events, and added blocks for a suggestion)
    val fixedNow by rememberUpdatedState(
        if (dragId == null) emptyList() else {
            val busy = s.ctx().busy
            when (dragKind) {
                DragKind.SUGGESTION -> busy + s.plan.accepted.map { it.interval }
                DragKind.BLOCK -> busy + s.plan.accepted.filter { it.id != dragId }.map { it.interval }
                DragKind.RESIZE -> emptyList()
            }
        },
    )

    // automatic scrolling while dragging: at the edges (fast), and across fixed events (slow glide, D-85)
    val edgePx = with(density) { EDGE.toPx() }
    val edgeSpeed = with(density) { EDGE_SPEED_DP_S.dp.toPx() }
    val crossSpeed = with(density) { CROSS_SPEED_DP_S.dp.toPx() }
    val slopPx = with(density) { AUTO_SCROLL_SLOP.toPx() }
    LaunchedEffect(dragId) {
        if (dragId == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1_000_000_000f
            last = now
            if (abs(drag.fingerDy) < slopPx && drag.dir == 0) continue
            val f = drag.startFingerRoot + drag.fingerDy
            val depth = when {
                f < viewTop + edgePx -> -(viewTop + edgePx - f) / edgePx
                f > viewBottom - edgePx -> (f - (viewBottom - edgePx)) / edgePx
                else -> 0f
            }.coerceIn(-1f, 1f)
            var v = depth * abs(depth) * edgeSpeed
            if (drag.kind != DragKind.RESIZE && drag.dir != 0 && abs(v) < crossSpeed) {
                val start = grid.start.plus(Duration.ofSeconds(((dragTopPx() - topPx) / pxPerMin * 60).toLong()))
                val iv = Interval(start, start.plusMin(maxOf(drag.durationMin, 5)))
                if (fixedNow.any { it.overlaps(iv) }) v = drag.dir * crossSpeed
            }
            if (v != 0f) scroll.dispatchRawDelta(v * dt)
        }
    }

    fun startDrag(id: Long, kind: DragKind, itemTopPx: Float, itemHeightPx: Float, durationMin: Long, touchY: Float) {
        drag.begin(id, kind, itemTopPx, itemHeightPx, durationMin, scroll.value, viewTop + itemTopPx - scroll.value + touchY)
        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
    }

    val cardMinDp = (s.config.visualMinMin * DP_PER_MIN).dp

    Box(
        Modifier.fillMaxWidth()
            .onGloballyPositioned { val b = it.boundsInRoot(); viewTop = b.top; viewBottom = b.bottom }
            .verticalScroll(scroll, enabled = dragId == null),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(totalH)) {
            val contentW = maxWidth - gutter - 8.dp

            // hour lines and labels
            var h = grid.start.atZone(s.zone).truncatedTo(ChronoUnit.HOURS).let { if (it.toInstant().isBefore(grid.start)) it.plusHours(1) else it }
            while (!h.toInstant().isAfter(grid.end)) {
                val yy = TOP + y(h.toInstant())
                Box(Modifier.offset(x = gutter, y = yy).width(contentW + 8.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Text(
                    time(h.toInstant()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, softWrap = false,          // "10:00 PM" must not wrap in 12-hour format
                    modifier = Modifier.offset(x = 4.dp, y = yy - 8.dp).width(gutter - 4.dp),
                )
                h = h.plusHours(1)
            }

            // events + added blocks, side by side per overlap cluster (D-40); a block being moved is lifted out of
            // the layout (full width), so the others spread out smoothly while it's in the air
            // committed blocks in the plan are drawn as editable blocks, not as calendar events (D-73)
            val hidden = s.hiddenEventIds
            val evs = s.events.filter { !it.allDay && it.end.isAfter(grid.start) && it.begin.isBefore(grid.end) && it.eventId !in hidden }
            val lifted = if (dragKind == DragKind.BLOCK) dragId else null
            val laneBlocks = s.plan.accepted.filter { it.id != lifted }
            val intervals = evs.map { Interval(maxOf(it.begin, grid.start), minOf(maxOf(it.end, it.begin), grid.end)) } + laneBlocks.map { it.interval }
            val lanes = Layout.lanes(intervals)
            fun place(i: Int): Pair<Dp, Dp> = (gutter + contentW * lanes[i].lane / lanes[i].lanes) to (contentW / lanes[i].lanes - 2.dp)

            evs.forEachIndexed { i, e ->
                key(e.instanceKey) {
                    val (x, w) = place(i)
                    val ax by animateDpAsState(x, SETTLE_DP, label = "ex")
                    val aw by animateDpAsState(w, SETTLE_DP, label = "ew")
                    val iv = intervals[i]
                    val top = yPx(iv.start)
                    val hgt = maxOf(y(iv.end) - y(iv.start) - 2.dp, 14.dp)
                    EventBox(e, planned = e.eventId in s.plannedEventIds, time = time,
                        modifier = Modifier.offset { IntOffset(ax.roundToPx(), top.roundToInt()) }.width(aw).height(hgt), onTap = { onEventTap(e) })
                }
            }

            // time before "now" dimmed, drawn over past events
            if (s.now.isAfter(grid.start)) {
                Box(Modifier.offset(x = gutter, y = TOP).width(contentW + 8.dp).height(y(minOf(s.now, grid.end)))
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
                        modifier = Modifier.offset(x = gutter + 8.dp, y = TOP + y(slot.start) + 4.dp),
                    )
                }
            }

            // where the dragged item will land
            if (dragId != null && dragKind != DragKind.RESIZE) {
                val land = when (dragKind) {
                    DragKind.SUGGESTION -> preview?.proposals?.find { it.id == dragId }
                    else -> preview?.accepted?.find { it.id == dragId }
                }
                // only when it would land somewhere else than under the finger (e.g. over a fixed event); in free space
                // the item itself shows where it goes
                val w0 = want
                val elsewhere = land != null && w0 != null && abs(Duration.between(w0, land.start).toMinutes()) >= 10
                if (land != null) {
                    val hDp = if (dragKind == DragKind.SUGGESTION) maxOf(cardMinDp, (land.durationMin * DP_PER_MIN).dp) else maxOf((land.durationMin * DP_PER_MIN).dp - 2.dp, 20.dp)
                    LandingOutline(gutter, yPx(land.start), contentW, hDp, visible = elsewhere)
                }
            }

            s.plan.accepted.forEach { item ->
                key(item.id) {
                    val li = laneBlocks.indexOf(item)
                    val (x, w) = if (li >= 0) place(evs.size + li) else gutter to contentW
                    val ax by animateDpAsState(x, SETTLE_DP, label = "bx")
                    val aw by animateDpAsState(w, SETTLE_DP, label = "bw")
                    val moving = dragId == item.id && dragKind == DragKind.BLOCK
                    val resizing = dragId == item.id && dragKind == DragKind.RESIZE
                    val targetPx = yPx(item.start)
                    val anim = remember { Animatable(targetPx) }
                    LaunchedEffect(targetPx) { anim.animateTo(targetPx, SETTLE) }
                    val dur = if (resizing) wantDur ?: item.durationMin else item.durationMin
                    val hDp = maxOf((dur * DP_PER_MIN).dp - 2.dp, 20.dp)   // like calendar apps: short blocks get a readable minimum
                    val hPx by rememberUpdatedState(with(density) { hDp.toPx() })
                    val cur by rememberUpdatedState(item)
                    val shownStart = if (moving) preview?.accepted?.find { it.id == item.id }?.start ?: want ?: item.start else item.start
                    val handlePx = with(density) { HANDLE.toPx() }

                    AddedBlock(
                        item = item, title = vm.blockTitle(item), time = time, shownStart = shownStart, shownDur = dur, lifted = moving || resizing,
                        modifier = Modifier
                            .offset { IntOffset(ax.roundToPx(), (if (moving) dragTopPx() else anim.value).roundToInt()) }
                            .width(if (moving) contentW else aw).height(hDp),
                        moveGesture = Modifier.pointerInput(item.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { off -> startDrag(cur.id, DragKind.BLOCK, anim.value, hPx, cur.durationMin, off.y) },
                                onDrag = { change, amount -> change.consume(); drag.move(amount.y) },
                                onDragEnd = {
                                    val w2 = want
                                    val top = dragTopPx()
                                    scope.launch {
                                        anim.snapTo(top)
                                        drag.end()
                                        val ok = w2 == null || w2 == cur.start || vm.moveAccepted(cur.id, w2)
                                        haptic.performHapticFeedback(if (ok) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
                                        val final = vm.ui.value.plan.accepted.find { it.id == cur.id }?.start ?: cur.start
                                        anim.animateTo(yPx(final), SETTLE)
                                    }
                                },
                                onDragCancel = {
                                    val top = dragTopPx()
                                    scope.launch { anim.snapTo(top); drag.end(); anim.animateTo(yPx(cur.start), SETTLE) }
                                },
                            )
                        },
                        resizeGesture = Modifier.pointerInput(item.id) {
                            detectVerticalDragGestures(
                                onDragStart = { off ->
                                    drag.baseDur = cur.durationMin
                                    drag.maxDur = vm.maxDuration(cur.id)
                                    startDrag(cur.id, DragKind.RESIZE, anim.value, hPx, cur.durationMin, hPx - handlePx + off.y)
                                },
                                onVerticalDrag = { change, dy -> change.consume(); drag.move(dy) },
                                onDragEnd = {
                                    val d = wantDur
                                    drag.end()
                                    if (d != null && d != cur.durationMin) {
                                        vm.resizeAccepted(cur.id, d)
                                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    }
                                },
                                onDragCancel = { drag.end() },
                            )
                        },
                        vm = vm, onTap = { onBlockTap(cur) },
                    )
                }
            }

            // current-time line
            if (s.now.isAfter(grid.start) && s.now.isBefore(grid.end)) {
                val yy = TOP + y(s.now)
                Box(Modifier.offset(x = gutter - 4.dp, y = yy - 4.dp).size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape).zIndex(2f))
                Box(Modifier.offset(x = gutter, y = yy - 1.dp).width(contentW + 8.dp).height(2.dp).background(MaterialTheme.colorScheme.primary).zIndex(2f))
            }

            // suggestion cards (D-31): min height for the controls, darker band = real length
            s.plan.proposals.forEach { p ->
                key(p.id) {
                    val dragged = dragId == p.id && dragKind == DragKind.SUGGESTION
                    val target = preview?.proposals?.find { it.id == p.id }?.start ?: p.start
                    val targetPx = yPx(target)
                    val anim = remember { Animatable(targetPx) }
                    LaunchedEffect(targetPx) { anim.animateTo(targetPx, SETTLE) }
                    val cardH = maxOf(cardMinDp, (p.durationMin * DP_PER_MIN).dp)
                    val cardHPx by rememberUpdatedState(with(density) { cardH.toPx() })
                    val cur by rememberUpdatedState(p)
                    val shownStart = if (dragged) preview?.proposals?.find { it.id == p.id }?.start ?: want ?: p.start else target

                    fun begin(touchY: Float) = startDrag(cur.id, DragKind.SUGGESTION, anim.value, cardHPx, cur.durationMin, touchY)
                    fun finish() {
                        val w2 = want
                        val top = dragTopPx()
                        scope.launch {
                            anim.snapTo(top)
                            drag.end()
                            val ok = w2 == null || w2 == cur.start || vm.dropSuggestion(cur.id, w2)
                            haptic.performHapticFeedback(if (ok) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
                            val final = vm.ui.value.plan.proposals.find { it.id == cur.id }?.start ?: cur.start
                            anim.animateTo(yPx(final), SETTLE)
                        }
                    }
                    fun cancel() {
                        val top = dragTopPx()
                        scope.launch { anim.snapTo(top); drag.end(); anim.animateTo(yPx(cur.start), SETTLE) }
                    }

                    SuggestionCard(
                        p = p, title = vm.blockTitle(p), why = why(p), time = time, cardMin = cardMinDp, shownStart = shownStart, lifted = dragged,
                        modifier = Modifier
                            .offset { IntOffset(gutter.roundToPx(), (if (dragged) dragTopPx() else anim.value).roundToInt()) }
                            .width(contentW),
                        onAdd = { vm.accept(p.id) }, onReject = { vm.reject(p.id) },
                        onMove = { m -> vm.nudge(p.id, if (m < 0) -1 else 1) },
                        onTap = { onSuggestionTap(p) },
                        // the handle drags at once; anywhere else on the card after a long press (like calendar apps)
                        handle = Modifier.pointerInput(p.id) {
                            detectDragGestures(
                                onDragStart = { off -> begin(cardHPx / 2 - 24.dp.toPx() + off.y) },
                                onDrag = { change, amount -> change.consume(); drag.move(amount.y) },
                                onDragEnd = { finish() },
                                onDragCancel = { cancel() },
                            )
                        },
                        body = Modifier.pointerInput(p.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { off -> begin(off.y) },
                                onDrag = { change, amount -> change.consume(); drag.move(amount.y) },
                                onDragEnd = { finish() },
                                onDragCancel = { cancel() },
                            )
                        },
                    )
                }
            }
        }
    }
}

/** Where a dragged item will land when that isn't under the finger: a soft outline, no lag (it jumps with each slot). */
@Composable
private fun LandingOutline(x: Dp, yPx: Float, w: Dp, h: Dp, visible: Boolean) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, androidx.compose.animation.core.tween(120), label = "land")
    if (alpha == 0f) return
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.offset { IntOffset(x.roundToPx(), yPx.roundToInt()) }.width(w).height(h).zIndex(0.5f)
            .graphicsLayer { this.alpha = alpha }
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), shape)
            .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), shape),
    )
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
        stringResource(R.string.event_unlocked_note).takeIf { e.unlocked },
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
    item: PlanItem, title: String, time: (Instant) -> String, shownStart: Instant, shownDur: Long, lifted: Boolean,
    modifier: Modifier, moveGesture: Modifier, resizeGesture: Modifier, vm: SessionViewModel, onTap: () -> Unit,
) {
    val lift by animateFloatAsState(if (lifted) 1f else 0f, spring(stiffness = Spring.StiffnessMedium), label = "lift")
    val range = stringResource(R.string.event_time_range, time(shownStart), time(shownStart.plusMin(shownDur)))
    val shape = RoundedCornerShape(6.dp)
    val c = LocalContext.current
    val a11y = stringResource(if (item.committed != null) R.string.block_cd_planned else R.string.block_cd, title, range)
    Box(
        modifier
            .zIndex(if (lifted) 10f else 1f)
            .graphicsLayer {
                // lifted: shadow only; scaling would make the pointer deltas lag behind the finger
                shadowElevation = 10.dp.toPx() * lift
                this.shape = shape; clip = true
            }
            .background(MaterialTheme.colorScheme.tertiaryContainer).border(2.dp, MaterialTheme.colorScheme.tertiary, shape)
            .then(moveGesture)
            .clickable(onClick = onTap)
            .semantics {
                contentDescription = a11y
                customActions = listOf(
                    CustomAccessibilityAction(c.getString(R.string.a11y_earlier)) { vm.nudge(item.id, -1); true },
                    CustomAccessibilityAction(c.getString(R.string.a11y_later)) { vm.nudge(item.id, 1); true },
                    CustomAccessibilityAction(c.getString(R.string.a11y_longer)) { vm.resizeBy(item.id, 5); true },
                    CustomAccessibilityAction(c.getString(R.string.a11y_shorter)) { vm.resizeBy(item.id, -5); true },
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
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(HANDLE).then(resizeGesture),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(24.dp).height(3.dp).background(MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.6f), CircleShape))
        }
    }
}

@Composable
private fun SuggestionCard(
    p: PlanItem, title: String, why: String, time: (Instant) -> String, cardMin: Dp, shownStart: Instant, lifted: Boolean, modifier: Modifier,
    onAdd: () -> Unit, onReject: () -> Unit, onMove: (Long) -> Unit, handle: Modifier, body: Modifier,
    onTap: () -> Unit = {},
) {
    val c = LocalContext.current
    val lift by animateFloatAsState(if (lifted) 1f else 0f, spring(stiffness = Spring.StiffnessMedium), label = "lift")
    val realDp = (p.durationMin * DP_PER_MIN).dp
    val shape = RoundedCornerShape(12.dp)
    val range = stringResource(R.string.event_time_range, time(shownStart), time(shownStart.plusMin(p.durationMin)))
    val dur = TaskFormat.duration(c, p.durationMin.toInt()) + if (p.noEstimate) " (" + stringResource(R.string.no_estimate_note) + ")" else ""
    Surface(
        modifier = modifier.height(maxOf(cardMin, realDp))
            .zIndex(if (lifted) 11f else 3f)
            .graphicsLayer {
                // lifted: shadow only; scaling would make the pointer deltas lag behind the finger
                shadowElevation = 10.dp.toPx() * lift
                this.shape = shape; clip = true
            }
            // D-99: a tap opens the same buttons as for an added block (move without dragging, before adding)
            .clickable(onClick = onTap)
            .then(body),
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
                    val big = largeFont()
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = if (big) 2 else 1, overflow = TextOverflow.Ellipsis)
                    // time on its own line so it never truncates; duration goes with the reason (dropped with a large font, D-90)
                    Text(range, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!big) Text("$dur · $why", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        .clearAndSetSemantics { },
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_drag_indicator), contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}
