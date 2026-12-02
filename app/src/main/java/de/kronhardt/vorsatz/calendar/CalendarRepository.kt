package de.kronhardt.vorsatz.calendar

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Reads every calendar synced to the device through CalendarContract (D-1): Google, Exchange (e.g.
 * com.google.android.gm.exchange), local. No network, no OAuth. Requires READ_CALENDAR.
 */
class CalendarRepository(
    private val resolver: ContentResolver,
    private val ignored: () -> Set<Long> = { emptySet() },
    /** D-105: events the user can plan during. */
    private val unlocked: () -> Set<Long> = { emptySet() },
) {

    /** Emits once immediately and again whenever anything in the calendar provider changes (sync, edits). */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    suspend fun calendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE,
            Calendars.CALENDAR_COLOR, Calendars.VISIBLE, Calendars.IS_PRIMARY, Calendars.CALENDAR_ACCESS_LEVEL,
            Calendars.OWNER_ACCOUNT,
        )
        val out = mutableListOf<DeviceCalendar>()
        resolver.query(Calendars.CONTENT_URI, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val accountName = c.getString(2).orEmpty()
                // IS_PRIMARY can be null on some sync adapters; fall back to owner == account (§7.3)
                val primary = if (c.isNull(6)) c.getString(8) == accountName else c.getInt(6) == 1
                out += DeviceCalendar(
                    id = c.getLong(0),
                    displayName = c.getString(1).orEmpty(),
                    accountName = accountName,
                    accountType = c.getString(3).orEmpty(),
                    color = c.getInt(4),
                    visible = c.getInt(5) == 1,
                    isPrimary = primary,
                    accessLevel = c.getInt(7),
                )
            }
        }
        out.sortedWith(compareBy<DeviceCalendar> { it.kind.ordinal }.thenBy { it.accountName }.thenByDescending { it.isPrimary }.thenBy { it.displayName })
    }

    /** Instances (recurrences expanded) of visible calendars overlapping [from, to). */
    suspend fun instances(from: Instant, to: Instant): List<EventInstance> = withContext(Dispatchers.IO) {
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from.toEpochMilli())
            ContentUris.appendId(it, to.toEpochMilli())
        }.build()
        val projection = arrayOf(
            Instances._ID, Instances.EVENT_ID, Instances.CALENDAR_ID, Instances.TITLE, Instances.BEGIN, Instances.END,
            Instances.ALL_DAY, Instances.AVAILABILITY, Instances.SELF_ATTENDEE_STATUS, Instances.DISPLAY_COLOR,
        )
        val out = mutableListOf<EventInstance>()
        resolver.query(uri, projection, "${Instances.VISIBLE} = 1", null, "${Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext()) {
                out += EventInstance(
                    instanceKey = c.getLong(0).toString(),
                    eventId = c.getLong(1),
                    calendarId = c.getLong(2),
                    title = c.getString(3),
                    begin = Instant.ofEpochMilli(c.getLong(4)),
                    end = Instant.ofEpochMilli(c.getLong(5)),
                    allDay = c.getInt(6) == 1,
                    showsAsFree = c.getInt(7) == Instances.AVAILABILITY_FREE,
                    declined = c.getInt(8) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED,
                    color = c.getInt(9),
                )
            }
        }
        val skip = ignored()
        val free = unlocked()
        out.filter { it.calendarId !in skip }.map { if (it.eventId in free) it.copy(unlocked = true) else it }
    }
}
