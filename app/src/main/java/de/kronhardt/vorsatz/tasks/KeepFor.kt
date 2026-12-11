package de.kronhardt.vorsatz.tasks

import android.content.Context
import java.time.LocalDate

/**
 * D-118: how long completed tasks and planning history are kept. [FOREVER] (the default) deletes nothing; the others
 * delete what is older on every app start and when the setting changes ([TaskRepository.purgeBefore]).
 */
enum class KeepFor {
    FOREVER, DAYS_30, MONTHS_3, YEAR_1;

    /** The first day still kept, or null for [FOREVER]. */
    fun cutoff(today: LocalDate): LocalDate? = when (this) {
        FOREVER -> null
        DAYS_30 -> today.minusDays(30)
        MONTHS_3 -> today.minusMonths(3)
        YEAR_1 -> today.minusYears(1)
    }

    class Store(context: Context) {
        private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        var value: KeepFor
            get() = prefs.getString(K, null)?.let { runCatching { valueOf(it) }.getOrNull() } ?: FOREVER
            set(v) { prefs.edit().putString(K, v.name).apply() }
        private companion object { const val K = "keep_for" }
    }
}
