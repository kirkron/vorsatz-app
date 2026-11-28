package de.kronhardt.vorsatz.lock

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager

/** An installed launcher app as the blocklist screens show it. */
data class InstalledApp(val packageName: String, val label: String, val suggest: SuggestCategory?, val alwaysAllowed: Boolean)

/**
 * Installed apps and their suggestion categories (FR-LCK-3) plus the fixed allowlist (FR-LCK-4). Uses `<queries>`
 * for launcher and http(s) VIEW intents, no QUERY_ALL_PACKAGES (§8.3).
 */
class AppCatalog(private val context: Context) {
    private val pm: PackageManager get() = context.packageManager

    fun launcherApps(): List<InstalledApp> {
        val browsers = browsers()
        val fixed = fixedAllowed()
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .map { ai ->
                InstalledApp(
                    packageName = ai.packageName,
                    label = pm.getApplicationLabel(ai).toString(),
                    suggest = BlockRules.suggest(ai.packageName, ai.category, ai.packageName in browsers, isGame(ai)),
                    alwaysAllowed = ai.packageName in fixed,
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun describe(pkg: String): InstalledApp? = runCatching {
        val ai = pm.getApplicationInfo(pkg, 0)
        InstalledApp(pkg, pm.getApplicationLabel(ai).toString(), BlockRules.suggest(pkg, ai.category, pkg in browsers(), isGame(ai)), pkg in fixedAllowed())
    }.getOrNull()

    /** Older games declare only android:isGame (FLAG_IS_GAME) instead of the game category. */
    @Suppress("DEPRECATION")
    private fun isGame(ai: android.content.pm.ApplicationInfo) = ai.flags and android.content.pm.ApplicationInfo.FLAG_IS_GAME != 0

    fun label(pkg: String): String = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

    fun browsers(): Set<String> =
        pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), PackageManager.MATCH_ALL)
            .mapTo(HashSet()) { it.activityInfo.packageName }

    /** FR-LCK-4 fixed part: Vorsatz, dialer, default SMS app, calendar, clock, settings, keyboards, system UI, launcher. */
    fun fixedAllowed(): Set<String> = buildSet {
        addAll(BlockRules.ALWAYS_ALLOWED_STATIC)
        add(context.packageName)
        runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()?.let(::add)
        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.let(::add)
        fun resolve(i: Intent) = pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }
        addAll(resolve(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)))
        addAll(resolve(Intent(AlarmClock.ACTION_SHOW_ALARMS)))
        addAll(resolve(Intent(Settings.ACTION_SETTINGS)))
        runCatching { context.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.map { it.packageName } }.getOrNull()?.let(::addAll)
    }

    fun launchIntent(pkg: String): Intent? = pm.getLaunchIntentForPackage(pkg)

    /** Home-screen apps (launchers). */
    fun homes(): Set<String> = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).mapTo(HashSet()) { it.activityInfo.packageName }

    /** Clock apps that can show alarms (setup: "Which app wakes you?", FR-TRG-2). */
    fun clockApps(): List<Pair<String, String>> =
        pm.queryIntentActivities(Intent(AlarmClock.ACTION_SHOW_ALARMS), 0).map { it.activityInfo.packageName }.distinct().map { it to label(it) }

    fun icon(pkg: String, sizePx: Int): Bitmap? = runCatching {
        val d = pm.getApplicationIcon(pkg)
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b); d.setBounds(0, 0, sizePx, sizePx); d.draw(c)
        }
    }.getOrNull()
}
