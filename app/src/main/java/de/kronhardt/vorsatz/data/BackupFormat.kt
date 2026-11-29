package de.kronhardt.vorsatz.data

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Properties

/**
 * D-86: the backup file's rules, pure and unit-tested. A backup is a zip with
 * `manifest.properties`, `vorsatz.db` (the Room database), `prefs/<file>` per preference file and
 * `attachments/<file>` per attached image.
 */
object BackupFormat {
    const val FORMAT = 1
    const val MANIFEST = "manifest.properties"
    const val DB = "vorsatz.db"
    const val PREFS_DIR = "prefs/"
    const val ATTACH_DIR = "attachments/"
    /** The device's calendars at export time, so an import on another phone can map their ids (D-86). */
    const val CALENDARS = "calendars"

    /** Preference files that belong to the user's data. */
    val PREF_FILES = listOf("settings", "blocklist", "lock", "trigger")

    /**
     * Runtime state that never comes back from a backup: a running lock or emergency window, and today's trigger
     * markers. On import these keys keep their current values (a stale "fired today" or lock must not reappear,
     * and clearing them could trigger a catch-up lock).
     */
    val RUNTIME_KEYS = mapOf(
        "lock" to setOf("state", "service_off_since", "service_off_noticed"),
        "trigger" to setOf("fired_day", "done_day", "preplanned_day", "auto_opened_day", "scheduled"),
    )

    fun isRuntime(file: String, key: String) = key in (RUNTIME_KEYS[file] ?: emptySet())

    /** Zip entry names an import accepts; anything else (or any path trick) is ignored. */
    fun acceptedEntry(name: String): Boolean = when {
        name == MANIFEST || name == DB || name == CALENDARS -> true
        name.startsWith(PREFS_DIR) -> name.removePrefix(PREFS_DIR) in PREF_FILES
        name.startsWith(ATTACH_DIR) -> name.removePrefix(ATTACH_DIR).let { it.isNotEmpty() && SAFE_FILE.matches(it) }
        else -> false
    }

    private val SAFE_FILE = Regex("[A-Za-z0-9._-]+") // attachment files are UUID-named; no "/" or ".." path tricks

    // ---------- preferences: one line per value, "type<TAB>key<TAB>value", URL-encoded ----------
    fun encodePrefs(values: Map<String, *>): String = values.entries.sortedBy { it.key }.mapNotNull { (k, v) ->
        val (t, s) = when (v) {
            is String -> "s" to enc(v)
            is Int -> "i" to v.toString()
            is Long -> "l" to v.toString()
            is Float -> "f" to v.toString()
            is Boolean -> "b" to v.toString()
            is Set<*> -> "S" to v.filterIsInstance<String>().sorted().joinToString(",") { enc(it) }
            else -> return@mapNotNull null
        }
        "$t\t${enc(k)}\t$s"
    }.joinToString("\n")

    fun decodePrefs(text: String): Map<String, Any> = text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 3) return@mapNotNull null
        val (t, k, s) = parts
        val v: Any = when (t) {
            "s" -> dec(s)
            "i" -> s.toIntOrNull() ?: return@mapNotNull null
            "l" -> s.toLongOrNull() ?: return@mapNotNull null
            "f" -> s.toFloatOrNull() ?: return@mapNotNull null
            "b" -> s.toBooleanStrictOrNull() ?: return@mapNotNull null
            "S" -> if (s.isEmpty()) emptySet<String>() else s.split(',').map { dec(it) }.toSet()
            else -> return@mapNotNull null
        }
        dec(k) to v
    }.toMap()

    // the String overloads: the Charset ones need API 33 (minSdk is 29)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")

    // ---------- calendar ids: local row ids of Android's calendar database, different on every phone ----------
    data class CalRef(val id: Long, val accountType: String, val accountName: String, val displayName: String, val primary: Boolean)

    fun encodeCalendars(cals: List<CalRef>): String =
        cals.joinToString("\n") { "${it.id}\t${enc(it.accountType)}\t${enc(it.accountName)}\t${enc(it.displayName)}\t${it.primary}" }

    fun decodeCalendars(text: String): List<CalRef> = text.lines().mapNotNull { line ->
        val p = line.split('\t')
        if (p.size != 5) return@mapNotNull null
        CalRef(p[0].toLongOrNull() ?: return@mapNotNull null, dec(p[1]), dec(p[2]), dec(p[3]), p[4] == "true")
    }

    /**
     * Old calendar id → the same calendar on this phone: same account (type + name) and same display name; if that's
     * ambiguous, the one with the same "primary" flag; if still ambiguous or missing, no mapping (the id is dropped
     * rather than pointing at a different calendar).
     */
    fun mapCalendars(old: List<CalRef>, now: List<CalRef>): Map<Long, Long> = old.mapNotNull { o ->
        val same = now.filter { it.accountType == o.accountType && it.accountName == o.accountName && it.displayName == o.displayName }
        val pick = same.singleOrNull() ?: same.filter { it.primary == o.primary }.singleOrNull()
        pick?.let { o.id to it.id }
    }.toMap()

    // ---------- checks before anything is replaced ----------
    sealed interface Problem {
        data object NotABackup : Problem
        /** Made by a newer app (database or format), which this one can't read. */
        data class Newer(val appVersion: String) : Problem
    }

    fun isSqlite(head: ByteArray) = head.size >= 16 && String(head, 0, 15, Charsets.US_ASCII) == "SQLite format 3"

    fun check(manifest: Properties?, dbHead: ByteArray?, currentDbVersion: Int): Problem? {
        if (manifest == null || dbHead == null || !isSqlite(dbHead)) return Problem.NotABackup
        val format = manifest.getProperty("format")?.toIntOrNull() ?: return Problem.NotABackup
        val dbVersion = manifest.getProperty("db_version")?.toIntOrNull() ?: return Problem.NotABackup
        if (format > FORMAT || dbVersion > currentDbVersion) return Problem.Newer(manifest.getProperty("app_version") ?: "?")
        return null
    }
}
