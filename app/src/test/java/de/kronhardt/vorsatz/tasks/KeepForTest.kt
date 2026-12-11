package de.kronhardt.vorsatz.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** D-118: the keep-for limit. */
class KeepForTest {
    private val today = LocalDate.of(2026, 12, 11)

    @Test fun foreverKeepsEverything() = assertNull(KeepFor.FOREVER.cutoff(today))

    @Test fun cutoffs() {
        assertEquals(LocalDate.of(2026, 11, 11), KeepFor.DAYS_30.cutoff(today))
        assertEquals(LocalDate.of(2026, 9, 11), KeepFor.MONTHS_3.cutoff(today))
        assertEquals(LocalDate.of(2025, 12, 11), KeepFor.YEAR_1.cutoff(today))
    }
}
