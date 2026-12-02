package de.kronhardt.vorsatz.calendar

import java.time.Instant

/** One calendar synced to the device (Google, Exchange, local …), from CalendarContract.Calendars (§7). */
data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val color: Int,
    val visible: Boolean,
    val isPrimary: Boolean,
    val accessLevel: Int,
) {
    val kind: AccountKind get() = AccountKind.of(accountType)
}

enum class AccountKind {
    GOOGLE, EXCHANGE, LOCAL, OTHER;

    companion object {
        fun of(accountType: String): AccountKind = when {
            accountType == "com.google" -> GOOGLE
            // Gmail app's Exchange support, AOSP Exchange, Samsung/Outlook-style EAS adapters
            accountType.contains("exchange", ignoreCase = true) || accountType.endsWith(".eas", ignoreCase = true) -> EXCHANGE
            accountType == "LOCAL" -> LOCAL
            else -> OTHER
        }
    }
}

/**
 * One occurrence of an event (CalendarContract.Instances, so recurring events are expanded — §7.3).
 * For all-day events [begin]/[end] are UTC midnights (provider convention); see [DayWindow].
 */
data class EventInstance(
    val instanceKey: String,
    val eventId: Long,
    val calendarId: Long,
    val title: String?,
    val begin: Instant,
    val end: Instant,
    val allDay: Boolean,
    val showsAsFree: Boolean,
    val declined: Boolean,
    val color: Int,
    /** D-105: the user said they can plan during this event (e.g. a lecture they only want to know about). */
    val unlocked: Boolean = false,
) {
    /** Occupies time for planning purposes (§7.3: free, declined, all-day and unlocked events don't). */
    val blocksTime: Boolean get() = !allDay && !showsAsFree && !declined && !unlocked
}
