package de.kronhardt.vorsatz.engine

import java.time.Duration
import java.time.Instant

/**
 * Interaction geometry of the planning day view (FR-PLN-3/4), pure and unit-tested:
 * drag snapping (D-32), suggestions making room (D-41), side-by-side layout (D-40).
 */
object Layout {

    /**
     * Nearest valid start for a block of [durationMin] near [want] (D-32): inside [window], not overlapping any of
     * [others] including the buffer. Searches outward in 5-minute steps; null if nothing fits ("springs back").
     */
    fun nearestFree(durationMin: Long, want: Instant, others: List<Interval>, window: Interval, bufferMin: Long): Instant? {
        val d = Duration.ofMinutes(durationMin)
        val buf = Duration.ofMinutes(bufferMin)
        val lo = window.start
        val hi = window.end.minus(d)
        if (hi.isBefore(lo)) return null
        val base = snap5(want)
        fun ok(s: Instant) = !s.isBefore(lo) && !s.isAfter(hi) &&
            others.all { o -> !s.plus(d).isAfter(o.start.minus(buf)) || !s.isBefore(o.end.plus(buf)) }
        val maxSteps = Duration.between(lo, window.end).toMinutes() / 5 + 1
        for (k in 0..maxSteps) {
            val candidates = if (k == 0L) listOf(base) else listOf(base.minus(Duration.ofMinutes(5 * k)), base.plus(Duration.ofMinutes(5 * k)))
            candidates.firstOrNull(::ok)?.let { return it }
        }
        return null
    }

    /** A suggestion card in the day view: its real block plus the on-screen footprint (≥ visualMinMin, D-31). */
    data class Card(val id: Long, val start: Instant, val durationMin: Long) {
        fun footprint(visualMinMin: Long) = Interval(start, start.plus(Duration.ofMinutes(maxOf(durationMin, visualMinMin))))
        val block get() = Interval(start, start.plus(Duration.ofMinutes(durationMin)))
    }

    /**
     * Dropping suggestion [draggedId] at [want] (D-41). [fixed] = calendar events and added blocks, which never move.
     * The dragged card snaps to the nearest free start among the fixed items. Every other suggestion whose footprint
     * then overlaps the dragged card's footprint moves: first to the dragged card's original start if it fits there
     * (swap), otherwise to its own nearest free position. If any of them has nowhere to go, the drop is refused (null)
     * and everything stays as it was. Returns all cards with their new starts.
     */
    fun drop(
        cards: List<Card>, draggedId: Long, want: Instant, fixed: List<Interval>, window: Interval,
        bufferMin: Long, visualMinMin: Long,
    ): List<Card>? {
        val dragged = cards.first { it.id == draggedId }
        val newStart = nearestFree(dragged.durationMin, want, fixed, window, bufferMin) ?: return null
        val moved = dragged.copy(start = newStart)
        val others = makeRoom(cards.filter { it.id != draggedId }, moved.footprint(visualMinMin), dragged.start, fixed, window, bufferMin, visualMinMin)
            ?: return null
        val byId = others.associateBy { it.id }
        return cards.map { if (it.id == draggedId) moved else byId.getValue(it.id) }
    }

    /**
     * Suggestions make room for something that now takes [taken] (D-41, D-84): every card whose footprint overlaps it
     * moves, first to [freedStart] (where the moved thing came from, a swap) if it fits there, otherwise to its own
     * nearest free position. [fixed] never moves. Null if any displaced card has nowhere to go.
     */
    fun makeRoom(
        cards: List<Card>, taken: Interval, freedStart: Instant, fixed: List<Interval>, window: Interval,
        bufferMin: Long, visualMinMin: Long,
    ): List<Card>? {
        val displaced = cards.filter { it.footprint(visualMinMin).overlaps(taken) }
        val result = cards.associateBy { it.id }.toMutableMap()
        val placed = mutableListOf(taken)
        placed += cards.filter { it !in displaced }.map { it.footprint(visualMinMin) }
        for (c in displaced) {
            val obstacles = fixed + placed
            val len = maxOf(c.durationMin, visualMinMin)
            val swapOk = nearestFree(len, freedStart, obstacles, window, bufferMin) == freedStart
            val start = if (swapOk) freedStart else nearestFree(len, c.start, obstacles, window, bufferMin) ?: return null
            val nc = c.copy(start = start)
            result[c.id] = nc
            placed += nc.footprint(visualMinMin)
        }
        return cards.map { result.getValue(it.id) }
    }

    /** Column of an entry within its overlap cluster (D-40). */
    data class Lane(val lane: Int, val lanes: Int)

    /**
     * Side-by-side layout (D-40): entries that overlap in time form a cluster (transitively); each gets the first free
     * column, and every entry in a cluster shares the cluster's column count. Touching (end == start) is not overlap.
     */
    fun lanes(items: List<Interval>): List<Lane> {
        val order = items.indices.sortedWith(compareBy<Int> { items[it].start }.thenByDescending { items[it].end })
        val lane = IntArray(items.size)
        val count = IntArray(items.size)
        var cluster = mutableListOf<Int>()
        var clusterEnd: Instant? = null
        fun flush() { val n = (cluster.maxOfOrNull { lane[it] } ?: -1) + 1; cluster.forEach { count[it] = n }; cluster = mutableListOf() }
        for (i in order) {
            val cur = items[i]
            if (clusterEnd != null && !cur.start.isBefore(clusterEnd)) { flush(); clusterEnd = null }
            val used = cluster.filter { j -> items[j].end.isAfter(cur.start) }.map { j -> lane[j] }.toSet()
            var l = 0; while (l in used) l++
            lane[i] = l
            cluster += i
            clusterEnd = if (clusterEnd == null || cur.end.isAfter(clusterEnd)) cur.end else clusterEnd
        }
        flush()
        return items.indices.map { Lane(lane[it], count[it]) }
    }

    fun snap5(i: Instant): Instant = Instant.ofEpochSecond(Math.floorDiv(i.epochSecond + 150, 300) * 300)
}
