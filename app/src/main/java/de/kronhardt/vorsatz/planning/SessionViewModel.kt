package de.kronhardt.vorsatz.planning

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import de.kronhardt.vorsatz.BuildConfig
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.calendar.CalendarRepository
import de.kronhardt.vorsatz.calendar.DayWindow
import de.kronhardt.vorsatz.calendar.DeviceCalendar
import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.calendar.EventWriter
import de.kronhardt.vorsatz.calendar.NewEvent
import de.kronhardt.vorsatz.calendar.WriteTarget
import de.kronhardt.vorsatz.data.PlannedBlockEntity
import de.kronhardt.vorsatz.data.PlanningSessionEntity
import de.kronhardt.vorsatz.data.SessionMode
import de.kronhardt.vorsatz.data.SuggestionAction
import de.kronhardt.vorsatz.data.SuggestionLogEntity
import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.data.TaskStatus
import de.kronhardt.vorsatz.data.TodayResult
import de.kronhardt.vorsatz.engine.Candidate
import de.kronhardt.vorsatz.engine.Engine
import de.kronhardt.vorsatz.engine.EngineConfig
import de.kronhardt.vorsatz.engine.Interval
import de.kronhardt.vorsatz.engine.Layout
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** YESTERDAY = check-in leftovers (FR-PLN-2); RECHECK = the morning after evening pre-planning (FR-PLN-10, FR-TRG-5). */
enum class SessionStep { YESTERDAY, RECHECK, TODAY, MINIMAL, FORESIGHT, DONE }

/** One section of the foresight screen (FR-PLN-7). */
data class ForesightDay(val offsetDays: Int, val date: LocalDate, val events: List<EventInstance>, val due: List<TaskEntity>,
                        /** D-129: a lighter day around this appointment. */ val lightFor: String? = null)

/** Minimal mode's answer (FR-PLN-9): not chosen yet, "nothing today", or one task. */
sealed interface MinimalPick { data object None : MinimalPick; data class Task(val id: Long) : MinimalPick }

data class SessionUi(
    val loading: Boolean = true,
    val step: SessionStep = SessionStep.TODAY,
    val day: LocalDate = LocalDate.now(),
    val zone: ZoneId = ZoneId.systemDefault(),
    val now: Instant = Instant.now(),
    val config: EngineConfig = EngineConfig(),
    /** The plannable part of the day (from now); null when the day window is over. */
    val window: Interval? = null,
    /** D-74: the whole rest of the day (until midnight); blocks can be placed anywhere in it. */
    val planWindow: Interval? = null,
    /** The whole day window (dayStart–dayEnd) drawn by the grid. */
    val grid: Interval? = null,
    val events: List<EventInstance> = emptyList(),
    val calendars: List<DeviceCalendar> = emptyList(),
    /** Events Vorsatz wrote (drawn as "planned", in tertiary). */
    val plannedEventIds: Set<Long> = emptySet(),
    val tasks: Map<Long, TaskEntity> = emptyMap(),
    val plan: TodayPlan = TodayPlan(),
    /** D-92: what the Undo button in the bottom bar would undo (latest change first); null = nothing to undo. */
    val undoLabel: String? = null,
    /** FR-PLN-6 (a): today's instances differ from the session-start snapshot. */
    val changed: Boolean = false,
    val minimalCandidates: List<Candidate> = emptyList(),
    val minimalPick: MinimalPick? = null,
    val foresight: List<ForesightDay> = emptyList(),
    /** D-72: the look-ahead quiz; null = nothing to ask about (then scrolling to the end is enough). */
    val quiz: ForesightQuiz.Question? = null,
    val quizSolved: Boolean = false,
    val quizMissed: Boolean = false,
    val written: Int = 0,
    /** D-114: the learned number of suggestions for this session (stated on screen); null = the default. */
    val pace: de.kronhardt.vorsatz.engine.Pace.Result? = null,
    /** D-129: this day is a lighter day around this appointment (fewer suggestions). */
    val lightFor: String? = null,
    val result: TodayResult? = null,
    val writeTargets: List<DeviceCalendar> = emptyList(),
    val error: String? = null,
    /** Tasks that already have a block on this day (§8.5 step 3: not suggested again). */
    val scheduledTaskIds: Set<Long> = emptySet(),
    /** Evening pre-planning: this session plans tomorrow (FR-PLN-10). */
    val evening: Boolean = false,
    /** Yesterday card (FR-PLN-2): yesterday's blocks with their answers, and emergency uses. */
    val yesterday: List<PlannedBlockEntity> = emptyList(),
    val yesterdayEmergency: Int = 0,
    val showsYesterday: Boolean = false,
    /** D-122: the task to ask "What's missing?" about (after its third "Not today" within 14 days). */
    val askMissing: Long? = null,
) {
    /** D-104: the real today (the planned day is tomorrow in the evening): relative dates ("tomorrow") count from here. */
    val realToday: LocalDate get() = if (evening) day.minusDays(1) else day
    /** Steps in this session: (Yesterday) → today → foresight. */
    val totalSteps: Int get() = if (showsYesterday) 3 else 2
    /** The today step may continue: something changed (here or in Calendar), or blocks are waiting to be written. */
    val canContinue: Boolean get() = changed || plan.hasWrites
    /** Events of committed blocks that are part of the plan (or taken out): not busy time any more (D-73). */
    val hiddenEventIds: Set<Long> get() = (plan.accepted + plan.removed).mapNotNullTo(HashSet()) { it.committed?.eventId }
    fun ctx(): PlanContext = PlanContext(day, window, Engine.busy(events.filterNot { it.eventId in hiddenEventIds }, planWindow ?: window ?: Interval(now, now)),
        tasks.values.toList(), scheduledTaskIds, config, planWindow)
    /** D-74: is the day (window) almost full with the planned blocks? */
    fun tooFull(): Boolean = PlanOps.tooFull(ctx(), plan)
}

/** A snackbar to show; [undo] restores the state before the action (D-30). */
data class SessionSnack(val text: String, val undo: (() -> Unit)? = null)

/**
 * The planning session (FR-PLN-1 … -12, M4): today step with suggestions → foresight → end note.
 * Lives as long as the activity, so leaving and coming back keeps the progress ("Your progress is kept").
 */
class SessionViewModel(app: Application) : AndroidViewModel(app) {
    private val vapp = app as VorsatzApp
    private val calendarRepo = de.kronhardt.vorsatz.calendar.CalendarSelection.repository(app)
    private val writer = EventWriter(app.contentResolver)
    private val db = vapp.database

    private val _ui = MutableStateFlow(SessionUi())
    val ui: StateFlow<SessionUi> = _ui.asStateFlow()
    private val _snacks = MutableSharedFlow<SessionSnack>(extraBufferCapacity = 4)
    val snacks: SharedFlow<SessionSnack> = _snacks

    private var snapshot: Set<SnapshotDiff.Key> = emptySet()
    private var sessionId: Long? = null
    private var startedAt: Instant = Instant.now()
    private var watching: Job? = null
    private var mode = SessionMode.NORMAL

    /** A running, unfinished session for the same target day (today, or tomorrow when planning in the evening). */
    fun active(tomorrow: Boolean): Boolean {
        val u = _ui.value
        val target = vapp.trigger.planningDay().plusDays(if (tomorrow) 1 else 0)
        return sessionId != null && u.step != SessionStep.DONE && u.day == target && u.evening == tomorrow
    }

    private fun str(id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)

    /**
     * Starts a session for today, or keeps the running one. [visualMinMin] = minutes a suggestion card needs on
     * screen at the current font scale (D-31).
     */
    fun start(visualMinMin: Long, tomorrow: Boolean = false, focusTaskId: Long? = null) {
        if (active(tomorrow) && focusTaskId == null) return
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        // D-128: "tomorrow" is the day after the planning day, so at 00:25 it is the coming morning, not the day after
        val day = vapp.trigger.planningDay().plusDays(if (tomorrow) 1 else 0)
        // FR-MON-3: the calibration factor, only once the user accepted it
        // D-127: [focusTaskId] = "Plan it in" from Today; it is suggested first
        var config = EngineConfig(visualMinMin = visualMinMin, calibration = vapp.calibration.applied, zone = zone, now = now, focusTaskId = focusTaskId)
        startedAt = now
        // the morning after evening pre-planning starts with the re-check (FR-PLN-10)
        val recheck = !tomorrow && vapp.trigger.isPreplanned(day)
        undos.clear()
        _ui.value = SessionUi(loading = true, day = day, zone = zone, now = now, config = config, evening = tomorrow,
            // D-132: "Plan it in" is already a change to the plan, so the "Still fine?" question is skipped
            step = if (recheck && focusTaskId == null) SessionStep.RECHECK else SessionStep.TODAY)
        watching?.cancel()
        viewModelScope.launch {
            reconcile(zone)
            launch { runCatching { vapp.blocklist.reconcileInstalled() } }   // FR-LCK-3: catch missed installs
            mode = when {
                tomorrow -> SessionMode.EVENING
                recheck -> SessionMode.RECHECK
                db.planning().observeCompletedFor(day).first() != null -> SessionMode.VOLUNTARY
                else -> SessionMode.NORMAL
            }
            if (tomorrow) vapp.trigger.recordEveningStart(now.atZone(zone).toLocalTime())   // FR-PLN-13 learning
            // the app was closed mid-session (or restarted): pick the open one up again rather than leave it dangling
            val open = db.planning().openSession(day, mode, now.minus(Duration.ofMinutes(SESSION_RESUME_MIN)))
            if (open != null) startedAt = open.startedAt
            sessionId = open?.id ?: db.planning().insertSession(PlanningSessionEntity(forDate = day, startedAt = now, mode = mode))
            val events = loadDay(day, zone)
            snapshot = SnapshotDiff.of(events)
            val tasks = vapp.tasks.observeOpen().first().associateBy { it.id }
            val dayBlocks = db.planning().blocksOn(day)
            val scheduled = dayBlocks.mapTo(HashSet()) { it.taskId }
            val cals = calendarRepo.calendars()
            // D-126: free time of the coming weeks, so a deadline weighs by how much room is left before it
            config = config.copy(freeByDay = freeByDay(day, zone, now, config))
            val window = Engine.window(day, zone, now, config)
            val fullDay = config.copy(dayStart = java.time.LocalTime.MIDNIGHT, dayEnd = java.time.LocalTime.MIDNIGHT)
            val s = _ui.value.copy(
                loading = false, events = events, calendars = cals, tasks = tasks, window = window,
                // D-74: the grid shows the whole day, 00:00–24:00
                grid = Engine.window(day, zone, day.atStartOfDay(zone).toInstant(), fullDay),
                planWindow = Engine.window(day, zone, now, fullDay),
                plannedEventIds = plannedEventIds(), writeTargets = WriteTarget.candidates(getApplication(), cals), scheduledTaskIds = scheduled,
            )
            // FR-PLN-2: the Yesterday card first, in normal mode, if yesterday had blocks
            val yesterday = if (mode == SessionMode.NORMAL) db.planning().blocksOn(day.minusDays(1)) else emptyList()
            val emergency = if (yesterday.isNotEmpty())
                db.lock().emergencyCount(day.minusDays(1).atStartOfDay(zone).toInstant(), day.atStartOfDay(zone).toInstant()) else 0
            // D-73: today's blocks that haven't started yet are editable in the grid
            val windowStart = Engine.window(day, zone, now, fullDay)?.start
            val committed = dayBlocks.filter { windowStart != null && !it.start.isBefore(windowStart) }.mapIndexed { i, b ->
                val dur = Duration.between(b.start, b.end).toMinutes()
                PlanItem(i + 1L, b.taskId, de.kronhardt.vorsatz.engine.BlockKind.valueOf(b.kind), b.start, dur, false,
                    PlanItem.Committed(b.id, b.eventId, b.title, b.start, dur))
            }
            var withCommitted = s.copy(plan = TodayPlan(accepted = committed))
            // D-114: free time of the day window, recorded per session; the learned pace sets how many suggestions start
            val freeMin = window?.let { w -> Engine.freeSlots(withCommitted.ctx().busy, w, config).sumOf { it.minutes }.toInt() } ?: 0
            sessionId?.let { id -> db.planning().session(id)?.let { db.planning().updateSession(it.copy(freeMin = freeMin)) } }
            val pace = runCatching { vapp.pacing.learn(day, freeMin) }.getOrNull()
            if (pace != null) {
                val already = committed.size
                val usedMin = committed.sumOf { it.durationMin }
                withCommitted = withCommitted.copy(pace = pace, config = config.copy(
                    maxSuggestions = maxOf(1, pace.count - already), suggestBudgetMin = maxOf(30L, pace.budgetMin - usedMin)))
            }
            // D-129: a lighter day set in the look-ahead: half the suggestions, at least one
            val light = LightDays(getApplication()).reason(day)
            if (light != null) withCommitted = withCommitted.copy(lightFor = light, config = withCommitted.config.let { c ->
                c.copy(maxSuggestions = LightDays.lighter(c.maxSuggestions), suggestBudgetMin = c.suggestBudgetMin?.let { maxOf(30L, it / 2) }) })
            _ui.value = withCommitted.copy(
                plan = PlanOps.initial(withCommitted.ctx(), committed), yesterday = yesterday, yesterdayEmergency = emergency, showsYesterday = yesterday.isNotEmpty(),
                step = if (yesterday.isNotEmpty()) SessionStep.YESTERDAY else s.step,
            )
            watching = launch { calendarRepo.changes().collect { onCalendarChanged() } }
        }
    }

    // ---------------- calendar ----------------

    /** D-126: free minutes in the day window of [day] and the [FREE_DAYS_AHEAD] days after it (today: what's left of it). */
    private suspend fun freeByDay(day: LocalDate, zone: ZoneId, now: Instant, config: EngineConfig): Map<LocalDate, Long> = runCatching {
        val all = calendarRepo.instances(day.atStartOfDay(zone).toInstant(), day.plusDays(FREE_DAYS_AHEAD + 1).atStartOfDay(zone).toInstant())
        (0..FREE_DAYS_AHEAD).associate { i ->
            val d = day.plusDays(i)
            val w = Engine.window(d, zone, now, config)
            d to (w?.let { Engine.freeSlots(Engine.busy(DayWindow.forDay(all, d, zone), it), it, config).sumOf { s -> s.minutes } } ?: 0L)
        }
    }.getOrDefault(emptyMap())

    private suspend fun loadDay(day: LocalDate, zone: ZoneId): List<EventInstance> {
        val (from, to) = DayWindow.queryRange(day, zone)
        return DayWindow.forDay(calendarRepo.instances(from, to), day, zone)
    }

    private suspend fun plannedEventIds(): Set<Long> = db.planning().observeScheduledEventIds().first().toSet()

    /** §7.3: deleted events → unscheduled; moved events → new start/end. */
    private suspend fun reconcile(zone: ZoneId) {
        val blocks = db.planning().scheduledFrom(LocalDate.now(zone).minusDays(1))
        val changed = Reconciler.reconcile(blocks, writer.lookup(blocks.map { it.eventId }), zone)
        if (changed.isNotEmpty()) db.planning().updateBlocks(changed)
        // §7.3: deleted events lose their check-in; moved ones get it at the new end
        changed.forEach { b -> if (b.scheduled) vapp.checkIns.schedule(b) else vapp.checkIns.cancel(b.id) }
    }

    /** Any provider change (sync, Google Calendar, our own writes): reload, diff against the snapshot, keep suggestions valid. */
    private suspend fun onCalendarChanged() {
        val s = _ui.value
        if (s.loading || sessionId == null) return
        reconcile(s.zone)
        val events = loadDay(s.day, s.zone)
        val scheduled = db.planning().blocksOn(s.day).mapTo(HashSet()) { it.taskId }
        val planned = plannedEventIds()
        // Apply to the state as it is *now*: while we were loading, the session may have moved on (e.g. our own
        // write finished and switched to foresight). Writing back the stale copy would undo that.
        val cur = _ui.value
        val next = cur.copy(events = events, changed = cur.changed || SnapshotDiff.changed(snapshot, events), plannedEventIds = planned, scheduledTaskIds = cur.scheduledTaskIds + scheduled)
        _ui.value = if (next.step == SessionStep.TODAY) next.copy(plan = keepValid(next.ctx(), next.plan)) else next
    }

    /** D-105: "I can plan during this": the event stops blocking time (or blocks it again); the grid updates. */
    fun setEventUnlocked(eventId: Long, unlocked: Boolean) {
        de.kronhardt.vorsatz.calendar.CalendarSelection.setUnlocked(getApplication(), eventId, unlocked)
        viewModelScope.launch { onCalendarChanged() }
    }

    /** Suggestions that now collide with an event move to their nearest free place, or are set aside. */
    private fun keepValid(ctx: PlanContext, p: TodayPlan): TodayPlan {
        val w = ctx.dragWindow ?: return p   // D-103: a suggestion may sit outside the day window
        val c = ctx.config
        var plan = p.copy(proposals = p.proposals.filter { it.taskId !in ctx.scheduledTaskIds })
        for (item in plan.proposals) {
            if (ctx.busy.none { it.overlaps(item.footprint(c.visualMinMin)) }) continue
            val others = ctx.busy + plan.accepted.map { it.interval } + plan.proposals.filter { it.id != item.id }.map { it.footprint(c.visualMinMin) }
            val start = Layout.nearestFree(maxOf(item.durationMin, c.visualMinMin), item.start, others, w, c.bufferMin)
            plan = if (start != null) plan.copy(proposals = plan.proposals.map { if (it.id == item.id) it.copy(start = start) else it })
                   else plan.copy(proposals = plan.proposals - item, setAside = plan.setAside + item.taskId)
        }
        return plan
    }

    /** Refresh "now" (current-time line, dimming); the plannable window itself stays as it was at session start. */
    fun tick() { _ui.value = _ui.value.copy(now = Instant.now()) }

    // ---------------- today step ----------------

    private fun setPlan(p: TodayPlan) { val s = _ui.value; _ui.value = s.copy(plan = p) }

    private fun undoTo(before: TodayPlan, extra: suspend () -> Unit = {}): () -> Unit = { setPlan(before); viewModelScope.launch { extra() } }

    // D-92: changes in the today step go onto an undo stack behind a permanent Undo button, instead of one snackbar
    // per change (they queued up and stayed for 10 s each). Only refusals ("no room") still show a short message.
    private val undos = ArrayDeque<Pair<String, () -> Unit>>()

    private fun recordUndo(label: String, restore: () -> Unit) {
        undos.addLast(label to restore)
        while (undos.size > 50) undos.removeFirst()
        _ui.value = _ui.value.copy(undoLabel = label)
    }


    /** Undoes the latest change of the today step. */
    fun undo() {
        val (_, restore) = undos.removeLastOrNull() ?: return
        restore()
        _ui.value = _ui.value.copy(undoLabel = undos.lastOrNull()?.first)
    }

    private fun titleOf(taskId: Long) = _ui.value.tasks[taskId]?.title.orEmpty()

    fun accept(id: Long) {
        val before = _ui.value.plan
        val item = before.proposals.find { it.id == id } ?: return
        setPlan(PlanOps.accept(before, id) ?: return)
        recordUndo(str(R.string.s_added, blockTitle(item)), undoTo(before))
    }

    fun reject(id: Long) {
        val before = _ui.value.plan
        val item = before.proposals.find { it.id == id } ?: return
        setPlan(PlanOps.reject(before, id) ?: return)
        viewModelScope.launch {
            val logId = changeRejected(item.taskId, +1, SuggestionAction.REJECTED)
            recordUndo(str(R.string.s_set_aside, titleOf(item.taskId)), undoTo(before) { changeRejected(item.taskId, -1, null); logId?.let { db.planning().deleteLog(it) } })
            // D-122: the third "Not today" within 14 days asks once what's missing
            val t = vapp.tasks.get(item.taskId) ?: return@launch
            val today = _ui.value.realToday
            val recent = db.planning().rejectionsSince(item.taskId, Instant.now().minus(Duration.ofDays(de.kronhardt.vorsatz.engine.NotToday.WINDOW_DAYS)))
            if (de.kronhardt.vorsatz.engine.NotToday.shouldAsk(recent, t.askedOn, today)) {
                vapp.tasks.markAsked(item.taskId, today)
                _ui.value = _ui.value.copy(askMissing = item.taskId)
            }
        }
    }

    /** D-122: "What's missing?" closed without an answer. */
    fun dismissMissing() { _ui.value = _ui.value.copy(askMissing = null) }

    /** D-122: apply what helps (with Undo); the tasks are reloaded so a preparation task can be suggested. */
    fun applyHelp(taskId: Long, help: de.kronhardt.vorsatz.tasks.Help) = viewModelScope.launch {
        val title = titleOf(taskId)
        val u = vapp.tasks.applyHelp(taskId, help, _ui.value.day)
        reloadTasks()
        _ui.value = _ui.value.copy(askMissing = null)
        if (help == de.kronhardt.vorsatz.tasks.Help.NudgeFree) vapp.nudge.reschedule()
        _snacks.emit(SessionSnack(de.kronhardt.vorsatz.tasks.Helps.doneText(getApplication(), help, title)) {
            viewModelScope.launch { u?.let { vapp.tasks.undo(it) }; reloadTasks() }
        })
    }

    /** "Split into steps" from "What's missing?": the breakdown opens (as D-94). */
    fun missingBreakdown(taskId: Long) { _ui.value = _ui.value.copy(askMissing = null); breakDown(taskId) }

    private suspend fun reloadTasks() {
        val tasks = vapp.tasks.observeOpen().first().associateBy { it.id }
        _ui.value = _ui.value.copy(tasks = tasks)
    }

    fun bringBack(taskId: Long, view: Interval? = null) {
        val s = _ui.value
        val next = PlanOps.bringBack(s.ctx(), s.plan, taskId, view)
        if (next == null) { _snacks.tryEmit(SessionSnack(str(R.string.s_doesnt_fit))); return }
        val before = s.plan
        setPlan(next)
        viewModelScope.launch {
            val logId = changeRejected(taskId, -1, SuggestionAction.BROUGHT_BACK)
            recordUndo(str(R.string.s_brought_back, titleOf(taskId)), undoTo(before) { changeRejected(taskId, +1, null); logId?.let { db.planning().deleteLog(it) } })
        }
    }

    /** D-94: "Shorter block" for a task that doesn't fit today. */
    fun placeShorter(taskId: Long) {
        val s = _ui.value
        val next = PlanOps.placeShorter(s.ctx(), s.plan, taskId)
        if (next == null) { _snacks.tryEmit(SessionSnack(str(R.string.s_no_room))); return }
        setPlan(next)
        val item = next.accepted.last()
        recordUndo(str(R.string.s_added, blockTitle(item)), undoTo(s.plan))
    }

    fun longestFree(): Long { val s = _ui.value; return PlanOps.longestFree(s.ctx(), s.plan) }

    /** D-94: "Break it down" from the today step: the breakdown opens; afterwards the new steps can be suggested. */
    fun breakDown(taskId: Long) { brokenDown = taskId; _breakdown.tryEmit(taskId) }
    private var brokenDown: Long? = null

    /** Back from a breakdown: tasks are reloaded; the broken-down task leaves "doesn't fit", its first step is suggested. */
    fun afterBreakdown() = viewModelScope.launch {
        val tasks = vapp.tasks.observeOpen().first().associateBy { it.id }
        val s = _ui.value.copy(tasks = tasks)
        val plan = s.plan.copy(nofit = s.plan.nofit.filter { it in tasks && it != brokenDown })
        brokenDown = null
        _ui.value = s.copy(plan = plan)
        if (s.step == SessionStep.TODAY) PlanOps.more(_ui.value.ctx(), plan)?.let { setPlan(it) }
    }

    fun more(view: Interval? = null) {
        val s = _ui.value
        val next = PlanOps.more(s.ctx(), s.plan, view)
        if (next == null) _snacks.tryEmit(SessionSnack(str(R.string.s_nothing_else)))
        else { setPlan(next); recordUndo(str(R.string.s_more), undoTo(s.plan)) }
    }

    fun unaccept(id: Long) {
        val s = _ui.value
        val before = s.plan
        setPlan(PlanOps.unaccept(s.ctx(), before, id) ?: return)
        recordUndo(str(R.string.s_back_to_suggestion), undoTo(before))
    }

    /** Preview for live dragging (D-41): the plan as it would be after dropping at [want], or null (springs back). */
    fun previewDrop(id: Long, want: Instant): TodayPlan? { val s = _ui.value; return PlanOps.dropSuggestion(s.ctx(), s.plan, id, want) }

    /** D-84: what moving an added block to [want] would do (live preview while dragging). */
    fun previewMoveAccepted(id: Long, want: Instant): TodayPlan? { val s = _ui.value; return PlanOps.moveAccepted(s.ctx(), s.plan, id, want) }

    /** False if the drop was refused (nothing changed). */
    fun dropSuggestion(id: Long, want: Instant): Boolean {
        val s = _ui.value
        val before = s.plan
        val next = PlanOps.dropSuggestion(s.ctx(), before, id, want)
        if (next == null) { _snacks.tryEmit(SessionSnack(str(R.string.s_no_room))); return false }
        if (next == before) return true
        setPlan(next)                      // no "Moved." snackbar: the move is visible, and a toast per drag gets old fast
        movedUndo(id, before)
        return true
    }

    /** False if the move was refused (nothing changed). */
    fun moveAccepted(id: Long, want: Instant): Boolean {
        val s = _ui.value
        val before = s.plan
        val next = PlanOps.moveAccepted(s.ctx(), before, id, want)
        if (next == null) { _snacks.tryEmit(SessionSnack(str(R.string.s_no_room))); return false }
        if (next != before) { setPlan(next); movedUndo(id, before) }   // no "Moved." snackbar (user feedback)
        return true
    }

    fun maxDuration(id: Long): Long { val s = _ui.value; return PlanOps.maxDuration(s.ctx(), s.plan, id) }

    fun resizeAccepted(id: Long, durationMin: Long) {
        val s = _ui.value
        setPlan(PlanOps.resizeAccepted(s.ctx(), s.plan, id, durationMin))
        movedUndo(id, s.plan)
    }

    private fun movedUndo(id: Long, before: TodayPlan) {
        val item = (before.accepted + before.proposals).find { it.id == id } ?: return
        recordUndo(str(R.string.s_moved, blockTitle(item)), undoTo(before))
    }

    private val shortTime = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
    private fun range(start: Instant, minutes: Long): String {
        val z = _ui.value.zone
        return str(R.string.event_time_range, shortTime.format(start.atZone(z)), shortTime.format(start.plus(java.time.Duration.ofMinutes(minutes)).atZone(z)))
    }

    /**
     * D-90: move a block or suggestion one step earlier/later for TalkBack, Switch Access and the block dialog. Tries
     * 15 minutes, and if something is in the way keeps going in 5-minute steps until it really moves (so it can pass a
     * long appointment). The new time is announced (snackbar = polite live region); nothing free: "no room".
     */
    fun nudge(id: Long, direction: Int) {
        val s = _ui.value
        val item = (s.plan.accepted + s.plan.proposals).find { it.id == id } ?: return
        val isBlock = s.plan.accepted.any { it.id == id }
        var want = item.start.plus(java.time.Duration.ofMinutes(15L * direction))
        repeat(24 * 12) {
            val next = if (isBlock) PlanOps.moveAccepted(s.ctx(), s.plan, id, want) else PlanOps.dropSuggestion(s.ctx(), s.plan, id, want)
            val moved = next?.let { n -> (n.accepted + n.proposals).find { it.id == id }?.start }
            if (next != null && moved != null && moved != item.start && (direction > 0) == moved.isAfter(item.start)) {
                setPlan(next)
                movedUndo(id, s.plan)
                // the new time is announced (TalkBack, Switch Access); undo goes through the Undo button
                _snacks.tryEmit(SessionSnack(str(R.string.a11y_now_at, blockTitle(item), range(moved, item.durationMin))))
                return
            }
            want = want.plus(java.time.Duration.ofMinutes(5L * direction))
        }
        _snacks.tryEmit(SessionSnack(str(R.string.s_no_room)))
    }

    /** D-90: 5 minutes longer/shorter, announced. */
    fun resizeBy(id: Long, deltaMin: Long) {
        val s = _ui.value
        val item = s.plan.accepted.find { it.id == id } ?: return
        val next = PlanOps.resizeAccepted(s.ctx(), s.plan, id, item.durationMin + deltaMin)
        val now = next.accepted.find { it.id == id } ?: return
        setPlan(next)
        if (now.durationMin != item.durationMin) movedUndo(id, s.plan)
        _snacks.tryEmit(SessionSnack(
            if (now.durationMin == item.durationMin) str(R.string.s_no_room) else str(R.string.a11y_now_at, blockTitle(item), range(now.start, now.durationMin)),
        ))
    }

    /** "Today stays as it is" (FR-PLN-6 b). */
    fun confirmUnchanged() {
        _ui.value = _ui.value.copy(result = TodayResult.CONFIRMED_UNCHANGED)
        toForesight()
    }

    /** Continue without blocks to write (a change was made in Calendar). */
    fun continueChanged() {
        _ui.value = _ui.value.copy(result = TodayResult.CHANGED)
        toForesight()
    }

    // ---------------- minimal mode ----------------

    fun openMinimal() {
        val s = _ui.value
        mode = SessionMode.MINIMAL
        val cands = Engine.candidates(s.tasks.values.toList(), s.day, s.scheduledTaskIds, emptySet(), s.config).take(5)
        _ui.value = s.copy(step = SessionStep.MINIMAL, minimalCandidates = cands, minimalPick = null)
    }

    fun pickMinimal(p: MinimalPick) { _ui.value = _ui.value.copy(minimalPick = p) }

    fun fullPlanning() {
        mode = if (mode == SessionMode.MINIMAL) SessionMode.NORMAL else mode
        _ui.value = _ui.value.copy(step = SessionStep.TODAY)
    }

    /** Returns true if a block is waiting to be confirmed and written; false if the session moved on directly. */
    fun continueMinimal(): Boolean {
        val s = _ui.value
        when (val p = s.minimalPick) {
            null -> return false
            MinimalPick.None -> { _ui.value = s.copy(result = TodayResult.CONFIRMED_UNCHANGED); toForesight(); return false }
            is MinimalPick.Task -> {
                val plan = PlanOps.minimal(s.ctx(), p.id)
                if (plan == null) {
                    _snacks.tryEmit(SessionSnack(str(R.string.s_minimal_no_fit)))
                    _ui.value = s.copy(result = TodayResult.CONFIRMED_UNCHANGED)
                    toForesight(); return false
                }
                setPlan(plan); return true
            }
        }
    }

    // ---------------- writing (D-3, D-20, §7.3) ----------------

    fun blockTitle(item: PlanItem): String {
        item.committed?.let { return it.title }
        val t = _ui.value.tasks[item.taskId] ?: return ""
        return BlockFormat.title(t.title, item.kind, str(R.string.plan_prefix))
    }

    /** The calendar blocks go to: the remembered choice if still valid, the only candidate, or null (ask). */
    fun writeTarget(): DeviceCalendar? = WriteTarget.selected(getApplication(), _ui.value.writeTargets)

    fun rememberWriteTarget(id: Long) = WriteTarget.remember(getApplication(), id)

    // ---------------- re-check (FR-PLN-10) ----------------

    /** "Still fine": the planned day is confirmed as it is. */
    fun recheckOk() {
        _ui.value = _ui.value.copy(result = TodayResult.CONFIRMED_UNCHANGED)
        toForesight()
    }

    /** "Make changes": the normal today step; edits count as a change. */
    fun recheckEdit() { _ui.value = _ui.value.copy(step = SessionStep.TODAY) }

    /**
     * Writes the plan (D-3): new blocks (each accepted with [Add]) into [calendar], moved or resized committed blocks
     * updated in place, removed ones deleted from the calendar (D-73). Then on to foresight.
     */
    fun writeAccepted(calendar: DeviceCalendar?) {
        val s = _ui.value
        val items = s.plan.newBlocks.sortedBy { it.start }
        if (!s.plan.hasWrites) return
        viewModelScope.launch {
            var written = 0
            val failed = runCatching {
                for (item in s.plan.changedBlocks) {
                    val cm = item.committed ?: continue
                    writer.update(cm.eventId, item.start, item.end)
                    db.planning().block(cm.blockId)?.let { b ->
                        val nb = b.copy(start = item.start, end = item.end, day = item.start.atZone(s.zone).toLocalDate())
                        db.planning().updateBlock(nb); vapp.checkIns.schedule(nb)
                    }
                    written++
                }
                for (item in s.plan.removed) {
                    val cm = item.committed ?: continue
                    writer.delete(cm.eventId)
                    db.planning().block(cm.blockId)?.let { db.planning().updateBlock(it.copy(scheduled = false)) }
                    vapp.checkIns.cancel(cm.blockId)
                    written++
                }
                setPlan(_ui.value.plan.let { p -> p.copy(removed = emptyList(), accepted = p.accepted.map { a ->
                    a.committed?.let { cm -> a.copy(committed = cm.copy(origStart = a.start, origDurationMin = a.durationMin)) } ?: a
                }) })
                if (items.isNotEmpty() && calendar == null) error("no calendar")
                for (item in items) {
                    calendar ?: break
                    val t = s.tasks[item.taskId] ?: continue
                    val title = blockTitle(item)
                    val eventId = writer.insert(calendar.id, NewEvent(title, BlockFormat.description(t.notes), item.start, item.end), s.zone, REMINDER_MIN)
                    db.withTransaction {
                        val block = PlannedBlockEntity(
                            taskId = t.id, sessionId = sessionId, kind = item.kind.name, calendarId = calendar.id, eventId = eventId,
                            title = title, day = s.day, start = item.start, end = item.end,
                            estimateMin = (t.leftMin ?: t.estimateMin).takeIf { item.kind == de.kronhardt.vorsatz.engine.BlockKind.FULL },
                        )
                        val id = db.planning().insertBlock(block)
                        vapp.checkIns.schedule(block.copy(id = id))          // FR-MON-1
                        sessionId?.let { db.planning().log(SuggestionLogEntity(sessionId = it, taskId = t.id, action = SuggestionAction.ACCEPTED, at = Instant.now())) }
                    }
                    written++
                    setPlan(_ui.value.plan.let { p -> p.copy(accepted = p.accepted.filterNot { it.id == item.id }) })
                }
            }.exceptionOrNull()
            val now = _ui.value
            _ui.value = now.copy(written = now.written + written, result = TodayResult.CHANGED, changed = true, scheduledTaskIds = now.scheduledTaskIds + items.map { it.taskId })
            if (failed != null) _snacks.emit(SessionSnack(str(R.string.s_write_failed, failed.message ?: failed.javaClass.simpleName)))
            else toForesight()
        }
    }

    // ---------------- Yesterday card (FR-PLN-2) ----------------

    private val _breakdown = MutableSharedFlow<Long>(extraBufferCapacity = 2)
    /** Task ids whose planning block was answered "Done": the UI opens the breakdown (FR-TSK-3). */
    val breakdown: SharedFlow<Long> = _breakdown

    /** Answer or change an answer; any answer can be changed (FR-PLN-2). */
    fun answerYesterday(blockId: Long, outcome: de.kronhardt.vorsatz.data.BlockOutcome) = viewModelScope.launch {
        val effects = vapp.checkIns.answer(blockId, outcome)
        reloadYesterday()
        if (de.kronhardt.vorsatz.monitor.TaskEffect.BREAKDOWN in effects) _ui.value.yesterday.find { it.id == blockId }?.let { _breakdown.emit(it.taskId) }
    }

    /** Optional "took about … min" for Done/Partly (FR-MON-2, feeds calibration and FR-TSK-9). */
    fun yesterdayActual(blockId: Long, minutes: Int?) = viewModelScope.launch { vapp.checkIns.setActual(blockId, minutes); reloadYesterday() }

    /** D-112: "How much is left?" for a block answered Partly on the Yesterday card. */
    fun yesterdayLeft(taskId: Long, minutes: Int) = viewModelScope.launch {
        vapp.tasks.setLeft(taskId, minutes)
        vapp.tasks.get(taskId)?.let { t -> _ui.value = _ui.value.copy(tasks = _ui.value.tasks + (taskId to t)) }
    }

    private suspend fun reloadYesterday() {
        val u = _ui.value
        _ui.value = u.copy(yesterday = db.planning().blocksOn(u.day.minusDays(1)))
    }

    /** On to today; answers may have completed tasks, so suggestions are recomputed. */
    fun yesterdayContinue() = viewModelScope.launch {
        val tasks = vapp.tasks.observeOpen().first().associateBy { it.id }
        val s = _ui.value.copy(tasks = tasks, step = SessionStep.TODAY)
        _ui.value = s.copy(plan = PlanOps.initial(s.ctx(), s.plan.accepted.filter { it.committed != null }))
    }

    // ---------------- foresight (FR-PLN-7) ----------------

    private fun toForesight() {
        undos.clear()                        // the today step's changes are written now
        val s = _ui.value
        _ui.value = s.copy(step = SessionStep.FORESIGHT, foresight = emptyList(), undoLabel = null)
        viewModelScope.launch { loadForesight() }
    }

    // ---------------- look-ahead actions (D-129) ----------------

    private fun writeCalendar() = de.kronhardt.vorsatz.calendar.WriteTarget.selected(getApplication(), _ui.value.writeTargets)

    /**
     * "Bring forward": a task due by a coming day goes into the plan of the session's day now, in the first free time
     * where it fits (from now on), as a block with its check-in. Undo removes it again.
     */
    fun bringForward(t: TaskEntity) = viewModelScope.launch {
        val s = _ui.value
        val cal = writeCalendar() ?: run { _snacks.emit(SessionSnack(str(R.string.s_write_failed, str(R.string.no_calendar_short)))); return@launch }
        val cand = Engine.candidates(listOf(t), s.day, emptySet(), emptySet(), s.config.copy(focusTaskId = null)).firstOrNull() ?: return@launch
        val window = Engine.window(s.day, s.zone, Instant.now(), s.config)
        val events = loadDay(s.day, s.zone)
        val slot = window?.let { w ->
            Engine.freeSlots(Engine.busy(events, w), w, s.config).asSequence()
                .map { Engine.ceil5(it.start) to it.end }
                .firstOrNull { (st, en) -> !st.plus(Duration.ofMinutes(cand.durationMin.toLong())).isAfter(en) }?.first
        }
        if (slot == null) { _snacks.emit(SessionSnack(str(R.string.bring_forward_no_room, t.title))); return@launch }
        val end = slot.plus(Duration.ofMinutes(cand.durationMin.toLong()))
        val title = BlockFormat.title(t.title, cand.kind, str(R.string.plan_prefix))
        val failed = runCatching {
            val eventId = writer.insert(cal.id, NewEvent(title, BlockFormat.description(t.notes), slot, end), s.zone, REMINDER_MIN)
            val block = PlannedBlockEntity(taskId = t.id, sessionId = sessionId, kind = cand.kind.name, calendarId = cal.id, eventId = eventId,
                title = title, day = s.day, start = slot, end = end,
                estimateMin = (t.leftMin ?: t.estimateMin).takeIf { cand.kind == de.kronhardt.vorsatz.engine.BlockKind.FULL })
            val id = db.planning().insertBlock(block)
            vapp.checkIns.schedule(block.copy(id = id))
            val now = _ui.value
            _ui.value = now.copy(written = now.written + 1, scheduledTaskIds = now.scheduledTaskIds + t.id)
            loadForesight()
            val time = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).withZone(s.zone)
            _snacks.emit(SessionSnack(str(R.string.bring_forward_done, t.title, time.format(slot))) {
                viewModelScope.launch {
                    runCatching { writer.delete(eventId) }
                    db.planning().block(id)?.let { db.planning().updateBlock(it.copy(scheduled = false)) }
                    vapp.checkIns.cancel(id)
                    val u = _ui.value
                    _ui.value = u.copy(written = maxOf(0, u.written - 1), scheduledTaskIds = u.scheduledTaskIds - t.id)
                    loadForesight()
                }
            })
        }.exceptionOrNull()
        if (failed != null) _snacks.emit(SessionSnack(str(R.string.s_write_failed, failed.message ?: failed.javaClass.simpleName)))
    }

    /** Buffer block: time before or after an appointment (travel, getting ready, recovering), written to the calendar. */
    fun addBuffer(e: EventInstance, before: Boolean, minutes: Long) = viewModelScope.launch {
        val s = _ui.value
        val cal = writeCalendar() ?: run { _snacks.emit(SessionSnack(str(R.string.s_write_failed, str(R.string.no_calendar_short)))); return@launch }
        val name = e.title ?: str(R.string.no_title)
        val start = if (before) e.begin.minus(Duration.ofMinutes(minutes)) else e.end
        val end = start.plus(Duration.ofMinutes(minutes))
        runCatching {
            val id = writer.insert(cal.id, NewEvent(str(R.string.buffer_title, name), BlockFormat.description(""), start, end), s.zone, REMINDER_MIN)
            loadForesight()
            _snacks.emit(SessionSnack(str(if (before) R.string.buffer_added_before else R.string.buffer_added_after, name)) {
                viewModelScope.launch { runCatching { writer.delete(id) }; loadForesight() }
            })
        }.onFailure { f -> _snacks.emit(SessionSnack(str(R.string.s_write_failed, f.message ?: f.javaClass.simpleName))) }
    }

    /** Buffer day: the day before or after an appointment becomes a lighter day (fewer suggestions when it's planned). */
    fun addLightDay(e: EventInstance, date: LocalDate, before: Boolean) = viewModelScope.launch {
        val s = _ui.value
        val name = e.title ?: str(R.string.no_title)
        val day = if (before) date.minusDays(1) else date.plusDays(1)
        val days = LightDays(getApplication())
        days.add(day, name, s.realToday)
        loadForesight()
        val label = de.kronhardt.vorsatz.tasks.TaskFormat.relative(getApplication(), day, s.realToday)
        _snacks.emit(SessionSnack(str(R.string.light_day_added, label, name)) { days.remove(day, s.realToday); loadForesight() })
    }

    /** Reloads the foresight sections (also after a prep task was added). */
    fun loadForesight() = viewModelScope.launch {
        val s = _ui.value
        val tasks = vapp.tasks.observeOpen().first()
        val scheduledAhead = db.planning().scheduledFrom(s.day).mapTo(HashSet()) { it.taskId }
        // Each section lists what falls due since the previous one, so a task appears once (D-53).
        // D-72: tomorrow too, next to the same weekday in 1, 2 and 4 weeks
        val offsets = listOf(1, 7, 14, 28)
        val days = offsets.mapIndexed { i, off ->
            val date = s.day.plusDays(off.toLong())
            val from = if (i == 0) s.day else s.day.plusDays(offsets[i - 1].toLong())
            val due = tasks.filter { it.status == TaskStatus.OPEN && it.deadline != null && it.deadline.isAfter(from) && !it.deadline.isAfter(date) && it.id !in scheduledAhead }
                .sortedBy { it.deadline }
            ForesightDay(off, date, loadDay(date, s.zone), due, LightDays(getApplication()).reason(date))
        }
        val cur = _ui.value
        val candidates = ForesightQuiz.candidates(days.map { it.offsetDays to it.events })
        // keep a running question when the sections are only refreshed (e.g. after adding a prep task)
        val keep = cur.quiz?.takeIf { q -> candidates.any { it.key == q.key } }
        _ui.value = cur.copy(foresight = days, quiz = keep ?: ForesightQuiz.next(candidates, null, kotlin.random.Random.Default),
            quizSolved = cur.quizSolved && keep != null)
        logQuiz(_ui.value.quiz)
    }

    /** The quiz answer: right → Done unlocks; wrong → a different event is asked (D-72). */
    fun answerQuiz(offsetDays: Int) {
        val s = _ui.value
        val q = s.quiz ?: return
        if (offsetDays == q.offsetDays) { _ui.value = s.copy(quizSolved = true, quizMissed = false); return }
        val candidates = ForesightQuiz.candidates(s.foresight.map { it.offsetDays to it.events })
        _ui.value = s.copy(quiz = ForesightQuiz.next(candidates, q, kotlin.random.Random.Default), quizMissed = true)
        logQuiz(_ui.value.quiz)
    }

    /** Debug builds only (D-55): tools/e2e reads the answer, because the flows can't know the random question. */
    private fun logQuiz(q: ForesightQuiz.Question?) {
        if (BuildConfig.DEBUG && q != null) android.util.Log.d("VorsatzE2E", "quiz ${q.offsetDays} ${q.title}")
    }

    /** [Done] on foresight: the session is complete (FR-PLN-7/8). */
    fun finish() {
        val s = _ui.value
        val id = sessionId ?: return
        viewModelScope.launch {
            val end = Instant.now()
            db.planning().session(id)?.let { row ->
                db.planning().updateSession(row.copy(
                    mode = mode, completedAt = end, durationSec = Duration.between(startedAt, end).seconds,
                    todayResult = s.result ?: TodayResult.CHANGED, blocksWritten = s.written,
                ))
            }
            watching?.cancel(); watching = null
            if (s.evening) vapp.trigger.markPreplanned(s.day)       // FR-PLN-10: tomorrow is pre-planned
            else {
                vapp.lock.sessionComplete(s.day)                    // FR-LCK-6
                vapp.trigger.markDone(s.day)                        // no lock later today
            }
            _ui.value = s.copy(step = SessionStep.DONE)
        }
    }

    // ---------------- helpers ----------------

    /** Counts the rejection (statistics only since D-122, no rank penalty) and logs the action; returns the log id. */
    private suspend fun changeRejected(taskId: Long, delta: Int, action: SuggestionAction?): Long? {
        val t = vapp.tasks.get(taskId) ?: return null
        db.tasks().update(t.copy(rejectedCount = (t.rejectedCount + delta).coerceAtLeast(0)))
        val s = _ui.value
        _ui.value = s.copy(tasks = s.tasks + (taskId to t.copy(rejectedCount = (t.rejectedCount + delta).coerceAtLeast(0))))
        val sid = sessionId ?: return null
        return action?.let { db.planning().log(SuggestionLogEntity(sessionId = sid, taskId = taskId, action = it, at = Instant.now())) }
    }

    companion object {
        const val REMINDER_MIN = 15          // D-39 (default, editable later)
        /** An open session younger than this is picked up again instead of starting a second one. */
        const val SESSION_RESUME_MIN = 30L
        /** D-126: how far ahead free time is read for deadline pressure. */
        const val FREE_DAYS_AHEAD = 21L
    }
}
