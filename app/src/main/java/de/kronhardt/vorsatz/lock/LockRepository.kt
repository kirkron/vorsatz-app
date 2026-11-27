package de.kronhardt.vorsatz.lock

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import de.kronhardt.vorsatz.data.BlockRuleEntity
import de.kronhardt.vorsatz.data.LockEventEntity
import de.kronhardt.vorsatz.data.LockEventType
import de.kronhardt.vorsatz.data.VorsatzDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Lock state and lock settings (FR-LCK-1, -5, FR-TRG-4). The state lives in SharedPreferences, not DataStore
 * (D-56): the blocker reads it synchronously on every app switch and must never wait for a coroutine.
 */
class LockRepository(private val context: Context, private val db: VorsatzDatabase, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("lock", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(LockMachine.decode(prefs.getString(KEY_STATE, null)))
    /** The stored state; use [effective] for what applies right now. */
    val state: StateFlow<LockState> = _state.asStateFlow()

    /** All block rules, kept in memory for the blocker. */
    val rules: StateFlow<List<BlockRuleEntity>> = db.lock().observeRules().stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun zone(): ZoneId = ZoneId.systemDefault()
    fun now(): Instant = Instant.now()
    fun effective(): LockState = LockMachine.effective(_state.value, now(), zone())
    fun isBlocking(): Boolean = LockMachine.isBlocking(_state.value, now(), zone())

    /** Packages blocked today (deferred removals respected, D-6). */
    fun blockedToday(): Set<String> =
        BlockRules.effectiveBlocked(rules.value.map { BlockRules.Rule(it.packageName, it.removeFrom) }, LocalDate.now(zone()))

    private fun set(s: LockState, type: LockEventType?, detail: String? = null) {
        prefs.edit().putString(KEY_STATE, LockMachine.encode(s)).commit()
        _state.value = s
        if (type != null) scope.launch { db.lock().log(LockEventEntity(at = now(), type = type, detail = detail)) }
    }

    fun lock(reason: LockReason) {
        val before = effective()
        val next = LockMachine.lock(_state.value, reason, now(), zone())
        if (next != before || _state.value != next) set(next, if (before is LockState.Unlocked) LockEventType.LOCK else null, reason.name)
    }

    fun emergency(minutes: Long): Boolean {
        val next = LockMachine.emergency(_state.value, minutes, now(), zone()) ?: return false
        set(next, LockEventType.EMERGENCY, "$minutes min"); return true
    }

    fun latestPostpone(day: LocalDate = LocalDate.now(zone())): Instant = day.atTime(latestPostponeTime).atZone(zone()).toInstant()
    fun canPostpone(): Boolean = LockMachine.canPostpone(_state.value, now(), latestPostpone(), zone())

    fun postpone(minutes: Long): Boolean {
        val next = LockMachine.postpone(_state.value, minutes, now(), latestPostpone(), zone()) ?: return false
        set(next, LockEventType.POSTPONE, "$minutes min"); return true
    }

    /** FR-LCK-6: a completed session for [day] releases the lock. */
    fun sessionComplete(day: LocalDate) {
        val before = _state.value
        val next = LockMachine.sessionComplete(before, day)
        if (next != before) set(next, LockEventType.UNLOCK, "session")
    }

    // ---------------- settings ----------------

    /** Latest time a fallback lock can be postponed to (FR-TRG-4; 14:00 default, editable later). */
    var latestPostponeTime: LocalTime
        get() = LocalTime.ofSecondOfDay(prefs.getInt(KEY_LATEST, 14 * 3600).toLong())
        set(v) { prefs.edit().putInt(KEY_LATEST, v.toSecondOfDay()).apply() }

    /** Emergency durations in minutes (FR-LCK-5, default 5/15/30). */
    val emergencyMinutes: List<Long> = listOf(5, 15, 30)

    /** The day the user set up the lock; shown on the overlay ("You set this up yourself on …", §5.4). */
    var setupDate: LocalDate?
        get() = prefs.getString(KEY_SETUP, null)?.let(LocalDate::parse)
        set(v) { prefs.edit().putString(KEY_SETUP, v?.toString()).apply() }

    // ---------------- blocker service status (FR-LCK-7) ----------------

    fun serviceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(context, BlockerService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** When the service was last switched off (recorded by the service itself). */
    var serviceOffSince: Instant?
        get() = prefs.getLong(KEY_OFF_SINCE, -1).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        set(v) { prefs.edit().putLong(KEY_OFF_SINCE, v?.toEpochMilli() ?: -1).apply() }

    /** The neutral "blocking was off" note is shown once per off period (FR-LCK-7: never nags). */
    fun takeServiceOffNotice(): Instant? {
        if (setupDate == null || serviceEnabled()) return null
        val since = serviceOffSince ?: return null
        if (prefs.getLong(KEY_OFF_NOTICED, -1) == since.toEpochMilli()) return null
        prefs.edit().putLong(KEY_OFF_NOTICED, since.toEpochMilli()).apply()
        scope.launch { db.lock().log(LockEventEntity(at = now(), type = LockEventType.SERVICE_DISABLED_DETECTED, detail = since.toString())) }
        return since
    }

    /** Reset (D-60): back to unlocked, no setup. */
    fun clear() { prefs.edit().clear().commit(); _state.value = LockState.Unlocked }

    companion object {
        private const val KEY_STATE = "state"
        private const val KEY_LATEST = "latest_postpone_sec"
        private const val KEY_SETUP = "setup_date"
        private const val KEY_OFF_SINCE = "service_off_since"
        private const val KEY_OFF_NOTICED = "service_off_noticed"
    }
}
