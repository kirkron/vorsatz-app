package de.kronhardt.vorsatz.tasks

import androidx.room.withTransaction
import de.kronhardt.vorsatz.data.AttachmentEntity
import de.kronhardt.vorsatz.data.OccurrenceEntity
import de.kronhardt.vorsatz.data.RecurrenceKind
import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.data.TaskStatus
import de.kronhardt.vorsatz.data.VorsatzDatabase
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Everything needed to revert one action exactly (D-30: nothing disappears without a way back). */
data class UndoSnapshot(
    val tasksBefore: List<TaskEntity>,
    val deletedTaskIds: List<Long> = emptyList(),
    val insertedOccurrenceIds: List<Long> = emptyList(),
    val occurrencesBefore: List<OccurrenceEntity> = emptyList(),
    val attachmentsBefore: List<AttachmentEntity> = emptyList(),
    val createdTaskId: Long? = null,
    /** D-117: a deleted task's planned blocks and suggestion log (the cascade and the delete take them). */
    val blocksBefore: List<de.kronhardt.vorsatz.data.PlannedBlockEntity> = emptyList(),
    val logsBefore: List<de.kronhardt.vorsatz.data.SuggestionLogEntity> = emptyList(),
)

/**
 * D-122: what helps a task that keeps being set aside, by what's missing (Fogg, 2009). Ability: [JustStart] (time),
 * [Prep] (something needed first; breaking it down uses the breakdown tunnel). Motivation: [Why] (hope), [With]
 * (pleasure, temptation bundling). Prompt: [NudgeFree] (a notification when there's time). [Clear] removes all.
 */
sealed interface Help {
    data object JustStart : Help
    data class Prep(val title: String) : Help
    data class Why(val text: String) : Help
    data class With(val text: String) : Help
    data object NudgeFree : Help
    data object Clear : Help
}

sealed interface CompletionOutcome {
    val undo: UndoSnapshot
    data class Done(val title: String, val lastPartOf: String?, override val undo: UndoSnapshot) : CompletionOutcome
    data class Rolled(val title: String, val nextDue: LocalDate, val adaptation: Adaptation.Result?, override val undo: UndoSnapshot) : CompletionOutcome
}

class TaskRepository(private val db: VorsatzDatabase, private val clock: Clock = Clock.systemDefaultZone()) {
    private val dao = db.tasks()

    fun observeOpen(): Flow<List<TaskEntity>> = dao.observeOpen()
    suspend fun get(id: Long): TaskEntity? = dao.get(id)
    suspend fun attachments(id: Long): List<AttachmentEntity> = dao.attachments(id)

    /** Create or update from the tunnel (FR-TSK-7). A manual estimate/interval change resets the adaptation baseline (FR-TSK-9). */
    suspend fun save(d: TaskDraft, editId: Long?): Long = db.withTransaction {
        val today = LocalDate.now(clock)
        val rec = d.toRecurrence()
        val estimate = if (d.needsPlanning == true) null else d.estimateMin
        val interval = (rec as? Recurrence.AfterCompletion)?.days
        // D-125: a recurring task has no deadline of its own: a date given for it is when it is due next
        val recurring = rec != Recurrence.None
        val deadline = if (recurring) null else d.deadline
        val deadlineTime = if (recurring) null else d.deadlineTime
        fun firstDue() = if (recurring && d.deadline != null) Schedule.firstDue(rec, d.deadline) else Schedule.firstDue(rec, today)
        val id = if (editId == null) {
            dao.insert(
                TaskEntity(
                    title = d.title.trim(), notes = d.notes.trim(), estimateMin = estimate,
                    deadline = deadline, deadlineTime = deadlineTime, needsPlanning = d.needsPlanning == true,
                    firstStep = d.firstStep.trim(), prepForEventId = d.prepForEventId,
                    recurrenceKind = rec.kind(), rrule = (rec as? Recurrence.Fixed)?.rule?.toRRule(), intervalDays = interval,
                    baselineEstimateMin = estimate, baselineIntervalDays = interval,
                    createdAt = Instant.now(clock), nextDueDate = firstDue(),
                ),
            )
        } else {
            val old = requireNotNull(dao.get(editId))
            val recurrenceChanged = old.recurrence() != rec
            val manualChange = old.estimateMin != estimate || old.intervalDays != interval
            val occurrenceCount = dao.occurrences(editId).size
            dao.update(
                old.copy(
                    title = d.title.trim(), notes = d.notes.trim(), estimateMin = estimate,
                    deadline = deadline, deadlineTime = deadlineTime, needsPlanning = d.needsPlanning == true,
                    firstStep = d.firstStep.trim(),
                    recurrenceKind = rec.kind(), rrule = (rec as? Recurrence.Fixed)?.rule?.toRRule(), intervalDays = interval,
                    nextDueDate = when { recurrenceChanged -> firstDue(); recurring && d.deadline != null -> d.deadline; else -> old.nextDueDate },
                    leadDays = if (recurrenceChanged) 0 else old.leadDays,
                    baselineEstimateMin = if (manualChange) estimate else old.baselineEstimateMin,
                    baselineIntervalDays = if (manualChange || recurrenceChanged) interval else old.baselineIntervalDays,
                    adaptedAtOccurrence = if (manualChange || recurrenceChanged) occurrenceCount else old.adaptedAtOccurrence,
                    lastAdaptation = if (manualChange || recurrenceChanged) null else old.lastAdaptation,
                    startMin = if (old.estimateMin != estimate) null else old.startMin,      // D-122: a new estimate replaces "just start"
                ),
            )
            editId
        }
        // attachments (D-52): keep the draft's list in sync; removed files are cleaned up as orphans later
        dao.deleteAttachmentsExcept(id, d.attachments.map { it.fileName })
        val existing = dao.attachments(id).map { it.fileName }.toSet()
        dao.upsertAttachments(d.attachments.filter { it.fileName !in existing }.map {
            AttachmentEntity(taskId = id, fileName = it.fileName, mimeType = it.mimeType, createdAt = Instant.now(clock))
        })
        id
    }

    /** Check-in Partly / Not done (FR-MON-2): back to the pool with a "carried over" marker; [delta] -1 reverts. */
    suspend fun carry(id: Long, delta: Int) {
        val t = dao.get(id) ?: return
        dao.update(t.copy(carriedOverCount = (t.carriedOverCount + delta).coerceAtLeast(0)))
    }

    /**
     * Reverts a completion made by a check-in whose answer was changed later (FR-PLN-2): a one-off task opens again;
     * a recurring task gets its last occurrence back (due date restored, occurrence removed).
     */
    suspend fun reopen(id: Long) = db.withTransaction {
        val t = dao.get(id) ?: return@withTransaction
        if (t.recurrence() == Recurrence.None) {
            if (t.status == TaskStatus.DONE) dao.update(t.copy(status = TaskStatus.OPEN, lastCompletedAt = null))
            t.parentId?.let { pid -> dao.get(pid)?.let { p -> if (p.status == TaskStatus.DONE) dao.update(p.copy(status = TaskStatus.OPEN, lastCompletedAt = null)) } }
        } else {
            val occ = dao.occurrences(id)
            val last = occ.lastOrNull() ?: return@withTransaction
            dao.deleteOccurrence(last.id)
            // the completion before (or none), so a taken-back Done doesn't leave "done on …" behind
            val before = occ.dropLast(1).lastOrNull()?.completedOn?.atStartOfDay(clock.zone)?.toInstant()
            dao.update(t.copy(nextDueDate = last.dueDate, lastCompletedAt = before))
        }
    }

    /**
     * D-130: takes back a completion from Today's ✓ entry, like [reopen], and returns what Undo needs to complete it again.
     */
    suspend fun uncomplete(id: Long): UndoSnapshot? = db.withTransaction {
        val t = dao.get(id) ?: return@withTransaction null
        val parent = t.parentId?.let { dao.get(it) }?.takeIf { it.status == TaskStatus.DONE }
        val lastOcc = if (t.recurrence() != Recurrence.None) dao.occurrences(id).lastOrNull() else null
        reopen(id)
        UndoSnapshot(tasksBefore = listOfNotNull(t, parent), occurrencesBefore = listOfNotNull(lastOcc))
    }

    /** D-130: done today without a block of today that's marked done: Today shows them at their completion time. */
    suspend fun doneWithoutBlock(day: LocalDate, blocks: List<de.kronhardt.vorsatz.data.PlannedBlockEntity>): List<TaskEntity> {
        val from = day.atStartOfDay(clock.zone).toInstant()
        val doneBlocks = blocks.filter { it.outcome == de.kronhardt.vorsatz.data.BlockOutcome.DONE }.map { it.taskId }.toSet()
        // a parent closed by its last subtask isn't an entry of its own
        // D-128: after midnight the day isn't over yet, so what's done since midnight still belongs to it
        val to = maxOf(day.plusDays(1).atStartOfDay(clock.zone).toInstant(), Instant.now(clock).plusSeconds(1))
        return dao.completedBetween(from, to)
            .filter { it.id !in doneBlocks && (it.recurrence() != Recurrence.None || it.status == TaskStatus.DONE) }
            .filterNot { t -> t.parentId == null && dao.children(t.id).isNotEmpty() }
    }

    /**
     * Breakdown (FR-TSK-3): the subtasks of a needs-planning task. They inherit the parent's deadline; the parent
     * loses the needs-planning flag and completes automatically once all subtasks are done.
     */
    suspend fun addSubtasks(parentId: Long, parts: List<TaskDraft>) = db.withTransaction {
        val p = dao.get(parentId) ?: return@withTransaction
        val now = Instant.now(clock)
        parts.forEach { d ->
            dao.insert(TaskEntity(
                title = d.title.trim(), estimateMin = d.estimateMin, firstStep = d.firstStep.trim(), parentId = parentId,
                deadline = p.deadline, deadlineTime = p.deadlineTime, createdAt = now, baselineEstimateMin = d.estimateMin,
            ))
        }
        if (parts.isNotEmpty()) dao.update(p.copy(needsPlanning = false))
    }

    /** Complete a task (FR-TSK-8). Recurring: record the occurrence, roll the due date, adapt (FR-TSK-9). */
    /** [unplanned] = done without a block (D-107): counts towards [TaskEntity.unplannedStreak]; a block resets it. */
    suspend fun complete(id: Long, actualMin: Int? = null, unplanned: Boolean = false): CompletionOutcome = db.withTransaction {
        val today = LocalDate.now(clock)
        val t = requireNotNull(dao.get(id))
        val rec = t.recurrence()
        if (rec == Recurrence.None) {
            val parent = t.parentId?.let { dao.get(it) }
            dao.update(t.copy(status = TaskStatus.DONE, lastCompletedAt = Instant.now(clock), partlyDoneOn = null, leftMin = null, startMin = null))
            val closeParent = parent != null && parent.status == TaskStatus.OPEN && dao.children(parent.id).none { it.status == TaskStatus.OPEN }
            if (closeParent) dao.update(parent!!.copy(status = TaskStatus.DONE, lastCompletedAt = Instant.now(clock)))
            CompletionOutcome.Done(t.title, parent?.title?.takeIf { closeParent }, UndoSnapshot(listOfNotNull(t, parent.takeIf { closeParent })))
        } else {
            val due = t.nextDueDate ?: today
            val late = ChronoUnit.DAYS.between(due, today).toInt().coerceAtLeast(0)
            val occId = dao.insertOccurrence(OccurrenceEntity(taskId = id, dueDate = due, completedOn = today, daysLate = late, plannedMin = t.estimateMin, actualMin = actualMin))
            val history = dao.occurrences(id).drop(t.adaptedAtOccurrence).map { Adaptation.OccurrenceFacts(it.daysLate, it.plannedMin, it.actualMin) }
            val result = Adaptation.evaluate(t.facts(), history)
            val updatedRec = result.updated.recurrence
            val next = requireNotNull(Schedule.nextDue(updatedRec, due, today))
            var updated = t.copy(nextDueDate = next, lastCompletedAt = Instant.now(clock), unplannedStreak = if (unplanned) t.unplannedStreak + 1 else 0,
                partlyDoneOn = null, leftMin = null, startMin = null)
            if (result.adapted) {
                updated = updated.copy(
                    estimateMin = result.updated.estimateMin, leadDays = result.updated.leadDays,
                    intervalDays = (updatedRec as? Recurrence.AfterCompletion)?.days ?: t.intervalDays,
                    baselineEstimateMin = result.updated.baselineEstimateMin ?: t.baselineEstimateMin,
                    baselineIntervalDays = result.updated.baselineIntervalDays ?: t.baselineIntervalDays,
                    adaptedAtOccurrence = dao.occurrences(id).size,
                    lastAdaptation = AdaptationCodec.encode(today, result),
                )
            }
            dao.update(updated)
            CompletionOutcome.Rolled(t.title, next, result.takeIf { it.adapted }, UndoSnapshot(listOf(t), insertedOccurrenceIds = listOf(occId)))
        }
    }

    /** D-108: partly done on [day] (null clears the marker and what was left). Returns the task as it was, for Undo. */
    suspend fun markPartly(id: Long, day: LocalDate?): TaskEntity? {
        val t = dao.get(id) ?: return null
        dao.update(if (day == null) t.copy(partlyDoneOn = null, leftMin = null) else t.copy(partlyDoneOn = day))
        return t
    }

    /** D-108: "How much is left?"; planned instead of the estimate until the task is done. */
    suspend fun setLeft(id: Long, minutes: Int) { dao.get(id)?.let { dao.update(it.copy(leftMin = minutes)) } }

    /** D-107: "How long did it take?" after a completion without a block: recurring → the latest occurrence, one-off → the task. */
    suspend fun setUnplannedActual(id: Long, minutes: Int) = db.withTransaction {
        val t = dao.get(id) ?: return@withTransaction
        if (t.recurrence() != Recurrence.None) dao.setLastOccurrenceActual(id, minutes) else dao.update(t.copy(actualMin = minutes))
    }

    /** D-96: actual minutes for the latest completion of a recurring task (from a later check-in answer). */
    suspend fun setLastActual(id: Long, minutes: Int?) = dao.setLastOccurrenceActual(id, minutes)

    /** Delete a task and its subtasks (FR-TSK-8). */
    suspend fun delete(id: Long): UndoSnapshot = db.withTransaction {
        val t = requireNotNull(dao.get(id))
        val all = listOf(t) + dao.children(id)
        val occ = dao.occurrencesOf(all.map { it.id })
        val att = dao.attachmentsOf(all.map { it.id })
        val ids = all.map { it.id }
        val blocks = db.planning().blocksOf(ids)
        val logs = db.planning().logsOf(ids)
        dao.delete(all)                                    // occurrences, attachment rows and blocks cascade
        db.planning().deleteLogsOf(ids)                    // D-117: deleting forgets everything about the task
        UndoSnapshot(tasksBefore = all, deletedTaskIds = ids, occurrencesBefore = occ, attachmentsBefore = att, blocksBefore = blocks, logsBefore = logs)
    }

    suspend fun undo(s: UndoSnapshot) = db.withTransaction {
        s.createdTaskId?.let { id -> dao.get(id)?.let { dao.delete(listOf(it)) } }
        s.insertedOccurrenceIds.forEach { dao.deleteOccurrence(it) }
        dao.upsertAll(s.tasksBefore)
        if (s.occurrencesBefore.isNotEmpty()) dao.upsertOccurrences(s.occurrencesBefore)
        if (s.attachmentsBefore.isNotEmpty()) dao.upsertAttachments(s.attachmentsBefore)
        if (s.blocksBefore.isNotEmpty()) db.planning().upsertBlocks(s.blocksBefore)
        if (s.logsBefore.isNotEmpty()) db.planning().restoreLogs(s.logsBefore)
    }

    /** D-122: apply what helps a task that keeps being set aside. Returns the task as it was (for Undo). */
    suspend fun applyHelp(id: Long, help: Help, today: LocalDate): UndoSnapshot? = db.withTransaction {
        val t = dao.get(id) ?: return@withTransaction null
        when (help) {
            Help.JustStart -> dao.update(t.copy(startMin = de.kronhardt.vorsatz.engine.NotToday.START_MIN))
            is Help.Why -> dao.update(t.copy(whyNote = help.text.trim().ifEmpty { null }))
            is Help.With -> dao.update(t.copy(withNote = help.text.trim().ifEmpty { null }))
            Help.NudgeFree -> dao.update(t.copy(nudgeFree = true))
            Help.Clear -> dao.update(t.copy(whyNote = null, withNote = null, startMin = null, nudgeFree = false))
            is Help.Prep -> {
                // a short task that comes first: due on the planned day, so it ranks high
                val prep = dao.insert(TaskEntity(title = help.title.trim(), estimateMin = de.kronhardt.vorsatz.engine.NotToday.PREP_MIN,
                    baselineEstimateMin = de.kronhardt.vorsatz.engine.NotToday.PREP_MIN, deadline = today, createdAt = Instant.now(clock)))
                return@withTransaction UndoSnapshot(emptyList(), createdTaskId = prep)
            }
        }
        UndoSnapshot(listOf(t))
    }

    /** D-122: "What's missing?" was asked on [day]. */
    suspend fun markAsked(id: Long, day: LocalDate) { dao.get(id)?.let { dao.update(it.copy(askedOn = day)) } }
    /** D-122: the free-time notification came today. */
    suspend fun markNudged(id: Long, day: LocalDate) { dao.get(id)?.let { dao.update(it.copy(nudgedOn = day)) } }

    /** D-117: completed one-off tasks (Settings → Planning → Completed tasks). */
    fun observeDone(): Flow<List<TaskEntity>> = dao.observeDone()

    /** D-117: a completed one-off task back to the list (and its parent, if that was closed with it). */
    suspend fun restore(id: Long): UndoSnapshot = db.withTransaction {
        val t = requireNotNull(dao.get(id))
        val parent = t.parentId?.let { dao.get(it) }?.takeIf { it.status == TaskStatus.DONE }
        reopen(id)
        UndoSnapshot(listOfNotNull(t, parent))
    }

    /**
     * D-118: the keep-for limit. Deletes completed one-off tasks done before [before] (with everything about them),
     * and all planning history older than that: blocks, sessions, the suggestion and lock logs, and the occurrences of
     * recurring tasks (their adaptation keeps counting from the right place). Recurring tasks themselves stay.
     */
    suspend fun purgeBefore(before: LocalDate) = db.withTransaction {
        val zone = clock.zone
        val cut = before.atStartOfDay(zone).toInstant()
        val old = dao.doneBefore(cut).filter { t -> dao.children(t.id).none { it.status == TaskStatus.OPEN } }
        if (old.isNotEmpty()) {
            db.planning().deleteLogsOf(old.map { it.id })
            dao.delete(old)
        }
        val occ = dao.occurrencesBefore(before)
        if (occ.isNotEmpty()) {
            dao.deleteOccurrences(occ.map { it.id })
            occ.groupBy { it.taskId }.forEach { (id, gone) ->
                dao.get(id)?.let { t -> dao.update(t.copy(adaptedAtOccurrence = (t.adaptedAtOccurrence - gone.size).coerceAtLeast(0))) }
            }
        }
        db.planning().deleteBlocksBefore(before)
        db.planning().deleteSessionsBefore(before)
        db.planning().deleteLogsBefore(cut)
        db.lock().deleteBefore(cut)
    }
}

// ---- mapping helpers ----

fun TaskEntity.recurrence(): Recurrence = when (recurrenceKind) {
    RecurrenceKind.NONE -> Recurrence.None
    RecurrenceKind.AFTER_COMPLETION -> Recurrence.AfterCompletion(intervalDays ?: 1)
    RecurrenceKind.FIXED -> rrule?.let(FixedRule::fromRRule)?.let { Recurrence.Fixed(it) } ?: Recurrence.None
}

private fun Recurrence.kind() = when (this) {
    Recurrence.None -> RecurrenceKind.NONE
    is Recurrence.AfterCompletion -> RecurrenceKind.AFTER_COMPLETION
    is Recurrence.Fixed -> RecurrenceKind.FIXED
}

fun TaskDraft.toRecurrence(): Recurrence = when (repeat) {
    RepeatKind.FIXED -> fixedRule?.let { Recurrence.Fixed(it) } ?: Recurrence.None
    RepeatKind.AFTER -> Recurrence.AfterCompletion(afterDays)
    else -> Recurrence.None
}

fun TaskEntity.toDraft(): TaskDraft {
    val r = recurrence()
    return TaskDraft(
        // D-125: for a recurring task the date shown and edited is when it is due next
        title = title, needsPlanning = needsPlanning, estimateMin = estimateMin,
        deadline = if (r != Recurrence.None) nextDueDate else deadline, deadlineTime = if (r != Recurrence.None) null else deadlineTime,
        repeat = when (r) { Recurrence.None -> RepeatKind.NONE; is Recurrence.Fixed -> RepeatKind.FIXED; is Recurrence.AfterCompletion -> RepeatKind.AFTER },
        fixedRule = (r as? Recurrence.Fixed)?.rule, afterDays = (r as? Recurrence.AfterCompletion)?.days ?: 3,
        firstStep = firstStep, notes = notes, prepForEventId = prepForEventId,
    )
}

private fun TaskEntity.facts() = Adaptation.TaskFacts(recurrence(), estimateMin, leadDays, baselineEstimateMin, baselineIntervalDays)

/** Compact, locale-free storage of the last adaptation, rendered as localized text by the UI. */
object AdaptationCodec {
    fun encode(on: LocalDate, r: Adaptation.Result): String = buildString {
        append(on)
        r.changes.forEach {
            append('|')
            append(when (it) {
                is Adaptation.Change.EstimateRaised -> "E${it.from}>${it.to}"
                is Adaptation.Change.LeadRaised -> "L+${it.to}"
                is Adaptation.Change.LeadLowered -> "L-${it.to}"
                is Adaptation.Change.IntervalRaised -> "I${it.to}"
            })
        }
        r.reasons.forEach {
            append('|')
            append(when (it) {
                is Adaptation.Reason.TookLonger -> "RT${it.count}/${it.of}"
                is Adaptation.Reason.Late -> "RL${it.count}/${it.of}"
                Adaptation.Reason.OnTimeStreak -> "RO"
            })
        }
    }

    fun decode(s: String): Pair<LocalDate, Adaptation.Result>? = runCatching {
        val parts = s.split('|')
        val changes = mutableListOf<Adaptation.Change>(); val reasons = mutableListOf<Adaptation.Reason>()
        parts.drop(1).forEach { p ->
            when {
                p.startsWith("E") -> p.drop(1).split('>').let { changes += Adaptation.Change.EstimateRaised(it[0].toInt(), it[1].toInt()) }
                p.startsWith("L+") -> changes += Adaptation.Change.LeadRaised(p.drop(2).toInt())
                p.startsWith("L-") -> changes += Adaptation.Change.LeadLowered(p.drop(2).toInt())
                p.startsWith("I") -> changes += Adaptation.Change.IntervalRaised(p.drop(1).toInt())
                p.startsWith("RT") -> p.drop(2).split('/').let { reasons += Adaptation.Reason.TookLonger(it[0].toInt(), it[1].toInt()) }
                p.startsWith("RL") -> p.drop(2).split('/').let { reasons += Adaptation.Reason.Late(it[0].toInt(), it[1].toInt()) }
                p == "RO" -> reasons += Adaptation.Reason.OnTimeStreak
            }
        }
        LocalDate.parse(parts[0]) to Adaptation.Result(changes, reasons, Adaptation.TaskFacts(Recurrence.None, null, 0, null, null))
    }.getOrNull()
}
