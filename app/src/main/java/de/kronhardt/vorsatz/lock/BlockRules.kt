package de.kronhardt.vorsatz.lock

import android.content.pm.ApplicationInfo

/** Why an app is suggested for blocking (FR-LCK-3). Suggestions only: the list itself is user-managed (D-47). */
enum class SuggestCategory { SOCIAL_VIDEO, GAME, BROWSER }

/**
 * Pure rules for suggesting and protecting apps (FR-LCK-3, FR-LCK-4), unit-tested. Android lookups (launcher
 * apps, browsers, default dialer …) happen in [AppCatalog]; this object only decides.
 */
object BlockRules {

    /** Social media and short video that don't declare the SOCIAL/VIDEO category (FR-LCK-3 seeded list). */
    val SEEDED_SOCIAL_VIDEO = setOf(
        "com.instagram.android", "com.instagram.barcelona", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.reddit.frontpage", "com.twitter.android", "com.google.android.youtube", "com.facebook.katana",
        "com.facebook.lite", "com.snapchat.android", "com.pinterest", "tv.twitch.android.app", "com.tumblr",
        "com.bereal.ft", "com.linkedin.android", "com.netflix.mediaclient", "org.joinmastodon.android",
        "app.bsky", "xyz.blueskyweb.app",
        // short video and streaming (D-71: many don't declare a category)
        "com.google.android.apps.youtube.kids", "com.zhiliaoapp.musically.go", "video.like", "com.kwai.video", "co.triller.droid",
        "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus", "com.netflix.ninja", "com.joyn.joyn", "com.wbd.stream",
        "com.vimeo.android.videoapp", "com.dailymotion.dailymotion", "com.instagram.lite", "com.twitter.android.lite",
        "com.reddit.relay", "com.ninegag.android.app", "com.imgur.mobile", "com.quora.android",
    )

    /**
     * Default allowlist (FR-LCK-4): never suggested, even if their category matches, but the user may still block
     * them. LLM apps (for looking things up), messengers and email, maps, authenticators.
     */
    val DEFAULT_ALLOWED = setOf(
        // LLM apps
        "com.google.android.apps.bard", "com.anthropic.claude", "com.openai.chatgpt", "ai.perplexity.app.android",
        "com.microsoft.copilot",
        // messengers and email
        "com.whatsapp", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.google.android.apps.messaging",
        "com.facebook.orca", "com.discord", "ch.threema.app", "com.google.android.gm", "com.microsoft.office.outlook",
        "com.samsung.android.messaging", "com.android.mms",
        // maps, authenticators
        "com.google.android.apps.maps", "com.google.android.apps.authenticator2", "com.azure.authenticator",
        "com.authy.authy",
    )

    /** Fixed allowlist parts that don't depend on the device's defaults (the rest comes from [AppCatalog]). */
    val ALWAYS_ALLOWED_STATIC = setOf(
        "de.kronhardt.vorsatz", "com.android.systemui", "com.android.settings", "com.google.android.calendar",
        "com.google.android.permissioncontroller", "com.android.permissioncontroller", "com.google.android.packageinstaller",
        "com.android.packageinstaller", "com.google.android.deskclock", "com.android.deskclock",
    )

    /**
     * The suggestion category of an app, or null. [appCategory] is ApplicationInfo.category, [isBrowser] whether it
     * handles http(s) VIEW intents.
     */
    fun suggest(pkg: String, appCategory: Int, isBrowser: Boolean, isGameFlag: Boolean = false): SuggestCategory? = when {
        pkg in DEFAULT_ALLOWED -> null
        pkg in SEEDED_SOCIAL_VIDEO -> SuggestCategory.SOCIAL_VIDEO
        appCategory == ApplicationInfo.CATEGORY_SOCIAL || appCategory == ApplicationInfo.CATEGORY_VIDEO -> SuggestCategory.SOCIAL_VIDEO
        appCategory == ApplicationInfo.CATEGORY_GAME || isGameFlag -> SuggestCategory.GAME
        isBrowser -> SuggestCategory.BROWSER
        else -> null
    }

    /**
     * The blocklist in force [today] (D-6): rules whose deferred removal date has come no longer count.
     */
    fun effectiveBlocked(rules: List<Rule>, today: java.time.LocalDate): Set<String> =
        rules.filter { it.removeFrom == null || today.isBefore(it.removeFrom) }.mapTo(HashSet()) { it.packageName }

    /** What the blocker needs from a stored rule. */
    data class Rule(val packageName: String, val removeFrom: java.time.LocalDate?)
}
