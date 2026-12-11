package de.kronhardt.vorsatz.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** D-122: when "Not today" asks what's missing. */
class NotTodayTest {
    private val today = LocalDate.of(2026, 12, 11)

    @Test fun asksOnTheThird() {
        assertFalse(NotToday.shouldAsk(2, null, today))
        assertTrue(NotToday.shouldAsk(3, null, today))
    }

    @Test fun notAgainFor14Days() {
        assertFalse(NotToday.shouldAsk(5, today.minusDays(13), today))
        assertTrue(NotToday.shouldAsk(5, today.minusDays(14), today))
    }
}
