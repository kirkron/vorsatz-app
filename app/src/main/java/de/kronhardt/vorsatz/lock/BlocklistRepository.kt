package de.kronhardt.vorsatz.lock

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.data.BlockRuleEntity
import de.kronhardt.vorsatz.data.LockEventEntity
import de.kronhardt.vorsatz.data.LockEventType
import de.kronhardt.vorsatz.data.VorsatzDatabase
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** What removing an app did (D-6): removed now, or deferred to tomorrow because a lock is running. */
sealed interface RemoveResult {
    data class Removed(val rule: BlockRuleEntity) : RemoveResult
    data class Deferred(val from: LocalDate) : RemoveResult
}

/** The user-managed blocklist (FR-LCK-3, D-47, D-48). */
class BlocklistRepository(private val context: Context, private val db: VorsatzDatabase, private val lock: LockRepository, private val catalog: AppCatalog) {
    private val dao = db.lock()
    private val prefs = context.getSharedPreferences("blocklist", Context.MODE_PRIVATE)

    /** Adding is strengthening: immediate, even during a lock. Returns the packages actually added (for Undo). */
    suspend fun add(apps: List<InstalledApp>, source: (InstalledApp) -> String): List<String> {
        val existing = dao.rules().associateBy { it.packageName }
        val new = apps.filter { !it.alwaysAllowed }.map { a ->
            existing[a.packageName]?.copy(removeFrom = null) ?: BlockRuleEntity(a.packageName, a.label, source(a), Instant.now())
        }
        dao.upsertRules(new)
        return new.filter { it.packageName !in existing }.map { it.packageName }
    }

    suspend fun undoAdd(pkgs: List<String>) = dao.deleteRules(pkgs)

    /** Removing is weakening: during a lock it takes effect tomorrow (D-6). */
    suspend fun remove(pkg: String): RemoveResult? {
        val rule = dao.rule(pkg) ?: return null
        return if (lock.effective() !is LockState.Unlocked) {
            val from = LocalDate.now(lock.zone()).plusDays(1)
            dao.upsertRules(listOf(rule.copy(removeFrom = from)))
            RemoveResult.Deferred(from)
        } else {
            dao.deleteRules(listOf(pkg))
            RemoveResult.Removed(rule)
        }
    }

    suspend fun restore(rule: BlockRuleEntity) = dao.upsertRules(listOf(rule))

    /** "Keep blocked": cancels a deferred removal. */
    suspend fun keep(pkg: String) { dao.rule(pkg)?.let { dao.upsertRules(listOf(it.copy(removeFrom = null))) } }

    suspend fun applyDueRemovals() = dao.applyDueRemovals(LocalDate.now(lock.zone()))

    /**
     * D-48: a newly installed app that matches a suggestion category is blocked right away, with a notification
     * offering Undo. Returns the app if it was blocked.
     */
    suspend fun autoBlock(pkg: String): InstalledApp? {
        val app = catalog.describe(pkg) ?: return null
        val cat = app.suggest ?: return null
        if (app.alwaysAllowed || dao.rule(pkg) != null) return null
        dao.upsertRules(listOf(BlockRuleEntity(pkg, app.label, "AUTO_${cat.name}", Instant.now())))
        dao.log(LockEventEntity(at = Instant.now(), type = LockEventType.AUTO_BLOCKED, detail = pkg))
        notifyAutoBlocked(app, cat)
        return app
    }

    /**
     * Catches installs the service missed (it may not have been running): compares the launcher apps with the set
     * seen last time. The first scan only records what is there.
     */
    suspend fun reconcileInstalled() {
        val now = catalog.launcherApps().mapTo(HashSet()) { it.packageName }
        val known = prefs.getStringSet(KEY_KNOWN, null)
        if (known != null) (now - known).forEach { autoBlock(it) }
        prefs.edit().putStringSet(KEY_KNOWN, now).apply()
    }

    fun rememberInstalled(pkg: String) {
        val known = prefs.getStringSet(KEY_KNOWN, null) ?: return
        prefs.edit().putStringSet(KEY_KNOWN, known + pkg).apply()
    }

    private fun notifyAutoBlocked(app: InstalledApp, cat: SuggestCategory) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33) return
        ensureChannel(context)
        val id = app.packageName.hashCode()
        fun action(a: String) = PendingIntent.getBroadcast(
            context, (a + app.packageName).hashCode(),
            Intent(context, AutoBlockReceiver::class.java).setAction(a).putExtra(EXTRA_PKG, app.packageName).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.auto_blocked_title, app.label))
            .setContentText(context.getString(R.string.auto_blocked_text, context.getString(categoryLabel(cat))))
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.undo), action(ACTION_UNDO))
            .addAction(0, context.getString(R.string.ok), action(ACTION_OK))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }

    companion object {
        const val CHANNEL = "blocklist"
        const val ACTION_UNDO = "de.kronhardt.vorsatz.AUTO_BLOCK_UNDO"
        const val ACTION_OK = "de.kronhardt.vorsatz.AUTO_BLOCK_OK"
        const val EXTRA_PKG = "pkg"
        const val EXTRA_ID = "id"
        private const val KEY_KNOWN = "known_packages"

        fun categoryLabel(c: SuggestCategory): Int = when (c) {
            SuggestCategory.SOCIAL_VIDEO -> R.string.cat_social_video
            SuggestCategory.GAME -> R.string.cat_games
            SuggestCategory.BROWSER -> R.string.cat_browsers
        }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.channel_blocklist), NotificationManager.IMPORTANCE_DEFAULT))
            }
        }
    }
}

/** Undo / OK on the auto-block notification (D-48). Undo is immediate even during a lock. */
class AutoBlockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as VorsatzApp
        val pkg = intent.getStringExtra(BlocklistRepository.EXTRA_PKG) ?: return
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(BlocklistRepository.EXTRA_ID, 0))
        if (intent.action == BlocklistRepository.ACTION_UNDO) {
            val pending = goAsync()
            app.appScope.launch { try { app.blocklist.undoAdd(listOf(pkg)) } finally { pending.finish() } }
        }
    }
}
