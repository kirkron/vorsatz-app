package de.kronhardt.vorsatz.today

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kronhardt.vorsatz.calendar.CalendarRepository
import de.kronhardt.vorsatz.calendar.DayWindow
import de.kronhardt.vorsatz.calendar.DeviceCalendar
import de.kronhardt.vorsatz.calendar.EventInstance
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.tasks.recurrence
import de.kronhardt.vorsatz.data.PlanningSessionEntity
import java.time.LocalDate
import java.time.ZoneId

data class TodayState(
    val loading: Boolean = true,
    val day: LocalDate = LocalDate.now(),
    val zone: ZoneId = ZoneId.systemDefault(),
    val calendars: List<DeviceCalendar> = emptyList(),
    val events: List<EventInstance> = emptyList(),
    val error: String? = null,
    /** Today's completed planning session, if any (FR-PLN-14 status card). */
    val plannedToday: PlanningSessionEntity? = null,
    /** Median of the last 14 session durations in minutes; null with fewer than 3 sessions (FR-PLN-8). */
    val usualMinutes: Int? = null,
    /** Events Vorsatz wrote, drawn as "planned" (tertiary). */
    val plannedEventIds: Set<Long> = emptySet(),
    /** Blocked apps are paused right now (FR-LCK-1). */
    val locked: Boolean = false,
    /** FR-LCK-7: shown once, neutrally, when the blocker was switched off. */
    val serviceOffSince: java.time.Instant? = null,
    /** The next scheduled lock (M6), shown so the 7-day field test can be followed. */
    val nextLock: de.kronhardt.vorsatz.trigger.Trigger? = null,
    /** Evening (from 17:00, FR-PLN-10): offer to plan tomorrow. */
    val eveningOffer: Boolean = false,
    val tomorrowPlanned: Boolean = false,
    /** D-128: the date has changed, but [day] (the day before) hasn't ended yet. */
    val afterMidnight: Boolean = false,
    /** Vorsatz's blocks of today by calendar event id: tappable to the task, completable here. */
    val blocks: Map<Long, de.kronhardt.vorsatz.data.PlannedBlockEntity> = emptyMap(),
    /** FR-MON-3: a calibration factor to offer, if any. */
    val calibration: de.kronhardt.vorsatz.monitor.Calibration.Offer? = null,
    /** D-87: the lock isn't set up yet, or set up but the blocker isn't running (e.g. after a reinstall / import). */
    val lockHint: LockHint = LockHint.NONE,
    /** D-130: tasks done today without a block marked done, shown as ✓ at their completion time. */
    val doneWithoutBlock: List<de.kronhardt.vorsatz.data.TaskEntity> = emptyList(),
    /** D-127: a task due today (or tomorrow, once tomorrow is pre-planned) that isn't in the plan: offer to plan it in. */
    val due: DueOffer? = null,
    /** D-132: asked right after saving a task (dialog), see askAfterSave */
    val ask: DueOffer? = null,
) {
    private val byId by lazy { calendars.associateBy { it.id } }
    fun calendarOf(e: EventInstance): DeviceCalendar? = byId[e.calendarId]
}

/** Today's agenda across all visible device calendars (M1, FR-PLN-3 data source). */
class TodayViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = de.kronhardt.vorsatz.calendar.CalendarSelection.repository(app)
    private val planning = (app as VorsatzApp).database.planning()
    private val _state = MutableStateFlow(TodayState())
    val state: StateFlow<TodayState> = _state.asStateFlow()
    private var watching: Job? = null

    /** Snackbars (with Undo) and breakdown requests from the Today tab. */
    sealed interface Event {
        data class Snack(val text: String, val undo: (() -> Unit)?) : Event
        data class Breakdown(val taskId: Long) : Event
    }
    private val _events = kotlinx.coroutines.flow.MutableSharedFlow<Event>(extraBufferCapacity = 4)
    val events: kotlinx.coroutines.flow.SharedFlow<Event> = _events

    /**
     * The check button on a planned block: the same as answering its check-in "Done" (FR-MON-2), or taking that back.
     * A planning block's Done opens the breakdown (FR-TSK-3).
     */
    fun check(block: de.kronhardt.vorsatz.data.PlannedBlockEntity) =
        answer(block, if (block.outcome == de.kronhardt.vorsatz.data.BlockOutcome.DONE) de.kronhardt.vorsatz.data.BlockOutcome.NONE else de.kronhardt.vorsatz.data.BlockOutcome.DONE)

    /**
     * D-112: one answer for a block, as in the check-in notification: Done (then "compared to the plan?"), Partly
     * (then "How much is left?"), Not done (back to the list), or none (taken back). Undo restores the answer before.
     */
    fun answer(block: de.kronhardt.vorsatz.data.PlannedBlockEntity, after: de.kronhardt.vorsatz.data.BlockOutcome) {
        if (after == de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL) { partly(block); return }
        if (after == de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE) { notDone(block); return }
        done(block, after)
    }

    private fun notDone(block: de.kronhardt.vorsatz.data.PlannedBlockEntity) = viewModelScope.launch {
        val app = getApplication<VorsatzApp>()
        val before = block.outcome
        val task = app.tasks.get(block.taskId)
        app.checkIns.answer(block.id, de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE)
        reload()
        _events.emit(Event.Snack(app.getString(R.string.snack_not_done, block.title)) {
            viewModelScope.launch { app.checkIns.answer(block.id, before); task?.let { app.tasks.undo(de.kronhardt.vorsatz.tasks.UndoSnapshot(listOf(it))) }; reload() }
        })
    }

    private fun done(block: de.kronhardt.vorsatz.data.PlannedBlockEntity, after: de.kronhardt.vorsatz.data.BlockOutcome) = viewModelScope.launch {
        val app = getApplication<VorsatzApp>()
        val before = block.outcome
        val effects = app.checkIns.answer(block.id, after)
        reload()
        if (de.kronhardt.vorsatz.monitor.TaskEffect.BREAKDOWN in effects) _events.emit(Event.Breakdown(block.taskId))
        else if (after == de.kronhardt.vorsatz.data.BlockOutcome.DONE) {
            val snack = Event.Snack(app.getString(R.string.snack_checked, block.title)) {
                viewModelScope.launch { app.checkIns.answer(block.id, before); reload() }
            }
            // D-107: like the check-in, a done block asks how it went compared to the plan; the Undo message follows it
            if (block.kind == "FULL") { afterQuestion = snack; _question.value = de.kronhardt.vorsatz.tasks.FinishQuestion.Timing(block.id, block.title) }
            else _events.emit(snack)
        }
    }

    /**
     * D-108: "Partly done" from the block dialog: the check-in's "Partly" (the task is carried over and marked), then
     * "How much is left?". Undo takes the answer back.
     */
    fun partly(block: de.kronhardt.vorsatz.data.PlannedBlockEntity) = viewModelScope.launch {
        val app = getApplication<VorsatzApp>()
        val before = block.outcome
        val task = app.tasks.get(block.taskId)
        app.checkIns.answer(block.id, de.kronhardt.vorsatz.data.BlockOutcome.PARTIAL)
        reload()
        if (block.kind != "FULL") {        // a planning block has no length to count down
            _events.emit(Event.Snack(app.getString(R.string.snack_partly, block.title)) { viewModelScope.launch { app.checkIns.answer(block.id, before); reload() } })
            return@launch
        }
        afterQuestion = Event.Snack(app.getString(R.string.snack_partly, block.title)) {
            viewModelScope.launch { app.checkIns.answer(block.id, before); task?.let { app.tasks.undo(de.kronhardt.vorsatz.tasks.UndoSnapshot(listOf(it))) }; reload() }
        }
        _question.value = de.kronhardt.vorsatz.tasks.FinishQuestion.Left(block.taskId, block.title,
            canBreakdown = task != null && task.recurrence() == de.kronhardt.vorsatz.tasks.Recurrence.None,
            current = task?.leftMin)
    }

    /** D-112: "Other…" in the check-in's "How much is left?" notification: the full question, here. */
    fun askLeft(blockId: Long) = viewModelScope.launch {
        val app = getApplication<VorsatzApp>()
        val b = app.database.planning().block(blockId) ?: return@launch
        val task = app.tasks.get(b.taskId) ?: return@launch
        afterQuestion = null
        _question.value = de.kronhardt.vorsatz.tasks.FinishQuestion.Left(task.id, b.title,
            canBreakdown = task.recurrence() == de.kronhardt.vorsatz.tasks.Recurrence.None, current = task.leftMin)
    }

    fun answerLeft(taskId: Long, minutes: Int) = viewModelScope.launch {
        closeQuestion(); getApplication<VorsatzApp>().tasks.setLeft(taskId, minutes); reload()
    }

    private val _question = MutableStateFlow<de.kronhardt.vorsatz.tasks.FinishQuestion?>(null)
    /** D-107: the timing question after checking a block. */
    val question: StateFlow<de.kronhardt.vorsatz.tasks.FinishQuestion?> = _question
    private var afterQuestion: Event? = null
    private fun closeQuestion() { _question.value = null; afterQuestion?.let { _events.tryEmit(it) }; afterQuestion = null }
    fun answerTiming(blockId: Long, timing: de.kronhardt.vorsatz.monitor.Timing) = viewModelScope.launch {
        closeQuestion(); getApplication<VorsatzApp>().checkIns.setTiming(blockId, timing); reload()
    }
    fun dismissQuestion() = closeQuestion()

    // ---------------- editing a block from Today (D-73) ----------------

    private val writer by lazy { de.kronhardt.vorsatz.calendar.EventWriter(getApplication<Application>().contentResolver) }

    /** Moves/resizes a block in the calendar; the check-in follows the new end. */
    fun editBlock(block: de.kronhardt.vorsatz.data.PlannedBlockEntity, start: java.time.Instant, minutes: Long) = viewModelScope.launch {
        val app = getApplication<VorsatzApp>()
        val end = start.plus(java.time.Duration.ofMinutes(minutes))
        runCatching { writer.update(block.eventId, start, end) }.onFailure { e -> _events.emit(Event.Snack(app.getString(R.string.s_write_failed, e.message ?: ""), null)); return@launch }
        val nb = block.copy(start = start, end = end, day = start.atZone(java.time.ZoneId.systemDefault()).toLocalDate())
        planning.updateBlock(nb); app.checkIns.schedule(nb)
        reload()
        _events.emit(Event.Snack(app.getString(R.string.snack_block_moved, block.title), {
            viewModelScope.launch {
                writer.update(block.eventId, block.start, block.end); planning.updateBlock(block); app.checkIns.schedule(block); reload()
            }
        }))
    }

    /** Removes a block from the calendar (with Undo, which writes it again). */
    fun removeBlock(block: de.kronhardt.vorsatz.data.PlannedBlockEntity) = viewModelScope.launch {
        val app = getApplication<VorsatzApp>()
        runCatching { writer.delete(block.eventId) }
        planning.updateBlock(block.copy(scheduled = false)); app.checkIns.cancel(block.id)
        reload()
        _events.emit(Event.Snack(app.getString(R.string.snack_block_removed, block.title), {
            viewModelScope.launch {
                val notes = app.tasks.get(block.taskId)?.notes.orEmpty()
                val id = writer.insert(block.calendarId, de.kronhardt.vorsatz.calendar.NewEvent(block.title,
                    de.kronhardt.vorsatz.planning.BlockFormat.description(notes), block.start, block.end),
                    java.time.ZoneId.systemDefault(), de.kronhardt.vorsatz.planning.SessionViewModel.REMINDER_MIN)
                val back = block.copy(eventId = id, scheduled = true)
                planning.updateBlock(back); app.checkIns.schedule(back); reload()
            }
        }))
    }

    /** D-105: "I can plan during this" for a calendar event. */
    fun setEventUnlocked(eventId: Long, unlocked: Boolean) = viewModelScope.launch {
        de.kronhardt.vorsatz.calendar.CalendarSelection.setUnlocked(getApplication(), eventId, unlocked)
        reload()
    }

    fun acceptCalibration(o: de.kronhardt.vorsatz.monitor.Calibration.Offer) = viewModelScope.launch {
        val app = getApplication<VorsatzApp>()
        app.calibration.accept(o)
        _events.emit(Event.Snack(app.getString(R.string.calib_snack, de.kronhardt.vorsatz.monitor.CheckInRules.example(o.ratio).second), null))
        reload()
    }

    fun declineCalibration(o: de.kronhardt.vorsatz.monitor.Calibration.Offer) = viewModelScope.launch { getApplication<VorsatzApp>().calibration.decline(o); reload() }

    /** Start watching once READ_CALENDAR is granted; reloads on every provider change. */
    fun start() {
        if (watching != null) return
        watching = viewModelScope.launch {
            repo.changes().collect { reload() }
        }
        // D-130: a task completed in Tasks, a check-in answered from the notification or a re-plan shows here at once
        viewModelScope.launch {
            getApplication<VorsatzApp>().database.invalidationTracker
                .createFlow("tasks", "planned_blocks", "planning_sessions", "occurrences", emitInitialState = false)
                .collect { reload() }
        }
    }

    /** D-130: the ✓ of a task done without a block: takes the completion back (Undo completes it again). */
    fun uncomplete(task: de.kronhardt.vorsatz.data.TaskEntity) = viewModelScope.launch {
        val app = getApplication<VorsatzApp>()
        val snap = app.tasks.uncomplete(task.id) ?: return@launch
        reload()
        _events.emit(Event.Snack(app.getString(R.string.snack_uncompleted, task.title)) { viewModelScope.launch { app.tasks.undo(snap); reload() } })
    }

    /** Called on every resume: picks up a new day after midnight and any time-zone change. */
    fun refresh() {
        if (watching != null) viewModelScope.launch { reload() }
    }

    suspend fun reload() {
        val zone = ZoneId.systemDefault()
        val day = getApplication<VorsatzApp>().trigger.planningDay()     // D-128: after midnight still the day before
        runCatching {
            val (from, to) = DayWindow.queryRange(day, zone)
            repo.calendars() to DayWindow.forDay(repo.instances(from, to), day, zone)
        }.onSuccess { (cals, events) ->
            val durations = planning.recentDurations(14)
            val blocks = planning.blocksOn(day)
            _state.value = TodayState(
                loading = false, day = day, zone = zone, calendars = cals, events = events,
                plannedToday = planning.observeCompletedFor(day).first(),
                usualMinutes = de.kronhardt.vorsatz.planning.SessionStats.usualMinutes(durations),
                plannedEventIds = planning.observeScheduledEventIds().first().toSet(),
                locked = (getApplication<VorsatzApp>()).lock.isBlocking(),
                nextLock = (getApplication<VorsatzApp>()).trigger.scheduled,
                eveningOffer = !java.time.LocalTime.now(zone).isBefore(EVENING_FROM) || LocalDate.now(zone) != day,
                afterMidnight = LocalDate.now(zone) != day,
                tomorrowPlanned = (getApplication<VorsatzApp>()).trigger.isPreplanned(day.plusDays(1)),
                blocks = blocks.associateBy { it.eventId },
                doneWithoutBlock = getApplication<VorsatzApp>().tasks.doneWithoutBlock(day, blocks),
                due = dueOffer(day, blocks),
                ask = _state.value.ask,
                calibration = (getApplication<VorsatzApp>()).calibration.offer(),
                serviceOffSince = _state.value.serviceOffSince ?: (getApplication<VorsatzApp>()).lock.takeServiceOffNotice(),
                lockHint = lockHint(),
            )
        }.onFailure { e ->
            _state.value = _state.value.copy(loading = false, error = e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * D-127: only once the day (or the next one) has a plan, so the plan misses it; before that the session ranks it
     * first anyway. One-off tasks without a block on that day; "Not now" hides a task for that day.
     */
    private suspend fun dueOffer(day: LocalDate, blocks: List<de.kronhardt.vorsatz.data.PlannedBlockEntity>, onlyId: Long? = null): DueOffer? {
        val app = getApplication<VorsatzApp>()
        val open = app.tasks.observeOpen().first().filter { it.recurrence() == de.kronhardt.vorsatz.tasks.Recurrence.None && !it.needsPlanning && (onlyId == null || it.id == onlyId) }
        val hidden = if (onlyId != null) emptySet() else prefs().getStringSet(KEY_DUE_HIDDEN, emptySet()).orEmpty()
        fun pick(d: LocalDate, inPlan: Set<Long>) = open.firstOrNull { it.deadline == d && it.id !in inPlan && "$d:${it.id}" !in hidden }
        if (planning.observeCompletedFor(day).first() != null) pick(day, blocks.mapTo(HashSet()) { it.taskId })?.let { return DueOffer(it, false) }
        val next = day.plusDays(1)
        if (app.trigger.isPreplanned(next)) pick(next, planning.blocksOn(next).mapTo(HashSet()) { it.taskId })?.let { return DueOffer(it, true) }
        return null
    }

    /** D-132: a task just saved with a deadline the plan misses gets the "Plan it in" question at once, not only on Today. */
    fun askAfterSave(id: Long) = viewModelScope.launch {
        val day = getApplication<VorsatzApp>().trigger.planningDay()
        _state.value = _state.value.copy(ask = runCatching { dueOffer(day, planning.blocksOn(day), onlyId = id) }.getOrNull())
    }

    fun closeAsk() { _state.value = _state.value.copy(ask = null) }

    fun dismissDue(d: DueOffer) = viewModelScope.launch {
        val key = "${d.task.deadline}:${d.task.id}"
        // only this and later days are kept, so the set doesn't grow
        val keep = prefs().getStringSet(KEY_DUE_HIDDEN, emptySet()).orEmpty().filter { runCatching { !LocalDate.parse(it.substringBefore(':')).isBefore(_state.value.day) }.getOrDefault(false) }
        prefs().edit().putStringSet(KEY_DUE_HIDDEN, (keep + key).toSet()).apply()
        reload()
    }

    private fun prefs() = getApplication<VorsatzApp>().getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    /** D-87: neutral and dismissable ("Not now"), so it never nags; a dismissed blocker hint returns only after the blocker was on again. */
    private fun lockHint(): LockHint {
        val app = getApplication<VorsatzApp>()
        return when {
            app.lock.setupDate == null -> if (prefs().getBoolean(KEY_SETUP_HINT_DISMISSED, false)) LockHint.NONE else LockHint.SET_UP
            !app.lock.serviceEnabled() -> if (prefs().getBoolean(KEY_BLOCKER_HINT_DISMISSED, false)) LockHint.NONE else LockHint.BLOCKER_OFF
            else -> LockHint.NONE
        }
    }

    fun dismissLockHint() {
        val key = when (_state.value.lockHint) {
            LockHint.SET_UP -> KEY_SETUP_HINT_DISMISSED
            LockHint.BLOCKER_OFF -> KEY_BLOCKER_HINT_DISMISSED
            LockHint.NONE -> return
        }
        prefs().edit().putBoolean(key, true).apply()
        _state.value = _state.value.copy(lockHint = LockHint.NONE, serviceOffSince = null)
    }

    companion object {
        const val KEY_SETUP_HINT_DISMISSED = "setup_hint_dismissed"
        const val KEY_BLOCKER_HINT_DISMISSED = "blocker_hint_dismissed"
        /** D-87: the lock setup was opened once on first run; it isn't forced again. */
        const val KEY_SETUP_OFFERED = "lock_setup_offered"
        /** D-127: due-today offers set aside with "Not now" ("date:taskId"). */
        const val KEY_DUE_HIDDEN = "due_offer_hidden"
    }
}

/** D-127: "‘X’ is due today: plan it in"; [tomorrow] = due on the pre-planned next day. */
data class DueOffer(val task: de.kronhardt.vorsatz.data.TaskEntity, val tomorrow: Boolean)

/** D-87: what Today says about the lock. */
enum class LockHint { NONE, SET_UP, BLOCKER_OFF }

/** FR-PLN-10: sessions after 17:00 (default, editable later) offer "Plan tomorrow". */
val EVENING_FROM: java.time.LocalTime = java.time.LocalTime.of(17, 0)
