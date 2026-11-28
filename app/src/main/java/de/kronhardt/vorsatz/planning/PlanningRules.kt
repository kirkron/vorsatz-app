package de.kronhardt.vorsatz.planning

import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.calendar.EventState
import de.kronhardt.vorsatz.data.PlannedBlockEntity
import de.kronhardt.vorsatz.engine.BlockKind
import java.time.Instant
import java.time.ZoneId

/** Event format of a written block (§7.3). Pure, unit-tested. */
object BlockFormat {
    const val MARKER = "[Vorsatz]"

    /** `<task>`; planning blocks `<planPrefix><task>` (e.g. "Plan: Tax return"). The first step was dropped (D-67). */
    fun title(taskTitle: String, kind: BlockKind, planPrefix: String): String =
        if (kind == BlockKind.PLAN) planPrefix + taskTitle else taskTitle

    /** First line is the marker (secondary key, §7.3), then the task's notes. */
    fun description(notes: String): String = if (notes.isBlank()) MARKER else "$MARKER\n${notes.trim()}"
}

/**
 * Snapshot diff for FR-PLN-6 (a): the today step is done once today's instances differ from the snapshot taken
 * at session start, whatever made the change (this app or Google Calendar). Compared on EVENT_ID, BEGIN, END, TITLE.
 */
object SnapshotDiff {
    data class Key(val eventId: Long, val begin: Instant, val end: Instant, val title: String?)

    fun of(instances: List<EventInstance>): Set<Key> = instances.mapTo(HashSet()) { Key(it.eventId, it.begin, it.end, it.title) }

    fun changed(before: Set<Key>, now: List<EventInstance>): Boolean = before != of(now)
}

/**
 * Reconciliation (§7.3): mapped events that were deleted make their block unscheduled; moved events update the
 * stored start/end (and day). Returns only the blocks that change.
 */
object Reconciler {
    fun reconcile(blocks: List<PlannedBlockEntity>, current: Map<Long, EventState>, zone: ZoneId): List<PlannedBlockEntity> =
        blocks.filter { it.scheduled }.mapNotNull { b ->
            val e = current[b.eventId]
            when {
                e == null || e.deleted -> b.copy(scheduled = false)
                e.start != b.start || e.end != b.end -> b.copy(start = e.start, end = e.end, day = e.start.atZone(zone).toLocalDate())
                else -> null
            }
        }
}

/** FR-PLN-8: "Usually takes you about n min" = median of the last 14 durations; no number with fewer than 3. */
object SessionStats {
    fun usualMinutes(durationsSec: List<Long>): Int? {
        if (durationsSec.size < 3) return null
        val s = durationsSec.sorted()
        val median = if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
        return ((median + 59) / 60).toInt().coerceAtLeast(1)
    }
}

/**
 * The look-ahead quiz (D-72, user request): scrolling alone was too little friction. One event from the look-ahead
 * days is asked about ("When is …?"); a wrong answer brings a different event, so the user can't just search for the
 * one asked. Only events whose title appears on exactly one of the days qualify, so every question has one answer.
 */
object ForesightQuiz {
    data class Question(val key: String, val title: String, val offsetDays: Int)

    fun candidates(days: List<Pair<Int, List<EventInstance>>>): List<Question> {
        val all = days.flatMap { (off, evs) -> evs.mapNotNull { e -> e.title?.trim()?.takeIf { it.isNotEmpty() }?.let { Question(e.instanceKey, it, off) } } }
        val offsetsByTitle = all.groupBy { it.title.lowercase() }.mapValues { (_, qs) -> qs.map { it.offsetDays }.toSet() }
        return all.filter { offsetsByTitle.getValue(it.title.lowercase()).size == 1 }.distinctBy { it.title.lowercase() }
    }

    /** A new question, different from [previous] if there is any other choice; null if no event qualifies. */
    fun next(candidates: List<Question>, previous: Question?, random: kotlin.random.Random): Question? {
        if (candidates.isEmpty()) return null
        val pool = candidates.filter { it.key != previous?.key }.ifEmpty { candidates }
        return pool[random.nextInt(pool.size)]
    }
}
