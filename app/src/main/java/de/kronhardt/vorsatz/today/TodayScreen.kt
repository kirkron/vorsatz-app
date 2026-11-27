package de.kronhardt.vorsatz.today

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.ui.calendarTint
import de.kronhardt.vorsatz.ui.textOnCalendarTint
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** M1: today's agenda across all visible device calendars (Google + Exchange …). Read-only (D-40). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(state: TodayState, onShowCalendars: () -> Unit) {
    val dateText = remember(state.day) { state.day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.today_title), style = MaterialTheme.typography.titleLarge)
                        Text(dateText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = onShowCalendars) {
                        Icon(painterResource(R.drawable.ic_calendars), contentDescription = stringResource(R.string.show_calendars))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.today_loading), modifier = Modifier.padding(top = 16.dp))
                }
                state.error != null -> Text(stringResource(R.string.today_error, state.error), modifier = Modifier.padding(24.dp))
                state.events.isEmpty() -> Text(
                    stringResource(R.string.today_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                else -> Agenda(state)
            }
        }
    }
}

@Composable
private fun Agenda(state: TodayState) {
    val allDay = state.events.filter { it.allDay }
    val timed = state.events.filterNot { it.allDay }
    val time = rememberTimeFormatter(state.zone)
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (allDay.isNotEmpty()) item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // non-interactive (read-only in M1), so a plain outlined label rather than a clickable chip
                allDay.forEach { e ->
                    Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Text(
                            stringResource(R.string.all_day) + " · " + (e.title ?: stringResource(R.string.no_title)),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        items(timed, key = { it.instanceKey }) { e -> EventRow(e, time) }
    }
}

@Composable
private fun EventRow(e: EventInstance, time: (Instant) -> String) {
    val bg = calendarTint(e.color)
    val fg = textOnCalendarTint(bg)
    val shape = RoundedCornerShape(12.dp)
    val range = stringResource(R.string.event_time_range, time(e.begin), time(e.end))
    val notes = buildList {
        if (e.showsAsFree) add(stringResource(R.string.shows_as_free))
        if (e.declined) add(stringResource(R.string.declined))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            time(e.begin),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp).padding(top = 12.dp),
        )
        val box = Modifier.weight(1f)
            .let { if (e.blocksTime) it.background(bg, shape) else it.border(1.dp, MaterialTheme.colorScheme.outline, shape) }
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(e.title, range, notes.joinToString().ifEmpty { null }).joinToString(", ") }
        Column(box) {
            Text(
                e.title ?: stringResource(R.string.no_title),
                style = MaterialTheme.typography.titleSmall,
                color = if (e.blocksTime) fg else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (e.declined) TextDecoration.LineThrough else null,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                (listOf(range) + notes).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (e.blocksTime) fg else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Follows the phone's 12/24-hour setting. */
@Composable
private fun rememberTimeFormatter(zone: ZoneId): (Instant) -> String {
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    return remember(is24, zone) {
        val f = DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a").withZone(zone)
        val format: (Instant) -> String = { i -> f.format(i) }
        format
    }
}
