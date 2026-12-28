package de.kronhardt.vorsatz.engine

import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.data.TaskStatus
import de.kronhardt.vorsatz.tasks.Recurrence
import de.kronhardt.vorsatz.tasks.recurrence
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The suggestion engine (CONCEPT §8.5, M3). Pure Kotlin, no Android types: deterministic and unit-tested (D-5).
 * All time math works on [Instant]s, so DST days simply have 23 or 25 hours.
 */

/** Half-open time interval [start, end). */
data class Interval(val start: Instant, val end: Instant) {
    init { require(!end.isBefore(start)) { "end before start" } }
    val minutes: Long get() = Duration.between(start, end).toMinutes()
    fun overlaps(o: Interval) = start.isBefore(o.end) && o.start.isBefore(end)
}

/** Settings the engine uses (*default, editable* values from the spec). */
data class EngineConfig(
    val dayStart: LocalTime = LocalTime.of(8, 0),
    val dayEnd: LocalTime = LocalTime.of(22, 0),
    val bufferMin: Long = 5,
    val minSlotMin: Long = 15,
    /** D-114: suggestions a session starts with ([Pace.DEFAULT], or learned). */
    val maxSuggestions: Int = Pace.DEFAULT,
    /** D-114: the learned minutes the first suggestions may take together; null = no limit. */
    val suggestBudgetMin: Long? = null,
    /** Minutes a suggestion card occupies on screen (64 dp at the grid scale, D-31); placement reserves at least this. */
    val visualMinMin: Long = 40,
    val planBlockMin: Int = 30,
    val defaultEstimateMin: Int = 30,
    /** Personal estimate calibration (FR-MON-3); 1.0 until the user accepts a learned factor. */
    val calibration: Double = 1.0,
    val nofitDeadlineDays: Long = 3,
    val weights: Weights = Weights(),
    /** The user's time zone, for calendar dates of instants (e.g. a task's creation day). */
    val zone: ZoneId = ZoneId.systemDefault(),
    /** D-126: the moment of planning, for the recency bonus; null = no bonus (tests, the free-time prompt). */
    val now: java.time.Instant? = null,
    /** D-126: free minutes per coming day (from the calendar), for deadline pressure; missing days count as [Weights.freePerDayMin]. */
    val freeByDay: Map<LocalDate, Long> = emptyMap(),
    /** D-127: a task that must come first (a new deadline today or tomorrow, "Plan it in"). */
    val focusTaskId: Long? = null,
)

/** Scoring constants in one place (§8.5 step 4). Same numbers as the prototype, so both rank alike. */
data class Weights(
    val overdueDeadline: Double = 100.0,
    val deadlineBase: Double = 20.0,
    val deadlineCap: Double = 90.0,
    val planningWorkMin: Double = 120.0,
    val recurringDue: Double = 50.0,
    val recurringPerDayOverdue: Double = 10.0,
    /** D-125: overdue points of a recurring task stop growing after this many days (+50 at most). */
    val recurringOverdueCapDays: Long = 5,
    val recurringEarly: Double = 20.0,
    val agePerDay: Double = 0.5,
    val ageCapDays: Long = 30,
    val perRejection: Double = 15.0,
    /** D-107: per completion in a row without a block (up to [unplannedCap]): habits done anyway yield to other tasks. */
    val perUnplanned: Double = 10.0,
    val unplannedCap: Int = 3,
    /** D-126: deadline pressure = deadlineBase + pressurePerShare · (work ÷ free minutes until the deadline), capped at deadlineCap. */
    val pressurePerShare: Double = 300.0,
    /** D-126: free minutes assumed for a day the calendar wasn't read for. */
    val freePerDayMin: Long = 600,
    /** D-127: added recently (within [recentHours]) with a deadline today or tomorrow: up to this bonus, fading over [recentHours]. */
    val recentBonus: Double = 60.0,
    val recentHours: Long = 48,
)

enum class BlockKind { FULL, PLAN }

/** [due] = it should happen on this day: a recurring task due (or overdue), or a deadline within nofitDeadlineDays (D-103). */
data class Candidate(val taskId: Long, val kind: BlockKind, val durationMin: Int, val noEstimate: Boolean, val score: Double, val deadline: LocalDate?, val due: Boolean = false)

data class Proposal(val taskId: Long, val kind: BlockKind, val interval: Interval, val noEstimate: Boolean)

data class Placement(val proposals: List<Proposal>, val doesntFit: List<Candidate>)

object Engine {

    // ---------------- window & busy time ----------------

    /**
     * The plannable window of [day]: [dayStart, dayEnd] in [zone], starting no earlier than [now].
     * Evening planning for tomorrow passes a [now] before tomorrow's start, so it gets the full window.
     * A dayEnd at or before dayStart means "after midnight" (e.g. 08:00–01:00).
     */
    fun window(day: LocalDate, zone: ZoneId, now: Instant, c: EngineConfig): Interval? {
        val start = day.atTime(c.dayStart).atZone(zone).toInstant()
        val endDay = if (c.dayEnd.isAfter(c.dayStart)) day else day.plusDays(1)
        val end = endDay.atTime(c.dayEnd).atZone(zone).toInstant()
        val from = ceil5(maxOf(start, now))
        return if (from.isBefore(end)) Interval(from, end) else null
    }

    /** Busy intervals from calendar instances: only time-blocking ones (§7.3), clipped to [window]. */
    fun busy(events: List<EventInstance>, window: Interval): List<Interval> =
        events.filter { it.blocksTime }
            .map { Interval(it.begin, it.end) }
            .filter { it.overlaps(window) }
            .map { Interval(maxOf(it.start, window.start), minOf(it.end, window.end)) }

    /** §8.5 steps 1–2: busy ± buffer, merged; the gaps of at least minSlot are the free slots. */
    fun freeSlots(busy: List<Interval>, window: Interval, c: EngineConfig): List<Interval> {
        val buf = Duration.ofMinutes(c.bufferMin)
        val padded = busy.map { Interval(it.start.minus(buf), it.end.plus(buf)) }.sortedBy { it.start }
        val merged = mutableListOf<Interval>()
        for (b in padded) {
            val last = merged.lastOrNull()
            if (last != null && !b.start.isAfter(last.end)) merged[merged.size - 1] = Interval(last.start, maxOf(last.end, b.end)) else merged += b
        }
        val slots = mutableListOf<Interval>()
        var cur = window.start
        for (b in merged) {
            if (!b.end.isAfter(cur)) continue
            if (b.start.isAfter(cur)) {
                val s = Interval(cur, minOf(b.start, window.end))
                if (s.minutes >= c.minSlotMin) slots += s
            }
            cur = maxOf(cur, b.end)
            if (!cur.isBefore(window.end)) break
        }
        if (cur.isBefore(window.end) && Interval(cur, window.end).minutes >= c.minSlotMin) slots += Interval(cur, window.end)
        return slots
    }

    // ---------------- candidates & scoring ----------------

    /**
     * §8.5 step 3: open tasks that could get a block on [day].
     * Excluded: tasks that already have a block that day, parents with open subtasks, recurring tasks not yet due
     * (minus their lead days), and anything in [exclude] (e.g. set aside this session).
     */
    fun candidates(tasks: List<TaskEntity>, day: LocalDate, scheduledTaskIds: Set<Long>, exclude: Set<Long>, c: EngineConfig): List<Candidate> {
        val parentsWithOpenParts = tasks.filter { it.status == TaskStatus.OPEN && it.parentId != null }.mapNotNull { it.parentId }.toSet()
        return tasks.asSequence()
            .filter { it.status == TaskStatus.OPEN && it.id !in scheduledTaskIds && it.id !in exclude && it.id !in parentsWithOpenParts }
            .mapNotNull { t -> score(t, day, c)?.let { s -> t to s } }
            .sortedWith(compareByDescending<Pair<TaskEntity, Double>> { it.second }.thenBy { it.first.createdAt })
            .map { (t, s) ->
                val plan = t.needsPlanning
                val est = t.leftMin ?: t.estimateMin      // D-108: only what is left
                Candidate(
                    taskId = t.id,
                    kind = if (plan) BlockKind.PLAN else BlockKind.FULL,
                    // D-122: "just start" plans only the first minutes, as they are (no calibration)
                    durationMin = if (plan) c.planBlockMin else t.startMin ?: ceil5(((est ?: c.defaultEstimateMin) * c.calibration)),
                    noEstimate = !plan && est == null,
                    score = s,
                    deadline = t.deadline,
                    due = isDue(t, day, c),
                )
            }.toList()
    }

    /** D-103: the task should happen on [day]: recurring and due (or overdue), or a deadline within nofitDeadlineDays. */
    fun isDue(t: TaskEntity, day: LocalDate, c: EngineConfig): Boolean =
        if (t.recurrence() != Recurrence.None) t.nextDueDate != null && !t.nextDueDate.isAfter(day)     // D-125: no deadline of its own
        else t.deadline != null && ChronoUnit.DAYS.between(day, t.deadline) <= c.nofitDeadlineDays

    /**
     * D-103: free time of the day outside the day window (the evening after it first, then the early morning), for
     * due tasks that find no room inside it. [daySlots] = free slots of the whole rest of the day.
     */
    fun outside(daySlots: List<Interval>, window: Interval?, c: EngineConfig): List<Interval> {
        if (window == null) return daySlots
        val after = daySlots.filter { it.end.isAfter(window.end) }.map { Interval(maxOf(it.start, window.end), it.end) }.filter { it.minutes >= c.minSlotMin }
        val before = daySlots.filter { it.start.isBefore(window.start) }.map { Interval(it.start, minOf(it.end, window.start)) }.filter { it.minutes >= c.minSlotMin }
        return after + before.reversed()
    }

    /** §8.5 step 4. Returns null if the task is not a candidate on [day] (recurring, not yet due). */
    fun score(t: TaskEntity, day: LocalDate, c: EngineConfig): Double? {
        val w = c.weights
        var s = 0.0
        val recurring = t.recurrence() != Recurrence.None
        if (recurring) {
            val due = t.nextDueDate ?: return null
            if (due.minusDays(t.leadDays.toLong()).isAfter(day)) return null
            // D-125: overdue points stop growing after a few days, so old chores don't crowd out every deadline
            val late = ChronoUnit.DAYS.between(due, day).coerceIn(0, w.recurringOverdueCapDays)
            s += if (due.isAfter(day)) w.recurringEarly else w.recurringDue + late * w.recurringPerDayOverdue
        }
        // D-125: a recurring task's timing is its due date; a deadline it was created with doesn't count
        if (!recurring) t.deadline?.let { dl ->
            val days = ChronoUnit.DAYS.between(day, dl)
            val work = if (t.needsPlanning) w.planningWorkMin else (t.leftMin ?: t.estimateMin ?: c.defaultEstimateMin).toDouble()
            s += if (days <= 0) w.overdueDeadline else minOf(w.deadlineCap, w.deadlineBase + w.pressurePerShare * work / freeUntil(day, dl, c))
            // D-127: just added with a deadline today or tomorrow: something came up, so it moves up (fading over 48 h)
            c.now?.let { now ->
                val hours = Duration.between(t.createdAt, now).toHours()
                if (days <= 1 && hours in 0 until w.recentHours) s += w.recentBonus * (1 - hours.toDouble() / w.recentHours)
            }
        }
        // the creation day in the user's zone: in UTC, a task added at 00:30 in Berlin would count as created yesterday
        val ageDays = ChronoUnit.DAYS.between(t.createdAt.atZone(c.zone).toLocalDate(), day).coerceIn(0, w.ageCapDays)
        s += ageDays * w.agePerDay
        // D-122: "Not today" no longer lowers the score; the third one within 14 days asks what's missing instead
        s -= minOf(t.unplannedStreak, w.unplannedCap) * w.perUnplanned
        if (t.id == c.focusTaskId) s += FOCUS      // D-127: "Plan it in" puts it first
        return s
    }

    /**
     * D-126: free minutes from [day] up to the day before [deadline]. Days without calendar data count as
     * [Weights.freePerDayMin], so without calendar data the pressure equals the old work ÷ days ÷ 2 rule.
     * At least 1, so a full stretch gives the cap.
     */
    fun freeUntil(day: LocalDate, deadline: LocalDate, c: EngineConfig): Double {
        var sum = 0.0
        var d = day
        while (d.isBefore(deadline)) { sum += (c.freeByDay[d] ?: c.weights.freePerDayMin).toDouble(); d = d.plusDays(1) }
        return maxOf(sum, 1.0)
    }

    private const val FOCUS = 10_000.0

    // ---------------- placement ----------------

    /**
     * §8.5 step 5: greedy, in score order, each into the earliest slot where it fits. A suggestion reserves at
     * least visualMinMin so cards never overlap (D-31); the block keeps its real length. Candidates with a
     * deadline within nofitDeadlineDays that fit nowhere are reported as "doesn't fit today", and so is every task that
     * is longer than the longest free time of the day (D-94: so a long task never just goes missing).
     * D-103: a due candidate that finds no room in [slots] (the day window) goes into [overflow] (the rest of the day,
     * see [outside]) before it counts as "doesn't fit": a full day must not hide what's due (a late shower).
     */
    fun place(cands: List<Candidate>, slots: List<Interval>, day: LocalDate, c: EngineConfig, limit: Int = c.maxSuggestions,
              overflow: List<Interval> = emptyList(), budgetMin: Long? = null): Placement {
        val free = slots.toMutableList()
        val extra = overflow.toMutableList()
        val longest = slots.maxOfOrNull { it.minutes } ?: 0L
        val out = mutableListOf<Proposal>()
        val nofit = mutableListOf<Candidate>()
        var used = 0L
        for (cand in cands) {
            if (out.size >= limit) break
            // D-114: past the learned minutes, only shorter tasks still come in (the first one always does)
            if (budgetMin != null && out.isNotEmpty() && used + cand.durationMin > budgetMin) continue
            val need = maxOf(cand.durationMin.toLong(), c.visualMinMin)
            val i = free.indexOfFirst { it.minutes >= need }
            val pool = if (i >= 0) free else extra
            val j = if (i >= 0) i else if (cand.due) extra.indexOfFirst { it.minutes >= need } else -1
            if (j < 0) {
                if (cand.due) nofit += cand
                continue
            }
            val s = pool[j].start
            out += Proposal(cand.taskId, cand.kind, Interval(s, s.plus(Duration.ofMinutes(cand.durationMin.toLong()))), cand.noEstimate)
            used += cand.durationMin
            val next = ceil5(s.plus(Duration.ofMinutes(need + c.bufferMin)))
            if (next.isBefore(pool[j].end) && Interval(next, pool[j].end).minutes >= c.minSlotMin) pool[j] = Interval(next, pool[j].end) else pool.removeAt(j)
        }
        val placed = out.mapTo(HashSet()) { it.taskId }
        cands.filter { it.taskId !in placed && nofit.none { n -> n.taskId == it.taskId } && maxOf(it.durationMin.toLong(), c.visualMinMin) > longest }
            .forEach { nofit += it }
        return Placement(out, nofit)
    }

    /** The whole pipeline for one planning session (FR-PLN-4). */
    fun suggest(
        day: LocalDate, zone: ZoneId, now: Instant, events: List<EventInstance>, tasks: List<TaskEntity>,
        scheduledTaskIds: Set<Long>, exclude: Set<Long> = emptySet(), c: EngineConfig = EngineConfig(),
    ): Placement {
        val w = window(day, zone, now, c) ?: return Placement(emptyList(), emptyList())
        val slots = freeSlots(busy(events, w), w, c)
        return place(candidates(tasks, day, scheduledTaskIds, exclude, c), slots, day, c)
    }

    // ---------------- helpers ----------------

    fun ceil5(i: Instant): Instant {
        val m = Math.floorDiv(i.epochSecond + 59, 60)            // round seconds up to whole minutes
        return Instant.ofEpochSecond(Math.floorDiv(m + 4, 5) * 5 * 60)
    }

    fun ceil5(x: Double): Int = (kotlin.math.ceil(x / 5.0) * 5).toInt()
}
