package de.kronhardt.vorsatz.calendar

import android.content.Context

/**
 * Which calendars count (D-78): calendars switched off in Settings → Planning → Calendars are ignored everywhere
 * (busy time, Today, planning, look-ahead). Writing blocks is unaffected (Settings → Write blocks to).
 */
object CalendarSelection {
    private const val KEY = "ignored_calendars"
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun ignored(c: Context): Set<Long> = prefs(c).getStringSet(KEY, emptySet())!!.mapNotNullTo(HashSet()) { it.toLongOrNull() }

    fun setCounted(c: Context, calendarId: Long, counted: Boolean) {
        val now = ignored(c).let { if (counted) it - calendarId else it + calendarId }
        prefs(c).edit().putStringSet(KEY, now.mapTo(HashSet()) { it.toString() }).apply()
    }

    /** A repository that leaves out the ignored calendars' events and marks the unlocked ones (D-105). */
    fun repository(c: Context) = CalendarRepository(c.contentResolver, { ignored(c) }, { unlocked(c) })

    /**
     * D-105: events the user can plan during ("I just want to know it's happening"). By event id, so a recurring
     * event's whole series. Off by default: an event blocks its time unless the user says otherwise.
     */
    const val KEY_UNLOCKED = "unlocked_events"

    fun unlocked(c: Context): Set<Long> = prefs(c).getStringSet(KEY_UNLOCKED, emptySet())!!.mapNotNullTo(HashSet()) { it.toLongOrNull() }

    fun setUnlocked(c: Context, eventId: Long, unlocked: Boolean) {
        val now = unlocked(c).let { if (unlocked) it + eventId else it - eventId }
        prefs(c).edit().putStringSet(KEY_UNLOCKED, now.mapTo(HashSet()) { it.toString() }).apply()
    }
}
