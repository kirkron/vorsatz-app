package de.kronhardt.vorsatz.planning

import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.engine.BlockKind
import de.kronhardt.vorsatz.engine.Engine
import de.kronhardt.vorsatz.engine.EngineConfig
import de.kronhardt.vorsatz.engine.Interval
import de.kronhardt.vorsatz.engine.Layout
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** A suggestion or an added (accepted, not yet written) block in the today step. */
data class PlanItem(
    val id: Long,
    val taskId: Long,
    val kind: BlockKind,
    val start: Instant,
    val durationMin: Long,
    val noEstimate: Boolean,
    /** D-73: a block already in the calendar (editable when re-planning); null for a new one. */
    val committed: Committed? = null,
) {
    /** Where a committed block is in the calendar, and where it was when the session started. */
    data class Committed(val blockId: Long, val eventId: Long, val title: String, val origStart: Instant, val origDurationMin: Long)

    val isNew: Boolean get() = committed == null
    val isChanged: Boolean get() = committed != null && (start != committed.origStart || durationMin != committed.origDurationMin)
    val end: Instant get() = start.plus(Duration.ofMinutes(durationMin))
    val interval: Interval get() = Interval(start, end)
    fun footprint(visualMinMin: Long) = Interval(start, start.plus(Duration.ofMinutes(maxOf(durationMin, visualMinMin))))
}

/**
 * Everything the today step's rules need (FR-PLN-3/4). [busy] = time-blocking calendar instances (incl. blocks
 * written earlier), [window] = the plannable part of the day (null: nothing left today).
 */
data class PlanContext(
    val day: LocalDate,
    /** The day window (08–22 by default): where suggestions go, and what counts for "is the day too full". */
    val window: Interval?,
    val busy: List<Interval>,
    val tasks: List<TaskEntity>,
    val scheduledTaskIds: Set<Long>,
    val config: EngineConfig,
    /** D-74: where blocks can be moved and resized by hand: the whole day (night owls, night tasks). */
    val planWindow: Interval? = null,
) {
    val dragWindow: Interval? get() = planWindow ?: window
}

/** State of the today step: suggestions, added blocks, set-aside tasks, "doesn't fit today" tasks. */
data class TodayPlan(
    val proposals: List<PlanItem> = emptyList(),
    val accepted: List<PlanItem> = emptyList(),
    val setAside: List<Long> = emptyList(),
    val nofit: List<Long> = emptyList(),
    val nextId: Long = 1,
    /** D-73: committed blocks taken out of the plan; removed from the calendar on Continue. */
    val removed: List<PlanItem> = emptyList(),
) {
    val taskIdsInPlay: Set<Long> get() = (proposals + accepted).mapTo(HashSet()) { it.taskId }
    val newBlocks: List<PlanItem> get() = accepted.filter { it.isNew }
    val changedBlocks: List<PlanItem> get() = accepted.filter { it.isChanged }
    /** Something to write to the calendar on Continue. */
    val hasWrites: Boolean get() = newBlocks.isNotEmpty() || changedBlocks.isNotEmpty() || removed.isNotEmpty()
}

/**
 * The rules of the today step, pure and unit-tested. Every operation returns the new plan, or null when it can't
 * be done (the UI then explains and nothing changes, D-30).
 */
object PlanOps {

    /**
     * The first plan of a session. [committed] = blocks already in the calendar that can still be changed (D-73); they
     * start as added blocks, and the busy time in [ctx] must not contain their events.
     */
    fun initial(ctx: PlanContext, committed: List<PlanItem> = emptyList()): TodayPlan {
        var id = (committed.maxOfOrNull { it.id } ?: 0L) + 1
        val c = ctx.config
        val taken = ctx.busy + committed.map { it.interval }
        val cands = Engine.candidates(ctx.tasks, ctx.day, ctx.scheduledTaskIds, emptySet(), c)
        val w = ctx.window
        // D-103: after the day window, only what's due today is still suggested, in the rest of the day
        val r = if (w != null) Engine.place(cands, Engine.freeSlots(taken, w, c), ctx.day, c, overflow = overflow(ctx, taken), budgetMin = c.suggestBudgetMin)
                else Engine.place(cands.filter { it.due }, emptyList(), ctx.day, c, overflow = overflow(ctx, taken)).copy(doesntFit = emptyList())
        return TodayPlan(
            proposals = r.proposals.map { PlanItem(id++, it.taskId, it.kind, it.interval.start, it.interval.minutes, it.noEstimate) },
            accepted = committed,
            nofit = r.doesntFit.map { it.taskId },
            nextId = id,
        )
    }

    /** D-73: a committed block is taken out of the plan; it is removed from the calendar on Continue. */
    fun removeCommitted(p: TodayPlan, id: Long): TodayPlan? {
        val item = p.accepted.find { it.id == id && it.committed != null } ?: return null
        return p.copy(accepted = p.accepted - item, removed = p.removed + item)
    }

    /** [Add]: the suggestion becomes an added block (not written yet). */
    fun accept(p: TodayPlan, id: Long): TodayPlan? {
        val item = p.proposals.find { it.id == id } ?: return null
        return p.copy(proposals = p.proposals - item, accepted = p.accepted + item)
    }

    /** [Not today]: set aside for this session (FR-PLN-4). */
    fun reject(p: TodayPlan, id: Long): TodayPlan? {
        val item = p.proposals.find { it.id == id } ?: return null
        return p.copy(proposals = p.proposals - item, setAside = p.setAside + item.taskId)
    }

    /** "Remove from plan": the added block goes back to being a suggestion, at its place if its card fits there. */
    fun unaccept(ctx: PlanContext, p: TodayPlan, id: Long): TodayPlan? {
        val item = p.accepted.find { it.id == id } ?: return null
        if (item.committed != null) return removeCommitted(p, id)
        val w = ctx.dragWindow ?: return null
        val rest = p.copy(accepted = p.accepted - item)
        val c = ctx.config
        val start = Layout.nearestFree(maxOf(item.durationMin, c.visualMinMin), item.start, occupied(ctx, rest, c), w, c.bufferMin)
        return if (start != null) rest.copy(proposals = rest.proposals + item.copy(start = start))
               else rest.copy(setAside = rest.setAside + item.taskId)
    }

    /** "Bring back" from the set-aside list: placed again in free time. Null if it fits nowhere (it stays set aside). */
    fun bringBack(ctx: PlanContext, p: TodayPlan, taskId: Long, view: Interval? = null): TodayPlan? {
        val placed = placeOne(ctx, p, taskId, p.nextId) ?: return null
        val item = view?.let { inView(ctx, p, placed, it) }?.let { placed.copy(start = it) } ?: placed
        return p.copy(proposals = p.proposals + item, setAside = p.setAside - taskId, nextId = p.nextId + 1)
    }

    /** "Another suggestion": the best remaining candidate that fits. Null if nothing else fits today. */
    fun more(ctx: PlanContext, p: TodayPlan, view: Interval? = null): TodayPlan? {
        val w = ctx.window ?: return null
        val c = ctx.config
        val exclude = p.taskIdsInPlay + p.setAside
        val r = Engine.place(Engine.candidates(ctx.tasks, ctx.day, ctx.scheduledTaskIds, exclude, c), Engine.freeSlots(occupied(ctx, p, c), w, c), ctx.day, c, limit = 1)
        val got = r.proposals.firstOrNull() ?: return null
        val item = PlanItem(p.nextId, got.taskId, got.kind, got.interval.start, got.interval.minutes, got.noEstimate)
        // D-110: the same suggestion, but where the user is looking, if it fits there
        val start = view?.let { inView(ctx, p, item, it) } ?: item.start
        return p.copy(proposals = p.proposals + item.copy(start = start), nextId = p.nextId + 1)
    }

    /**
     * D-110: a start for [item] inside [view] (the part of the grid on screen), in the earliest free gap there that
     * holds its card. Null if it is already in view, or nothing in view fits (the screen then scrolls to it).
     */
    fun inView(ctx: PlanContext, p: TodayPlan, item: PlanItem, view: Interval): Instant? {
        val w = ctx.window ?: return null
        val c = ctx.config
        val need = maxOf(item.durationMin, c.visualMinMin)
        fun fits(s: Instant, end: Instant) = !s.plusSeconds(need * 60).isAfter(end)
        if (!item.start.isBefore(view.start) && fits(item.start, view.end)) return null
        return Engine.freeSlots(occupied(ctx, p, c), w, c).firstNotNullOfOrNull { slot ->
            val s = Engine.ceil5(maxOf(slot.start, view.start))
            s.takeIf { it.isBefore(view.end) && fits(it, minOf(slot.end, view.end)) }
        }
    }

    /**
     * D-94: a task that doesn't fit today gets a shorter block anyway: as long as the longest free time allows (5-minute
     * steps, at least [MIN_BLOCK_MIN]), as an added block. Null if there's no such time.
     */
    fun placeShorter(ctx: PlanContext, p: TodayPlan, taskId: Long): TodayPlan? {
        val w = ctx.window ?: return null
        val c = ctx.config
        val cand = Engine.candidates(ctx.tasks, ctx.day, ctx.scheduledTaskIds, emptySet(), c).find { it.taskId == taskId } ?: return null
        val slot = Engine.freeSlots(occupied(ctx, p, c), w, c).maxByOrNull { it.minutes } ?: return null
        val minutes = minOf(cand.durationMin.toLong(), slot.minutes / 5 * 5)
        if (minutes < MIN_BLOCK_MIN) return null
        val item = PlanItem(p.nextId, taskId, cand.kind, slot.start, minutes, cand.noEstimate)
        return p.copy(accepted = p.accepted + item, nofit = p.nofit - taskId, nextId = p.nextId + 1)
    }

    /** Longest free time left today in minutes (for "doesn't fit": what a shorter block could get). */
    fun longestFree(ctx: PlanContext, p: TodayPlan): Long {
        val w = ctx.window ?: return 0
        return Engine.freeSlots(occupied(ctx, p, ctx.config), w, ctx.config).maxOfOrNull { it.minutes } ?: 0
    }

    /** Minimal mode (FR-PLN-9): the one picked task, placed in the earliest free time, as an added block. */
    fun minimal(ctx: PlanContext, taskId: Long): TodayPlan? {
        val item = placeOne(ctx, TodayPlan(), taskId, 1) ?: return null
        return TodayPlan(accepted = listOf(item), nextId = 2)
    }

    /**
     * Dragging a suggestion (D-32, D-41): snaps among events and added blocks; other suggestions make room.
     * Null = the drop is refused and everything springs back.
     */
    fun dropSuggestion(ctx: PlanContext, p: TodayPlan, id: Long, want: Instant): TodayPlan? {
        val w = ctx.dragWindow ?: return null
        val c = ctx.config
        val cards = p.proposals.map { Layout.Card(it.id, it.start, it.durationMin) }
        val fixed = ctx.busy + p.accepted.map { it.interval }
        val moved = Layout.drop(cards, id, want, fixed, w, c.bufferMin, c.visualMinMin) ?: return null
        val starts = moved.associate { it.id to it.start }
        return p.copy(proposals = p.proposals.map { it.copy(start = starts.getValue(it.id)) })
    }

    /**
     * Dragging an added block (FR-PLN-4): snaps to the nearest free start among events and other added blocks;
     * suggestions in the way make room, like for a dragged suggestion (D-84). Null = refused, everything springs back.
     */
    fun moveAccepted(ctx: PlanContext, p: TodayPlan, id: Long, want: Instant): TodayPlan? {
        val w = ctx.dragWindow ?: return null
        val c = ctx.config
        val item = p.accepted.find { it.id == id } ?: return null
        val fixed = ctx.busy + (p.accepted - item).map { it.interval }
        val start = Layout.nearestFree(item.durationMin, want, fixed, w, c.bufferMin) ?: return null
        val moved = item.copy(start = start)
        val cards = Layout.makeRoom(p.proposals.map { Layout.Card(it.id, it.start, it.durationMin) }, moved.interval, item.start,
            fixed, w, c.bufferMin, c.visualMinMin) ?: return null
        val starts = cards.associate { it.id to it.start }
        return p.copy(
            accepted = p.accepted.map { if (it.id == id) moved else it },
            proposals = p.proposals.map { it.copy(start = starts.getValue(it.id)) },
        )
    }

    /** Longest an added block may get: up to the next obstacle (minus buffer) or the end of the window. */
    fun maxDuration(ctx: PlanContext, p: TodayPlan, id: Long): Long {
        val item = p.accepted.find { it.id == id } ?: return 0
        val w = ctx.dragWindow ?: return item.durationMin
        val c = ctx.config
        val limit = occupied(ctx, p.copy(accepted = p.accepted - item), c)
            .filter { !it.start.isBefore(item.end) || it.overlaps(item.interval) }
            .filter { it.start.isAfter(item.start) }
            .minOfOrNull { it.start.minus(Duration.ofMinutes(c.bufferMin)) } ?: w.end
        val maxMin = Duration.between(item.start, minOf(limit, w.end)).toMinutes()
        return maxOf(MIN_BLOCK_MIN, maxMin / 5 * 5)
    }

    /** Resizing by the bottom edge (D-33): 5-minute steps, at least 10 minutes, never into the next appointment. */
    fun resizeAccepted(ctx: PlanContext, p: TodayPlan, id: Long, durationMin: Long): TodayPlan {
        val max = maxDuration(ctx, p, id)
        val d = (Math.round(durationMin / 5.0) * 5).coerceIn(MIN_BLOCK_MIN, max)
        return p.copy(accepted = p.accepted.map { if (it.id == id) it.copy(durationMin = d) else it })
    }

    const val MIN_BLOCK_MIN = 10L

    /** D-74: below this many free minutes left in the day window, Continue asks "This may be too much". */
    const val TOO_FULL_MIN = 60L

    /** Free minutes left in the day window with the planned blocks (suggestions don't count). Null: no window left. */
    fun freeMinutes(ctx: PlanContext, p: TodayPlan): Long? {
        val w = ctx.window ?: return null
        return Engine.freeSlots(ctx.busy + p.accepted.map { it.interval }, w, ctx.config.copy(minSlotMin = 1)).sumOf { it.minutes }
    }

    /** Planning as much as one likes is fine, but a day with less than an hour free gets one question first (D-74). */
    fun tooFull(ctx: PlanContext, p: TodayPlan): Boolean = (freeMinutes(ctx, p) ?: Long.MAX_VALUE) < TOO_FULL_MIN

    private fun placeOne(ctx: PlanContext, p: TodayPlan, taskId: Long, newId: Long): PlanItem? {
        val c = ctx.config
        val cand = Engine.candidates(ctx.tasks, ctx.day, ctx.scheduledTaskIds, emptySet(), c).find { it.taskId == taskId } ?: return null
        val taken = occupied(ctx, p, c)
        val slots = ctx.window?.let { Engine.freeSlots(taken, it, c) }.orEmpty()
        if (ctx.window == null && !cand.due) return null
        val r = Engine.place(listOf(cand), slots, ctx.day, c, limit = 1, overflow = overflow(ctx, taken))
        val got = r.proposals.firstOrNull() ?: return null
        return PlanItem(newId, got.taskId, got.kind, got.interval.start, got.interval.minutes, got.noEstimate)
    }

    /** D-103: free time outside the day window (rest of the day), for due tasks that find no room inside it. */
    private fun overflow(ctx: PlanContext, taken: List<Interval>): List<Interval> {
        val pw = ctx.planWindow ?: return emptyList()
        return Engine.outside(Engine.freeSlots(taken, pw, ctx.config), ctx.window, ctx.config)
    }

    /** Busy events + added blocks (real length) + suggestion cards (on-screen footprint). */
    private fun occupied(ctx: PlanContext, p: TodayPlan, c: EngineConfig): List<Interval> =
        ctx.busy + p.accepted.map { it.interval } + p.proposals.map { it.footprint(c.visualMinMin) }
}
