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
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class TodayState(
    val loading: Boolean = true,
    val day: LocalDate = LocalDate.now(),
    val zone: ZoneId = ZoneId.systemDefault(),
    val calendars: List<DeviceCalendar> = emptyList(),
    val events: List<EventInstance> = emptyList(),
    val error: String? = null,
) {
    private val byId by lazy { calendars.associateBy { it.id } }
    fun calendarOf(e: EventInstance): DeviceCalendar? = byId[e.calendarId]
}

/** Today's agenda across all visible device calendars (M1, FR-PLN-3 data source). */
class TodayViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CalendarRepository(app.contentResolver)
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
            _state.value = TodayState(loading = false, day = day, zone = zone, calendars = cals, events = events)
        }.onFailure { e ->
            _state.value = _state.value.copy(loading = false, error = e.message ?: e.javaClass.simpleName)
        }
    }
}
