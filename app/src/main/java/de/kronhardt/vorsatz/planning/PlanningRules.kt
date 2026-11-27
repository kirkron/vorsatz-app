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

    /** `<task>` or `<task> · <first step>`; planning blocks `<planPrefix><task>` (e.g. "Plan: Tax return"). */
    fun title(taskTitle: String, firstStep: String, kind: BlockKind, planPrefix: String): String = when {
        kind == BlockKind.PLAN -> planPrefix + taskTitle
        firstStep.isNotBlank() -> "$taskTitle · ${firstStep.trim()}"
        else -> taskTitle
    }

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
