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

    /** A repository that leaves out the ignored calendars' events. */
    fun repository(c: Context) = CalendarRepository(c.contentResolver) { ignored(c) }
}
