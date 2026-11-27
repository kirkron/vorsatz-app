package de.kronhardt.vorsatz.calendar

import android.content.Context
import de.kronhardt.vorsatz.BuildConfig
import java.io.File

/**
 * Which calendar planned blocks go to (D-20, §7.3): the user's choice, remembered; changeable in Settings and in
 * the write confirmation (user feedback on M5: a wrong pick had no way back).
 */
object WriteTarget {
    private const val KEY = "write_calendar_id"
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Debug-only e2e hook (D-55): this file lets a local calendar stand in for Google on emulators. */
    fun allowLocal(c: Context): Boolean = BuildConfig.DEBUG && File(c.filesDir, "e2e_write_local").exists()

    fun candidates(c: Context, calendars: List<DeviceCalendar>): List<DeviceCalendar> = EventWriter.targets(calendars, allowLocal(c))

    /** The remembered choice if it is still a valid target, else the only candidate, else null (ask). */
    fun selected(c: Context, targets: List<DeviceCalendar>): DeviceCalendar? {
        val saved = prefs(c).getLong(KEY, -1)
        return targets.find { it.id == saved } ?: targets.singleOrNull()
    }

    fun remember(c: Context, id: Long) = prefs(c).edit().putLong(KEY, id).apply()

    /** "Calendar name · account" so calendars of several Google accounts can be told apart. */
    fun label(cal: DeviceCalendar): String =
        if (cal.displayName.isBlank() || cal.displayName == cal.accountName) cal.accountName else "${cal.displayName} · ${cal.accountName}"
}
