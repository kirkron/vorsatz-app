package de.kronhardt.vorsatz.calendar

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** A block as it goes into the calendar (§7.3 event format). */
data class NewEvent(val title: String, val description: String, val start: Instant, val end: Instant)

/** What the provider currently says about an event Vorsatz wrote (for the reconciler, §7.3). */
data class EventState(val eventId: Long, val start: Instant, val end: Instant, val deleted: Boolean)

/**
 * Writes planned blocks to the primary Google calendar (D-20, §7.3). Requires WRITE_CALENDAR.
 * Never called without the user's explicit acceptance of each block (D-3).
 */
class EventWriter(private val resolver: ContentResolver) {

    /** Inserts the event plus one reminder row; returns the new Events._ID. */
    suspend fun insert(calendarId: Long, e: NewEvent, zone: ZoneId, reminderMin: Int): Long = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, calendarId)
            put(Events.TITLE, e.title)
            put(Events.DESCRIPTION, e.description)
            put(Events.DTSTART, e.start.toEpochMilli())
            put(Events.DTEND, e.end.toEpochMilli())
            put(Events.EVENT_TIMEZONE, zone.id)
            put(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
            put(Events.HAS_ALARM, 1)
        }
        val uri = requireNotNull(resolver.insert(Events.CONTENT_URI, values)) { "calendar provider refused the event" }
        val eventId = ContentUris.parseId(uri)
        resolver.insert(Reminders.CONTENT_URI, ContentValues().apply {
            put(Reminders.EVENT_ID, eventId)
            put(Reminders.MINUTES, reminderMin)
            put(Reminders.METHOD, Reminders.METHOD_ALERT)
        })
        eventId
    }

    /** D-73: move or resize a block Vorsatz wrote. */
    suspend fun update(eventId: Long, start: Instant, end: Instant): Boolean = withContext(Dispatchers.IO) {
        val v = ContentValues().apply { put(Events.DTSTART, start.toEpochMilli()); put(Events.DTEND, end.toEpochMilli()) }
        resolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), v, null, null) > 0
    }

    /** D-73: remove a block Vorsatz wrote from the calendar. */
    suspend fun delete(eventId: Long): Boolean = withContext(Dispatchers.IO) {
        resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), null, null) > 0
    }

    /** Current state of the given events; ids missing from the result no longer exist. */
    suspend fun lookup(eventIds: Collection<Long>): Map<Long, EventState> = withContext(Dispatchers.IO) {
        if (eventIds.isEmpty()) return@withContext emptyMap()
        val out = mutableMapOf<Long, EventState>()
        val ids = eventIds.joinToString(",")
        resolver.query(
            Events.CONTENT_URI, arrayOf(Events._ID, Events.DTSTART, Events.DTEND, Events.DELETED),
            "${Events._ID} IN ($ids)", null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                out[id] = EventState(id, Instant.ofEpochMilli(c.getLong(1)), Instant.ofEpochMilli(if (c.isNull(2)) c.getLong(1) else c.getLong(2)), c.getInt(3) == 1)
            }
        }
        out
    }

    companion object {
        /**
         * Calendars Vorsatz may write to (§7.3): Google accounts' primary calendar with at least contributor access.
         * With several Google accounts there are several; the user picks one.
         * [allowLocal] is a test hook for emulators without a Google account (debug builds only, see tools/e2e).
         */
        fun targets(calendars: List<DeviceCalendar>, allowLocal: Boolean = false): List<DeviceCalendar> =
            calendars.filter {
                (it.kind == AccountKind.GOOGLE || (allowLocal && it.kind == AccountKind.LOCAL)) &&
                    it.isPrimary && it.accessLevel >= Calendars.CAL_ACCESS_CONTRIBUTOR
            }
    }
}
