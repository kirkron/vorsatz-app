package de.kronhardt.vorsatz.planning

import android.content.Context
import java.time.LocalDate

/**
 * D-129: "lighter day" before or after an appointment from the look-ahead: on that day the session starts with half
 * the usual number of suggestions (at least one) and says why. Kept in the settings prefs as "date|appointment";
 * past days are dropped.
 */
class LightDays(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun all(): Map<LocalDate, String> = prefs.getStringSet(KEY, emptySet()).orEmpty().mapNotNull { e ->
        runCatching { LocalDate.parse(e.substringBefore('|')) to e.substringAfter('|') }.getOrNull()
    }.toMap()

    private fun save(m: Map<LocalDate, String>, today: LocalDate) =
        prefs.edit().putStringSet(KEY, m.filterKeys { !it.isBefore(today) }.map { (d, t) -> "$d|$t" }.toSet()).apply()

    /** The appointment [day] is a lighter day for, if any. */
    fun reason(day: LocalDate): String? = all()[day]

    fun add(day: LocalDate, appointment: String, today: LocalDate) = save(all() + (day to appointment), today)
    fun remove(day: LocalDate, today: LocalDate) = save(all() - day, today)

    companion object {
        private const val KEY = "light_days"
        /** Half the suggestions (and half the time budget), but at least one. */
        fun lighter(count: Int): Int = maxOf(1, count / 2)
    }
}
