package de.kronhardt.vorsatz.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Properties

/** D-86: backup format rules. */
class BackupFormatTest {
    @Test fun prefsRoundTripEveryType() {
        val values = mapOf(
            "name" to "Tab\there, line\nbreak, comma, ümlaut ✓", "count" to 3, "since" to 1_764_000_000_000L,
            "factor" to 1.25f, "on" to true, "ignored_calendars" to setOf("7", "12", "a,b"), "empty" to emptySet<String>(),
        )
        assertEquals(values, BackupFormat.decodePrefs(BackupFormat.encodePrefs(values)))
    }

    @Test fun brokenLinesAreSkipped() =
        assertEquals(mapOf("ok" to 1), BackupFormat.decodePrefs("i\tok\t1\nx\tbad\t1\ni\tnum\tnotanumber\njunk\n"))

    @Test fun runtimeStateNeverComesBack() {
        assertTrue(BackupFormat.isRuntime("lock", "state"))
        assertTrue(BackupFormat.isRuntime("trigger", "fired_day"))
        assertFalse(BackupFormat.isRuntime("trigger", "fallback_times"))
        assertFalse(BackupFormat.isRuntime("settings", "state"))
    }

    @Test fun onlyKnownEntriesAreUnpacked() {
        assertTrue(BackupFormat.acceptedEntry("vorsatz.db"))
        assertTrue(BackupFormat.acceptedEntry("prefs/settings"))
        assertTrue(BackupFormat.acceptedEntry("attachments/3f2a-1.jpg"))
        assertFalse(BackupFormat.acceptedEntry("prefs/other"))
        assertFalse(BackupFormat.acceptedEntry("attachments/../../databases/vorsatz.db"))
        assertFalse(BackupFormat.acceptedEntry("attachments/"))
        assertFalse(BackupFormat.acceptedEntry("../evil"))
    }

    private val sqlite = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    private fun manifest(format: Int = 1, db: Int = 6) = Properties().apply {
        setProperty("format", "$format"); setProperty("db_version", "$db"); setProperty("app_version", "0.11.0")
    }

    @Test fun checks() {
        assertNull(BackupFormat.check(manifest(), sqlite, currentDbVersion = 6))
        assertNull(BackupFormat.check(manifest(db = 5), sqlite, currentDbVersion = 6))          // older: Room migrates
        assertEquals(BackupFormat.Problem.Newer("0.11.0"), BackupFormat.check(manifest(db = 7), sqlite, 6))
        assertEquals(BackupFormat.Problem.Newer("0.11.0"), BackupFormat.check(manifest(format = 2), sqlite, 6))
        assertEquals(BackupFormat.Problem.NotABackup, BackupFormat.check(null, sqlite, 6))
        assertEquals(BackupFormat.Problem.NotABackup, BackupFormat.check(manifest(), "PK\u0003\u0004 not sqlite".toByteArray(), 6))
        assertEquals(BackupFormat.Problem.NotABackup, BackupFormat.check(manifest(), null, 6))
    }

    // ---------- calendar ids (another phone) ----------
    private fun cal(id: Long, name: String, acc: String = "me@gmail.com", type: String = "com.google", primary: Boolean = false) =
        BackupFormat.CalRef(id, type, acc, name, primary)

    @Test fun calendarsRoundTrip() {
        val cals = listOf(cal(3, "Work \"main\"\ttab", primary = true), cal(9, "Persönlich"))
        assertEquals(cals, BackupFormat.decodeCalendars(BackupFormat.encodeCalendars(cals)))
    }

    @Test fun calendarsMapByAccountAndName() {
        val old = listOf(cal(3, "me@gmail.com", primary = true), cal(4, "Birthdays"),
            cal(5, "Team", acc = "me@work.com", type = "com.android.exchange"), cal(6, "Gone"))
        val now = listOf(cal(11, "Birthdays"), cal(12, "me@gmail.com", primary = true),
            cal(13, "Team", acc = "me@work.com", type = "com.android.exchange"),
            cal(6, "Something else"))                                    // same id, different calendar: must not match
        assertEquals(mapOf(3L to 12L, 4L to 11L, 5L to 13L), BackupFormat.mapCalendars(old, now))
    }

    @Test fun ambiguousCalendarsUsePrimaryOrStayUnmapped() {
        val old = listOf(cal(1, "Cal", primary = true), cal(2, "Cal"))
        assertEquals(mapOf(1L to 21L, 2L to 22L), BackupFormat.mapCalendars(old, listOf(cal(21, "Cal", primary = true), cal(22, "Cal"))))
        assertEquals(emptyMap<Long, Long>(), BackupFormat.mapCalendars(listOf(cal(1, "Cal")), listOf(cal(21, "Cal"), cal(22, "Cal"))))
    }
}
