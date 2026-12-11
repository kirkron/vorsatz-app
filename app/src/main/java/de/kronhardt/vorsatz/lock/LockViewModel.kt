package de.kronhardt.vorsatz.lock

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.data.BlockRuleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import de.kronhardt.vorsatz.calendar.CalendarRepository
import de.kronhardt.vorsatz.calendar.DeviceCalendar
import de.kronhardt.vorsatz.calendar.WriteTarget
import de.kronhardt.vorsatz.trigger.FallbackMode
import de.kronhardt.vorsatz.trigger.NextAlarm
import de.kronhardt.vorsatz.trigger.Trigger
import de.kronhardt.vorsatz.trigger.TriggerPlanner
import de.kronhardt.vorsatz.trigger.TriggerSettings

/** System status the lock depends on (FR-SET-1 steps, FR-LCK-7). */
data class LockSetupStatus(val serviceOn: Boolean = false, val batteryUnrestricted: Boolean = false, val notificationsAllowed: Boolean = false)

data class LockSnack(val text: String, val undo: (() -> Unit)? = null)

/** Settings → lock, blocked apps, add apps, lock setup tunnel (FR-LCK-3, D-47, FR-SET-1). */
class LockViewModel(app: Application) : AndroidViewModel(app) {
    private val vapp = app as VorsatzApp
    val rules: StateFlow<List<BlockRuleEntity>> = vapp.lock.rules
    val lockState: StateFlow<LockState> = vapp.lock.state

    private val _installed = MutableStateFlow<List<InstalledApp>?>(null)
    /** Launcher apps, null while loading. */
    val installed: StateFlow<List<InstalledApp>?> = _installed.asStateFlow()

    private val _status = MutableStateFlow(LockSetupStatus())
    val status: StateFlow<LockSetupStatus> = _status.asStateFlow()

    private val _snacks = MutableSharedFlow<LockSnack>(extraBufferCapacity = 4)
    val snacks: SharedFlow<LockSnack> = _snacks

    private fun str(id: Int, vararg a: Any) = getApplication<Application>().getString(id, *a)

    fun loadApps() = viewModelScope.launch { _installed.value = withContext(Dispatchers.Default) { vapp.catalog.launcherApps() } }

    fun refreshStatus() {
        val c = getApplication<Application>()
        val pm = c.getSystemService(PowerManager::class.java)
        _status.value = LockSetupStatus(
            serviceOn = vapp.lock.serviceEnabled(),
            batteryUnrestricted = pm.isIgnoringBatteryOptimizations(c.packageName),
            notificationsAllowed = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val setupDone: Boolean get() = vapp.lock.setupDate != null
    fun isLockedNow(): Boolean = vapp.lock.effective() !is LockState.Unlocked
    fun effective(): LockState = vapp.lock.effective()

    /** "Add apps" (D-47): strengthening, so immediate even during a lock, with Undo. */
    fun addApps(apps: List<InstalledApp>) = viewModelScope.launch {
        val added = vapp.blocklist.add(apps) { "USER" }
        if (added.isEmpty()) return@launch
        _snacks.emit(LockSnack(getApplication<Application>().resources.getQuantityString(R.plurals.snack_blocked, added.size, added.size)) {
            viewModelScope.launch { vapp.blocklist.undoAdd(added) }
        })
    }

    /** Remove (D-47): immediate with Undo outside a lock; deferred to tomorrow during one (D-6). */
    fun remove(rule: BlockRuleEntity) = viewModelScope.launch {
        when (val r = vapp.blocklist.remove(rule.packageName)) {
            is RemoveResult.Removed -> _snacks.emit(LockSnack(str(R.string.snack_unblocked, rule.label)) { viewModelScope.launch { vapp.blocklist.restore(r.rule) } })
            is RemoveResult.Deferred -> _snacks.emit(LockSnack(str(R.string.snack_unblocked_tomorrow, rule.label)))
            null -> {}
        }
    }

    fun keep(pkg: String) = viewModelScope.launch { vapp.blocklist.keep(pkg) }

    // ---------------- trigger settings (M6, FR-TRG-1…4, FR-SET-1) ----------------

    private val _trigger = MutableStateFlow(vapp.trigger.settings)
    val trigger: StateFlow<TriggerSettings> = _trigger.asStateFlow()
    private val _latest = MutableStateFlow(vapp.lock.latestPostponeTime)
    val latestPostpone: StateFlow<LocalTime> = _latest.asStateFlow()
    val clockChosen: Boolean get() = vapp.trigger.clockChosen

    fun clockApps(): List<Pair<String, String>> = vapp.catalog.clockApps()
    fun nextAlarm(): NextAlarm? = vapp.trigger.nextAlarm()
    fun nextLock(): Trigger? = vapp.trigger.scheduled
    fun eveningTime(): LocalTime = vapp.trigger.eveningReminderTime()
    fun eveningLearned(): Boolean = vapp.trigger.eveningStarts().size >= 3
    fun resetEvening() { vapp.trigger.resetEveningLearning(); _snacks.tryEmit(LockSnack(str(R.string.snack_evening_reset))) }

    fun setClock(pkg: String?) { vapp.trigger.clockChosen = true; saveTrigger(_trigger.value.copy(clockPackage = pkg)) }

    /** The fallback times as entered (one, two or seven), expanded to all weekdays. */
    fun setFallback(mode: FallbackMode, entered: List<LocalTime>) =
        saveTrigger(_trigger.value.copy(fallbackMode = mode, fallback = TriggerPlanner.expand(mode, entered)))

    fun setLatestPostpone(t: LocalTime) { vapp.lock.latestPostponeTime = t; _latest.value = t }

    private fun saveTrigger(s: TriggerSettings) { vapp.trigger.settings = s; _trigger.value = s }

    // ---------------- write calendar (D-20, user feedback on M5) ----------------

    private val _targets = MutableStateFlow<List<DeviceCalendar>>(emptyList())
    val writeTargets: StateFlow<List<DeviceCalendar>> = _targets.asStateFlow()

    fun loadWriteTargets() = viewModelScope.launch {
        val c = getApplication<Application>()
        _targets.value = runCatching { WriteTarget.candidates(c, CalendarRepository(c.contentResolver).calendars()) }.getOrDefault(emptyList())
    }

    fun writeTarget(): DeviceCalendar? = WriteTarget.selected(getApplication(), _targets.value)
    fun setWriteTarget(id: Long) { WriteTarget.remember(getApplication(), id); _targets.value = _targets.value.toList() }

    // ---------------- reset (D-60) ----------------

    /** Not during a lock: resetting would be an instant unlock (D-6). */
    fun canReset(): Boolean = vapp.lock.effective() is LockState.Unlocked

    fun resetAll(onDone: () -> Unit) = viewModelScope.launch { if (canReset()) { vapp.resetAll(); onDone() } }

    /** End of the lock setup tunnel: the confirmed suggestions become the blocklist, and the setup date is recorded. */
    fun finishSetup(selected: List<InstalledApp>, all: List<InstalledApp> = emptyList()) = viewModelScope.launch {
        vapp.blocklist.add(selected) { it.suggest?.name ?: "USER" }
        // unticked apps that were blocked are removed (deferred to tomorrow during a lock, D-6)
        val chosen = selected.mapTo(HashSet()) { it.packageName }
        all.filter { it.packageName !in chosen }.forEach { a -> if (rules.value.any { it.packageName == a.packageName }) vapp.blocklist.remove(a.packageName) }
        if (vapp.lock.setupDate == null) vapp.lock.setupDate = LocalDate.now()
        vapp.blocklist.reconcileInstalled()
        vapp.trigger.reschedule()
    }

    // ---------------- developer options, calibration (D-69) ----------------

    private val prefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
    /** Hidden developer options (5 taps on the version), debug builds only. */
    var devMode: Boolean
        get() = prefs.getBoolean("dev_mode", false)
        set(v) { prefs.edit().putBoolean("dev_mode", v).apply() }

    fun calibrationApplied(): Double = vapp.calibration.applied
    /** D-114 */
    var paceLearning: Boolean
        get() = vapp.pacing.enabled
        set(v) { vapp.pacing.enabled = v }
    fun resetCalibration() { vapp.calibration.reset(); _snacks.tryEmit(LockSnack(str(R.string.snack_calibration_reset))) }

    /** D-117: completed one-off tasks, to bring back or delete (each with Undo, D-30). */
    val doneTasks: kotlinx.coroutines.flow.Flow<List<de.kronhardt.vorsatz.data.TaskEntity>> get() = vapp.tasks.observeDone()
    fun restoreTask(t: de.kronhardt.vorsatz.data.TaskEntity) = viewModelScope.launch {
        val u = vapp.tasks.restore(t.id)
        _snacks.emit(LockSnack(str(R.string.done_restored, t.title)) { viewModelScope.launch { vapp.tasks.undo(u) } })
    }
    fun deleteTask(t: de.kronhardt.vorsatz.data.TaskEntity) = viewModelScope.launch {
        val u = vapp.tasks.delete(t.id)
        _snacks.emit(LockSnack(str(R.string.done_deleted, t.title)) { viewModelScope.launch { vapp.tasks.undo(u) } })
    }

    /** D-118: a shorter limit deletes what's older right away. */
    var keepFor: de.kronhardt.vorsatz.tasks.KeepFor
        get() = vapp.keepFor.value
        set(v) { vapp.keepFor.value = v; viewModelScope.launch { vapp.purgeOld() } }

    /** Debug builds only (D-55): engage a lock as on a day without an alarm, to try the blocker before M6. */
    fun testLock() { vapp.lock.lock(LockReason.FALLBACK) }
}
