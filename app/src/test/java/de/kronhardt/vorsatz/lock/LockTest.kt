package de.kronhardt.vorsatz.lock

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** M5: lock state machine (FR-LCK-1/5/6, FR-TRG-4) and blocklist rules (FR-LCK-3/4, D-6). */
class LockTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.of(2026, 11, 27)
    private fun at(hhmm: String, d: LocalDate = day): Instant = LocalDateTime.of(d, LocalTime.parse(hhmm)).atZone(zone).toInstant()
    private val latest = at("14:00")

    @Test fun lockEngagesOnceAndKeepsTodaysState() {
        val l = LockMachine.lock(LockState.Unlocked, LockReason.ALARM, at("07:00"), zone)
        assertEquals(LockState.Locked(LockReason.ALARM, at("07:00"), day), l)
        val t = LockMachine.emergency(l, 15, at("07:30"), zone)!!
        // a second trigger the same day doesn't cancel an emergency window
        assertEquals(t, LockMachine.lock(t, LockReason.FALLBACK, at("07:40"), zone))
    }

    @Test fun emergencyIsUnlimitedAndExpiresBackIntoTheLock() {
        val l = LockState.Locked(LockReason.ALARM, at("07:00"), day)
        val t = LockMachine.emergency(l, 5, at("07:10"), zone)!!
        assertFalse(LockMachine.isBlocking(t, at("07:14"), zone))
        assertTrue(LockMachine.isBlocking(t, at("07:15"), zone))
        // again and again, no limit (D-11); a running window restarts from now
        val t2 = LockMachine.emergency(t, 30, at("07:12"), zone) as LockState.TempUnlocked
        assertEquals(at("07:42"), t2.until)
        val again = LockMachine.emergency(LockMachine.effective(t2, at("08:00"), zone), 5, at("08:00"), zone)
        assertTrue(again is LockState.TempUnlocked)
        assertNull(LockMachine.emergency(LockState.Unlocked, 5, at("08:00"), zone))
    }

    @Test fun postponeOnlyForFallbackAndNotPastTheLatestTime() {
        val alarm = LockState.Locked(LockReason.ALARM, at("07:00"), day)
        assertFalse(LockMachine.canPostpone(alarm, at("07:05"), latest, zone))
        val fb = LockState.Locked(LockReason.FALLBACK, at("10:00"), day)
        val p = LockMachine.postpone(fb, 60, at("10:00"), latest, zone) as LockState.Postponed
        assertEquals(at("11:00"), p.until)
        assertFalse(LockMachine.isBlocking(p, at("10:59"), zone))
        assertTrue(LockMachine.isBlocking(p, at("11:00"), zone))
        val late = LockMachine.postpone(fb, 60, at("13:30"), latest, zone) as LockState.Postponed
        assertEquals(latest, late.until)                                      // clamped
        assertNull(LockMachine.postpone(fb, 30, at("14:00"), latest, zone))   // after the latest time it behaves normally
    }

    @Test fun completingTodaysSessionUnlocks() {
        val l = LockState.Locked(LockReason.ALARM, at("07:00"), day)
        assertEquals(LockState.Unlocked, LockMachine.sessionComplete(l, day))
        assertEquals(l, LockMachine.sessionComplete(l, day.minusDays(1)))    // yesterday's session doesn't count
        assertEquals(l, LockMachine.sessionComplete(l, day.plusDays(1)))     // planning tomorrow doesn't unlock today
        assertEquals(LockState.Unlocked, LockMachine.sessionComplete(LockMachine.emergency(l, 5, at("07:01"), zone)!!, day))
    }

    @Test fun yesterdaysLockDoesNotCarryOver() {
        val l = LockState.Locked(LockReason.ALARM, at("07:00"), day)
        assertEquals(LockState.Unlocked, LockMachine.effective(l, at("00:05", day.plusDays(1)), zone))
        val fresh = LockMachine.lock(l, LockReason.ALARM, at("07:00", day.plusDays(1)), zone)
        assertEquals(day.plusDays(1), (fresh as LockState.Locked).day)
    }

    @Test fun stateSurvivesEncoding() {
        listOf(
            LockState.Unlocked,
            LockState.Locked(LockReason.FALLBACK, at("10:00"), day),
            LockState.Postponed(LockReason.FALLBACK, at("10:30"), day),
            LockState.TempUnlocked(LockReason.ALARM, at("07:15"), day),
        ).forEach { assertEquals(it, LockMachine.decode(LockMachine.encode(it))) }
        assertEquals(LockState.Unlocked, LockMachine.decode("garbage|x"))
        assertEquals(LockState.Unlocked, LockMachine.decode(null))
    }

    @Test fun suggestions() {
        assertEquals(SuggestCategory.SOCIAL_VIDEO, BlockRules.suggest("com.instagram.android", ApplicationInfo.CATEGORY_UNDEFINED, false))
        assertEquals(SuggestCategory.SOCIAL_VIDEO, BlockRules.suggest("x.y", ApplicationInfo.CATEGORY_VIDEO, false))
        assertEquals(SuggestCategory.GAME, BlockRules.suggest("x.game", ApplicationInfo.CATEGORY_GAME, false))
        assertEquals(SuggestCategory.BROWSER, BlockRules.suggest("com.android.chrome", ApplicationInfo.CATEGORY_UNDEFINED, true))
        // messengers and LLM apps are never suggested, even with a social category or as a link handler
        assertNull(BlockRules.suggest("com.whatsapp", ApplicationInfo.CATEGORY_SOCIAL, false))
        assertNull(BlockRules.suggest("com.anthropic.claude", ApplicationInfo.CATEGORY_UNDEFINED, true))
        assertNull(BlockRules.suggest("x.notes", ApplicationInfo.CATEGORY_PRODUCTIVITY, false))
    }

    @Test fun deferredRemovalTakesEffectOnItsDay() {
        val rules = listOf(BlockRules.Rule("a", null), BlockRules.Rule("b", day.plusDays(1)))
        assertEquals(setOf("a", "b"), BlockRules.effectiveBlocked(rules, day))
        assertEquals(setOf("a"), BlockRules.effectiveBlocked(rules, day.plusDays(1)))
    }
}
