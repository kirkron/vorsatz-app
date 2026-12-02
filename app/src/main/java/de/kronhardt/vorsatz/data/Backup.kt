package de.kronhardt.vorsatz.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import de.kronhardt.vorsatz.BuildConfig
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.calendar.CalendarRepository
import de.kronhardt.vorsatz.lock.LockState
import de.kronhardt.vorsatz.planning.BlockFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * D-86: export everything (database, settings, attachments) to one zip file at a place the user picks, and import
 * it again, e.g. to move from a debug build to a release, or to a new phone. Calendar blocks stay in the calendar.
 * Import replaces all data and restarts the app; it is refused during a lock (it could end it, D-6).
 */
class Backup(private val app: VorsatzApp) {

    data class Info(val created: Instant?, val appVersion: String)

    sealed interface Result {
        data class Ok(val info: Info) : Result
        data class Refused(val problem: BackupFormat.Problem) : Result
        data object Locked : Result
    }

    private val dbFile: File get() = app.getDatabasePath(BackupFormat.DB)
    private fun currentDbVersion(): Int = app.database.openHelper.readableDatabase.version

    fun fileName(today: java.time.LocalDate) = "vorsatz-backup-$today.zip"

    suspend fun export(to: Uri) = withContext(Dispatchers.IO) {
        val db = app.database.openHelper.writableDatabase
        db.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }   // everything into the main file
        val manifest = Properties().apply {
            setProperty("format", BackupFormat.FORMAT.toString())
            setProperty("app_version", BuildConfig.VERSION_NAME)
            setProperty("app_version_code", BuildConfig.VERSION_CODE.toString())
            setProperty("db_version", db.version.toString())
            setProperty("created", Instant.now().toString())
        }
        val out = app.contentResolver.openOutputStream(to, "wt") ?: error("can't write")
        ZipOutputStream(out.buffered()).use { z ->
            fun entry(name: String, write: (java.io.OutputStream) -> Unit) { z.putNextEntry(ZipEntry(name)); write(z); z.closeEntry() }
            entry(BackupFormat.MANIFEST) { manifest.store(it, "Vorsatz backup") }
            entry(BackupFormat.DB) { os -> dbFile.inputStream().use { it.copyTo(os) } }
            BackupFormat.PREF_FILES.forEach { name ->
                val text = BackupFormat.encodePrefs(app.getSharedPreferences(name, Context.MODE_PRIVATE).all)
                entry(BackupFormat.PREFS_DIR + name) { it.write(text.toByteArray()) }
            }
            calendarRefs()?.let { refs -> entry(BackupFormat.CALENDARS) { it.write(BackupFormat.encodeCalendars(refs).toByteArray()) } }
            File(app.filesDir, AttachmentStore.DIR).listFiles()?.filter { it.isFile }?.forEach { f ->
                entry(BackupFormat.ATTACH_DIR + f.name) { os -> f.inputStream().use { it.copyTo(os) } }
            }
        }
    }

    /** Unpacks [from] into a scratch folder and checks it; nothing is replaced yet. */
    private fun unpack(from: Uri): Pair<File, Properties?> {
        val tmp = File(app.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        val input = app.contentResolver.openInputStream(from) ?: error("can't read")
        ZipInputStream(input.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory || !BackupFormat.acceptedEntry(e.name)) continue
                val f = File(tmp, e.name).apply { parentFile?.mkdirs() }
                f.outputStream().use { z.copyTo(it) }
            }
        }
        val manifest = File(tmp, BackupFormat.MANIFEST).takeIf { it.exists() }?.inputStream()?.use { s -> Properties().apply { load(s) } }
        return tmp to manifest
    }

    private fun checkUnpacked(tmp: File, manifest: Properties?): BackupFormat.Problem? {
        val head = File(tmp, BackupFormat.DB).takeIf { it.exists() }?.inputStream()?.use { s -> ByteArray(16).also { s.read(it) } }
        return BackupFormat.check(manifest, head, currentDbVersion())
    }

    private fun info(m: Properties?) = Info(m?.getProperty("created")?.let { runCatching { Instant.parse(it) }.getOrNull() }, m?.getProperty("app_version") ?: "?")

    /** What's in the file, for the confirmation; or why it can't be imported. */
    suspend fun peek(from: Uri): Result = withContext(Dispatchers.IO) {
        val (tmp, manifest) = runCatching { unpack(from) }.getOrElse { return@withContext Result.Refused(BackupFormat.Problem.NotABackup) }
        try {
            checkUnpacked(tmp, manifest)?.let { Result.Refused(it) } ?: Result.Ok(info(manifest))
        } finally { tmp.deleteRecursively() }
    }

    /** Replaces all data with the backup. On [Result.Ok] the caller restarts the app ([restart]). */
    suspend fun import(from: Uri): Result = withContext(Dispatchers.IO) {
        if (app.lock.effective() !is LockState.Unlocked) return@withContext Result.Locked
        val (tmp, manifest) = runCatching { unpack(from) }.getOrElse { return@withContext Result.Refused(BackupFormat.Problem.NotABackup) }
        try {
            checkUnpacked(tmp, manifest)?.let { return@withContext Result.Refused(it) }

            // point of no return: database
            app.database.close()
            listOf("", "-wal", "-shm", "-journal").forEach { File(dbFile.path + it).delete() }
            File(tmp, BackupFormat.DB).copyTo(dbFile, overwrite = true)

            // preferences (runtime keys keep their current values)
            BackupFormat.PREF_FILES.forEach { name ->
                val f = File(tmp, BackupFormat.PREFS_DIR + name)
                val values = if (f.exists()) BackupFormat.decodePrefs(f.readText()) else emptyMap()
                val prefs = app.getSharedPreferences(name, Context.MODE_PRIVATE)
                val e = prefs.edit()
                prefs.all.keys.filterNot { BackupFormat.isRuntime(name, it) }.forEach { e.remove(it) }
                values.filterKeys { !BackupFormat.isRuntime(name, it) }.forEach { (k, v) ->
                    @Suppress("UNCHECKED_CAST")
                    when (v) {
                        is String -> e.putString(k, v); is Int -> e.putInt(k, v); is Long -> e.putLong(k, v)
                        is Float -> e.putFloat(k, v); is Boolean -> e.putBoolean(k, v); is Set<*> -> e.putStringSet(k, v as Set<String>)
                    }
                }
                e.commit()
            }

            // calendar ids: the same on this phone, re-mapped on another one
            remapCalendars(tmp)

            // attachments
            val dir = File(app.filesDir, AttachmentStore.DIR)
            dir.deleteRecursively(); dir.mkdirs()
            File(tmp, BackupFormat.ATTACH_DIR).listFiles()?.forEach { it.copyTo(File(dir, it.name), overwrite = true) }
            Result.Ok(info(manifest))
        } finally { tmp.deleteRecursively() }
    }

    private fun calendarAccess() = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private suspend fun calendarRefs(): List<BackupFormat.CalRef>? = if (!calendarAccess()) null else runCatching {
        CalendarRepository(app.contentResolver).calendars()
            .map { BackupFormat.CalRef(it.id, it.accountType, it.accountName, it.displayName, it.isPrimary) }
    }.getOrNull()

    /**
     * Calendar and event ids are local row ids of Android's calendar database (D-86). On the same phone they stay valid
     * (uninstalling Vorsatz doesn't touch it); on another phone they differ. So: calendars are mapped by account and
     * name; each block's event is kept only if it is still the same event (marker, title, start), otherwise looked up
     * by those in the mapped calendar, otherwise unlinked (the reconciler then treats it as removed from the calendar).
     * Settings that name calendars follow the mapping; unmapped ids are dropped, never pointed at another calendar.
     */
    private suspend fun remapCalendars(tmp: File) {
        val f = File(tmp, BackupFormat.CALENDARS)
        if (!f.exists()) return
        val now = calendarRefs() ?: return            // no calendar access: ids stay (fine on the same phone)
        val map = BackupFormat.mapCalendars(BackupFormat.decodeCalendars(f.readText()), now)

        SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            data class Row(val id: Long, val cal: Long, val ev: Long, val title: String, val start: Long)
            val rows = db.rawQuery("SELECT id, calendarId, eventId, title, start FROM planned_blocks", null).use { c ->
                buildList { while (c.moveToNext()) add(Row(c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3), c.getLong(4))) }
            }
            for (r in rows) {
                val newCal = map[r.cal] ?: -1L
                val newEv = if (newCal < 0) -1L else findEvent(newCal, r.ev, r.title, r.start) ?: -1L
                if (newCal != r.cal || newEv != r.ev) {
                    db.execSQL("UPDATE planned_blocks SET calendarId = ?, eventId = ? WHERE id = ?", arrayOf<Any>(newCal, newEv, r.id))
                }
            }
        }

        val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val e = settings.edit()
        val target = settings.getLong("write_calendar_id", -1)
        if (target >= 0) map[target]?.let { e.putLong("write_calendar_id", it) } ?: e.remove("write_calendar_id")
        settings.getStringSet("ignored_calendars", null)?.let { ids ->
            e.putStringSet("ignored_calendars", ids.mapNotNull { it.toLongOrNull()?.let(map::get)?.toString() }.toSet())
        }
        // D-105: unlocked events are named by event id, which only holds on the same phone
        if (map.any { (old, new) -> old != new }) e.remove(de.kronhardt.vorsatz.calendar.CalendarSelection.KEY_UNLOCKED)
        e.commit()
    }

    /** The block's event in [calendarId]: the old id if it's still that event, else the event with the marker, title and start. */
    private fun findEvent(calendarId: Long, oldEventId: Long, title: String, startMillis: Long): Long? {
        val sel = "${Events.CALENDAR_ID} = ? AND ${Events.TITLE} = ? AND ${Events.DTSTART} = ? AND ${Events.DELETED} = 0 AND ${Events.DESCRIPTION} LIKE ?"
        val args = arrayOf(calendarId.toString(), title, startMillis.toString(), BlockFormat.MARKER + "%")
        val ids = runCatching {
            app.contentResolver.query(Events.CONTENT_URI, arrayOf(Events._ID), sel, args, null)?.use { c ->
                buildList { while (c.moveToNext()) add(c.getLong(0)) }
            }
        }.getOrNull() ?: return null
        return if (oldEventId in ids) oldEventId else ids.firstOrNull()
    }

    companion object {
        /** Starts the app afresh in a new process, so every part reads the imported data. */
        fun restart(context: Context) {
            val i = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(i)
            Runtime.getRuntime().exit(0)
        }
    }
}
