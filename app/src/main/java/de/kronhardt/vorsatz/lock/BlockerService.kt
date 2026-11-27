package de.kronhardt.vorsatz.lock

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import android.util.Log
import de.kronhardt.vorsatz.BuildConfig
import de.kronhardt.vorsatz.MainActivity
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.ui.theme.VorsatzTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

/**
 * The blocker (§8.4, FR-LCK-2): watches which app comes to the front and, while locked, covers blocklisted apps
 * with the block overlay (a TYPE_ACCESSIBILITY_OVERLAY window, no SYSTEM_ALERT_WINDOW). It reads no window content.
 */
class BlockerService : AccessibilityService() {
    private val app get() = application as VorsatzApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var overlayPkg: String? = null
    /**
     * The app in front, as last reported. Deliberately not kept across service restarts: switches that happen while
     * the service is unbound (e.g. while uiautomator suspends accessibility services) are missed, and a stale guess
     * would cover the wrong app. After a restart the next real app switch decides.
     */
    private var foregroundPkg: String? = null
    private var fixedAllowed: Set<String> = BlockRules.ALWAYS_ALLOWED_STATIC
    private var installReceiver: BroadcastReceiver? = null
    private val recheck = Runnable { evaluate() }

    override fun onServiceConnected() {
        app.lock.serviceOffSince = null
        scope.launch {
            fixedAllowed = withContext(Dispatchers.Default) { app.catalog.fixedAllowed() }
            withContext(Dispatchers.Default) { app.blocklist.applyDueRemovals(); app.blocklist.reconcileInstalled() }
        }
        // re-evaluate whenever the lock state or the blocklist changes (e.g. a lock engages while a blocked app is open)
        scope.launch { app.lock.state.combine(app.lock.rules) { _, _ -> }.collect { evaluate() } }   // also runs once right away
        // D-48: new installs matching a suggestion category are blocked right away (runtime registration, API 26+)
        installReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                val pkg = i.data?.schemeSpecificPart ?: return
                scope.launch(Dispatchers.Default) { app.blocklist.autoBlock(pkg); app.blocklist.rememberInstalled(pkg) }
            }
        }
        ContextCompat.registerReceiver(this, installReceiver, IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        val cls = e.className?.toString().orEmpty()
        // our own overlay window reports our package too; only our activities count as "Vorsatz in front"
        if (pkg == packageName && !cls.startsWith("$packageName.")) return
        // notification shade, quick settings, volume panel: keep the current decision
        if (pkg == "com.android.systemui") return
        foregroundPkg = pkg
        evaluate()
    }

    override fun onInterrupt() {}

    /** Show or hide the overlay for the app in front; wake up again when a postpone or emergency window ends. */
    private fun evaluate() {
        handler.removeCallbacks(recheck)
        val pkg = foregroundPkg
        val lock = app.lock
        val blocking = pkg != null && lock.isBlocking() && pkg in lock.blockedToday() && pkg !in fixedAllowed
        if (BuildConfig.DEBUG) Log.d(TAG, "evaluate pkg=$pkg locked=${lock.isBlocking()} listed=${pkg in lock.blockedToday()} allowed=${pkg in fixedAllowed} -> $blocking")
        if (blocking) show(pkg!!) else hide()
        val until = when (val s = lock.effective()) { is LockState.Postponed -> s.until; is LockState.TempUnlocked -> s.until; else -> null }
        if (until != null) handler.postDelayed(recheck, Duration.between(Instant.now(), until).toMillis().coerceAtLeast(0) + 500)
    }

    private fun show(pkg: String) {
        if (overlay != null && overlayPkg == pkg) return
        hide()
        val o = OverlayOwner().also { it.start() }
        val label = app.catalog.label(pkg)
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o); setViewTreeViewModelStoreOwner(o)
            setContent {
                VorsatzTheme {
                    BlockOverlay(
                        appLabel = label,
                        lock = app.lock,
                        usualMinutes = { app.usualSessionMinutes() },
                        onPlanNow = { planNow(pkg) },
                        onEmergency = { m -> app.lock.emergency(m) },
                        onPostpone = { m -> app.lock.postpone(m) },
                        onHome = { performGlobalAction(GLOBAL_ACTION_HOME) },
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        runCatching { getSystemService(WindowManager::class.java).addView(view, params) }
            .onSuccess { overlay = view; owner = o; overlayPkg = pkg; if (BuildConfig.DEBUG) Log.d(TAG, "overlay shown $pkg") }
            .onFailure { e -> o.stop(); Log.w(TAG, "overlay failed", e) }
    }

    private fun hide() {
        overlay?.let { v -> runCatching { getSystemService(WindowManager::class.java).removeView(v) }; if (BuildConfig.DEBUG) Log.d(TAG, "overlay hidden") }
        owner?.stop()
        overlay = null; owner = null; overlayPkg = null
    }

    /** [Plan now]: opens the session; afterwards the end note offers to continue to the blocked app (FR-PLN-12). */
    private fun planNow(pkg: String) {
        hide()
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_PLAN, true)
                .putExtra(MainActivity.EXTRA_RETURN_PKG, pkg),
        )
    }

    override fun onUnbind(intent: Intent?): Boolean {
        app.lock.serviceOffSince = Instant.now()        // FR-LCK-7
        hide()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        installReceiver?.let { runCatching { unregisterReceiver(it) } }
        handler.removeCallbacks(recheck)
        hide()
        scope.cancel()
        super.onDestroy()
    }
}

private const val TAG = "VorsatzBlocker"

/** Lifecycle, saved state and ViewModel store for a Compose window owned by a service. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    fun start() { saved.performRestore(null); registry.currentState = Lifecycle.State.RESUMED }
    fun stop() { registry.currentState = Lifecycle.State.DESTROYED; viewModelStore.clear() }
}
