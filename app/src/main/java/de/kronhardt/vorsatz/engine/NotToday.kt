package de.kronhardt.vorsatz.engine

import java.time.LocalDate

/**
 * D-122: "Not today" means today. It has no lasting effect on the ranking; when a task is set aside for the
 * [ASK_AFTER]th time within [WINDOW_DAYS] days, the card asks once what's missing (Fogg, 2009: motivation, ability or
 * prompt) and offers what helps. After asking, not again for [WINDOW_DAYS] days.
 */
object NotToday {
    const val ASK_AFTER = 3
    const val WINDOW_DAYS = 14L
    /** "Just start": the minutes suggested instead of the estimate. */
    const val START_MIN = 10
    /** A preparation task ("get something first") is planned with this length. */
    const val PREP_MIN = 15

    /** [recent] = "Not today"s within the window, this one included. */
    fun shouldAsk(recent: Int, askedOn: LocalDate?, today: LocalDate): Boolean =
        recent >= ASK_AFTER && (askedOn == null || !askedOn.isAfter(today.minusDays(WINDOW_DAYS)))
}
