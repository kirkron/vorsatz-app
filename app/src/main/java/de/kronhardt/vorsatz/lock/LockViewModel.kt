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

    /** End of the lock setup tunnel: the confirmed suggestions become the blocklist, and the setup date is recorded. */
    fun finishSetup(selected: List<InstalledApp>) = viewModelScope.launch {
        vapp.blocklist.add(selected) { it.suggest?.name ?: "USER" }
        if (vapp.lock.setupDate == null) vapp.lock.setupDate = LocalDate.now()
        vapp.blocklist.reconcileInstalled()
    }

    /** Debug builds only (D-55): engage a lock as on a day without an alarm, to try the blocker before M6. */
    fun testLock() { vapp.lock.lock(LockReason.FALLBACK) }
}
