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
) {
    private val byId by lazy { calendars.associateBy { it.id } }
    fun calendarOf(e: EventInstance): DeviceCalendar? = byId[e.calendarId]
}

/** Today's agenda across all visible device calendars (M1, FR-PLN-3 data source). */
class TodayViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CalendarRepository(app.contentResolver)
    private val planning = (app as VorsatzApp).database.planning()
    private val _state = MutableStateFlow(TodayState())
    val state: StateFlow<TodayState> = _state.asStateFlow()
    private var watching: Job? = null

    /** Start watching once READ_CALENDAR is granted; reloads on every provider change. */
    fun start() {
        if (watching != null) return
        watching = viewModelScope.launch {
            repo.changes().collect { reload() }
        }
    }

    /** Called on every resume: picks up a new day after midnight and any time-zone change. */
    fun refresh() {
        if (watching != null) viewModelScope.launch { reload() }
    }

    private suspend fun reload() {
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone)
        runCatching {
            val (from, to) = DayWindow.queryRange(day, zone)
            repo.calendars() to DayWindow.forDay(repo.instances(from, to), day, zone)
        }.onSuccess { (cals, events) ->
            val durations = planning.recentDurations(14)
            _state.value = TodayState(
                loading = false, day = day, zone = zone, calendars = cals, events = events,
                plannedToday = planning.observeCompletedFor(day).first(),
                usualMinutes = de.kronhardt.vorsatz.planning.SessionStats.usualMinutes(durations),
                plannedEventIds = planning.observeScheduledEventIds().first().toSet(),
                locked = (getApplication<VorsatzApp>()).lock.isBlocking(),
                nextLock = (getApplication<VorsatzApp>()).trigger.scheduled,
                eveningOffer = !java.time.LocalTime.now(zone).isBefore(EVENING_FROM),
                tomorrowPlanned = (getApplication<VorsatzApp>()).trigger.isPreplanned(day.plusDays(1)),
                serviceOffSince = _state.value.serviceOffSince ?: (getApplication<VorsatzApp>()).lock.takeServiceOffNotice(),
            )
        }.onFailure { e ->
            _state.value = _state.value.copy(loading = false, error = e.message ?: e.javaClass.simpleName)
        }
    }
}

/** FR-PLN-10: sessions after 17:00 (default, editable later) offer "Plan tomorrow". */
val EVENING_FROM: java.time.LocalTime = java.time.LocalTime.of(17, 0)
