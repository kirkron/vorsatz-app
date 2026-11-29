package de.kronhardt.vorsatz.lock

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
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
    /** Launcher packages: the overlay stays on the home screen after the blocked app was sent there (D-59). */
    private var homes: Set<String> = emptySet()
    /** The blocked app the overlay stands for (it was sent to the background, D-59). */
    private var intercepted: String? = null
    private var installReceiver: BroadcastReceiver? = null
    private var presentReceiver: BroadcastReceiver? = null
    private var audioFocus: AudioFocusRequest? = null
    private val recheck = Runnable { evaluate() }

    override fun onServiceConnected() {
        app.lock.serviceOffSince = null
        // D-87: once on again, a later "blocker is off" shows on Today again even if it was dismissed before
        app.getSharedPreferences("settings", MODE_PRIVATE).edit()
            .remove(de.kronhardt.vorsatz.today.TodayViewModel.KEY_BLOCKER_HINT_DISMISSED).apply()
        scope.launch {
            fixedAllowed = withContext(Dispatchers.Default) { app.catalog.fixedAllowed() }
            homes = withContext(Dispatchers.Default) { app.catalog.homes() }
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
        // FR-TRG-8: the first unlock after an alarm lock opens the planner (USER_PRESENT needs a runtime receiver)
        presentReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { if (app.trigger.takeAutoOpen()) openPlanner(returnPkg = null) }
        }
        ContextCompat.registerReceiver(this, presentReceiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        val cls = e.className?.toString().orEmpty()
        // our own overlay window reports our package too; only our activities count as "Vorsatz in front"
        if (pkg == packageName && !cls.startsWith("$packageName.")) return
        // notification shade, quick settings, volume panel: keep the current decision
        if (pkg == "com.android.systemui") return
        // D-90: TalkBack's menus, the Accessibility Menu or Select to Speak must not close the overlay while someone uses it
        if (pkg in assistivePackages()) return
        foregroundPkg = pkg
        evaluate()
    }

    override fun onInterrupt() {}

    /** Packages of the enabled accessibility services other than ours (screen reader, menus, switch access). */
    private fun assistivePackages(): Set<String> = runCatching {
        getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .mapNotNull { it.resolveInfo?.serviceInfo?.packageName }.filterNot { it == packageName }.toSet()
    }.getOrDefault(emptySet())

    /** Show or hide the overlay for the app in front; wake up again when a postpone or emergency window ends. */
    private fun evaluate() {
        handler.removeCallbacks(recheck)
        val pkg = foregroundPkg
        val lock = app.lock
        val locked = lock.isBlocking()
        val blocking = pkg != null && locked && pkg in lock.blockedToday() && pkg !in fixedAllowed
        if (BuildConfig.DEBUG) Log.d(TAG, "evaluate pkg=$pkg locked=$locked listed=${pkg in lock.blockedToday()} allowed=${pkg in fixedAllowed} -> $blocking")
        val held = intercepted
        when {
            blocking -> intercept(pkg!!)
            // after sending the blocked app home, the overlay stays on the home screen until the user acts
            held != null && locked && (pkg == null || pkg in homes) -> show(held)
            else -> { intercepted = null; hide() }
        }
        val until = when (val s = lock.effective()) { is LockState.Postponed -> s.until; is LockState.TempUnlocked -> s.until; else -> null }
        if (until != null) handler.postDelayed(recheck, Duration.between(Instant.now(), until).toMillis().coerceAtLeast(0) + 500)
    }

    /**
     * D-59: the blocked app goes to the background first (Home), so it stops like any app you leave and doesn't
     * keep playing videos or ads behind the overlay; audio focus pauses players that keep running in the background.
     */
    private fun intercept(pkg: String) {
        intercepted = pkg
        performGlobalAction(GLOBAL_ACTION_HOME)
        takeAudioFocus()
        show(pkg)
    }

    private fun takeAudioFocus() {
        if (audioFocus != null) return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_UNKNOWN).build())
            .setOnAudioFocusChangeListener { }
            .build()
        runCatching { getSystemService(AudioManager::class.java).requestAudioFocus(req) }
        audioFocus = req
    }

    private fun releaseAudioFocus() {
        audioFocus?.let { runCatching { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) } }
        audioFocus = null
    }

    /** Emergency access or postpone: the blocked app opens again where the user wanted to go. */
    private fun reopen(pkg: String) {
        intercepted = null
        hide()
        app.catalog.launchIntent(pkg)?.let { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    private fun show(pkg: String) {
        if (overlay != null && overlayPkg == pkg) { if (BuildConfig.DEBUG) Log.d(TAG, "overlay shown $pkg (kept)"); return }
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
                        onPlanNow = { intercepted = null; hide(); openPlanner(returnPkg = pkg) },
                        onEmergency = { m -> if (app.lock.emergency(m)) reopen(pkg) },
                        onPostpone = { m -> if (app.lock.postpone(m)) reopen(pkg) },
                        onHome = { intercepted = null; hide(); performGlobalAction(GLOBAL_ACTION_HOME) },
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
        params.title = getString(de.kronhardt.vorsatz.R.string.overlay_title, app.catalog.label(pkg))
        runCatching { getSystemService(WindowManager::class.java).addView(view, params) }
            .onSuccess { overlay = view; owner = o; overlayPkg = pkg; if (BuildConfig.DEBUG) Log.d(TAG, "overlay shown $pkg") }
            .onFailure { e -> o.stop(); Log.w(TAG, "overlay failed", e) }
    }

    private fun hide() {
        releaseAudioFocus()
        overlay?.let { v -> runCatching { getSystemService(WindowManager::class.java).removeView(v) }; if (BuildConfig.DEBUG) Log.d(TAG, "overlay hidden") }
        owner?.stop()
        overlay = null; owner = null; overlayPkg = null
    }

    /**
     * Opens the session ([Plan now], or the first unlock after an alarm, FR-TRG-8). With [returnPkg] the end note
     * offers to continue to the blocked app (FR-PLN-12). Allowed from the background: accessibility services are
     * exempt from the background-activity-start limits (§8.4).
     */
    private fun openPlanner(returnPkg: String?) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_PLAN, true)
                .apply { if (returnPkg != null) putExtra(MainActivity.EXTRA_RETURN_PKG, returnPkg) },
        )
    }

    override fun onUnbind(intent: Intent?): Boolean {
        app.lock.serviceOffSince = Instant.now()        // FR-LCK-7
        hide()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        installReceiver?.let { runCatching { unregisterReceiver(it) } }
        presentReceiver?.let { runCatching { unregisterReceiver(it) } }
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
