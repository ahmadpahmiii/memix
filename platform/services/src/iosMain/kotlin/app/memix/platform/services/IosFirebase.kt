package app.memix.platform.services

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppConfig
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.ads.InterstitialRules
import app.memix.core.domain.limitProblems
import kotlin.coroutines.resume
import kotlin.experimental.ExperimentalNativeApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSBundle

private const val ANALYTICS_TAG = "MemixAnalytics"

@OptIn(ExperimentalNativeApi::class)
private val isDebugBinary: Boolean get() = Platform.isDebugBinary

/** Console output plus Crashlytics: debug lines become breadcrumbs on the next crash report, errors become non-fatal reports (as on Android). */
internal class IosLogger(private val crashReporter: NativeCrashReporter?) : Logger {
    override fun debug(tag: String, message: String) {
        if (isDebugBinary) println("D/$tag: $message")
        crashReporter?.log("$tag: $message")
    }

    override fun error(tag: String, message: String, throwable: Throwable?) {
        println("E/$tag: $message${throwable?.let { "\n" + it.stackTraceToString() }.orEmpty()}")
        crashReporter?.log("$tag: $message")
        crashReporter?.recordNonFatal("$tag: $message", throwable?.stackTraceToString().orEmpty())
    }
}

/**
 * Firebase Analytics on iOS. Collection starts off and every consent type is denied by the app's Info.plist (the iOS twin of Android's
 * manifest defaults), so nothing is collected before the consent gate decides; [setCollectionEnabled] then sets the analytics consent and the
 * switch together. Without a Swift bridge (no `GoogleService-Info.plist`) events are dropped. Debug builds also print each event.
 */
internal class IosAnalytics(private val bridge: NativeAnalytics?) : Analytics {
    override fun log(event: AnalyticsEvent) {
        bridge?.log(event.name, event.params)
        if (isDebugBinary) {
            println("D/$ANALYTICS_TAG: ${event.name} ${event.params}")
            event.limitProblems().forEach { println("W/$ANALYTICS_TAG: ${event.name}: $it") }
        }
    }

    override fun setCollectionEnabled(enabled: Boolean) {
        bridge?.setCollectionEnabled(enabled)
        if (isDebugBinary) println("D/$ANALYTICS_TAG: collection ${if (enabled) "on" else "off"}")
    }
}

/**
 * Remote Config plus the build's own values. Remote Config wins for `media_base_url` and `privacy_policy_url` (the move to R2 is one console edit);
 * until the console has them, the build's Info.plist values (`MemixMediaBaseUrl`, `MemixPrivacyPolicyUrl`, from the local xcconfig) keep things working,
 * the same fallback Android reads from `local.properties`. Ad unit ids and the Supabase settings come from Info.plist only.
 */
internal class IosAppConfig(private val bridge: NativeRemoteConfig?) : AppConfig {
    init {
        bridge?.setDefaults(
            mapOf(
                MEDIA_BASE_URL to "",
                PRIVACY_POLICY_URL to "",
                GIF_SEARCH_KEY to "",
                READ_ALOUD_ENABLED to "false",
                TOOLS_OFF to "",
                INTERSTITIAL_ENABLED to InterstitialRules.Default.enabled.toString(),
                INTERSTITIAL_EVERY_N_EXPORTS to InterstitialRules.DEFAULT_EVERY_NTH_EXPORT.toString(),
            ),
        )
    }

    override suspend fun refresh(): Outcome<Unit> {
        val remote = bridge ?: return Outcome.Success(Unit)
        val error = suspendCancellableCoroutine<NativeError?> { continuation ->
            remote.fetchAndActivate(object : NativeCompletion {
                override fun finished(error: NativeError?) {
                    if (continuation.isActive) continuation.resume(error)
                }
            })
        }
        return when {
            error == null -> Outcome.Success(Unit)
            error.offline -> Outcome.Failure(AppError.Offline)
            else -> Outcome.Failure(AppError.Unexpected(IllegalStateException("Remote Config: ${error.message}")))
        }
    }

    override val mediaBaseUrl: String get() = remoteValue(MEDIA_BASE_URL).ifEmpty { plistValue(MEDIA_BASE_URL_KEY) }

    override val privacyPolicyUrl: String get() = remoteValue(PRIVACY_POLICY_URL).ifEmpty { plistValue(PRIVACY_POLICY_URL_KEY) }

    override val gifSearchKey: String get() = remoteValue(GIF_SEARCH_KEY)

    override val isReadAloudOn: Boolean get() = remoteValue(READ_ALOUD_ENABLED).toRemoteBoolean() ?: false

    override val toolsOff: String get() = remoteValue(TOOLS_OFF)

    // The same form as Android's "1.0.0 (123)": short version and build number from the app's Info.plist.
    override val versionLabel: String by lazy { "${plistValue(SHORT_VERSION_KEY)} (${plistValue(BUILD_NUMBER_KEY)})" }

    // No forced update until the App Store has a page to send people to (P7-10b): with it, add the key `min_version_ios` here and in the defaults.
    override val versionCode: Long get() = plistValue(BUILD_NUMBER_KEY).toLongOrNull() ?: AppConfig.LOCAL_VERSION_CODE

    override val minVersionCode: Long get() = 0L

    override val storePageUrl: String get() = ""

    override val rewardedAdUnitId: String get() = plistValue(REWARDED_AD_UNIT_KEY)

    override val interstitialAdUnitId: String get() = plistValue(INTERSTITIAL_AD_UNIT_KEY)

    // A key the console has never set reads as the in-app default (set above), so the ad is never switched off by a missing value.
    override val interstitialRules: InterstitialRules
        get() = InterstitialRules.of(
            enabled = remoteValue(INTERSTITIAL_ENABLED).toRemoteBoolean() ?: InterstitialRules.Default.enabled,
            everyNthExport = remoteValue(INTERSTITIAL_EVERY_N_EXPORTS).trim().toLongOrNull() ?: 0L,
        )

    override val supabaseUrl: String get() = plistValue(SUPABASE_URL_KEY)

    override val supabasePublishableKey: String get() = plistValue(SUPABASE_PUBLISHABLE_KEY_KEY)

    // Not used until Sign in with Apple is there too (IosGoogleSignIn).
    override val googleWebClientId: String get() = ""

    private fun remoteValue(key: String): String = bridge?.value(key)?.trim().orEmpty()

    // The spellings Firebase's own `asBoolean` accepts; anything else (a console typo) is "not set".
    private fun String.toRemoteBoolean(): Boolean? = when (trim().lowercase()) {
        "1", "true", "t", "yes", "y", "on" -> true
        "0", "false", "f", "no", "n", "off" -> false
        else -> null
    }

    private companion object {
        const val MEDIA_BASE_URL = "media_base_url"
        const val PRIVACY_POLICY_URL = "privacy_policy_url"
        const val GIF_SEARCH_KEY = "gif_search_key"
        const val READ_ALOUD_ENABLED = "read_aloud_enabled"
        const val TOOLS_OFF = "tools_off"
        const val INTERSTITIAL_ENABLED = "interstitial_enabled"
        const val INTERSTITIAL_EVERY_N_EXPORTS = "interstitial_every_n_exports"
        const val MEDIA_BASE_URL_KEY = "MemixMediaBaseUrl"
        const val PRIVACY_POLICY_URL_KEY = "MemixPrivacyPolicyUrl"
        const val REWARDED_AD_UNIT_KEY = "MemixAdMobRewardedId"
        const val INTERSTITIAL_AD_UNIT_KEY = "MemixAdMobInterstitialId"
        const val SUPABASE_URL_KEY = "MemixSupabaseUrl"
        const val SUPABASE_PUBLISHABLE_KEY_KEY = "MemixSupabasePublishableKey"
        const val SHORT_VERSION_KEY = "CFBundleShortVersionString"
        const val BUILD_NUMBER_KEY = "CFBundleVersion"
    }
}

/** A string from the app's Info.plist, trimmed; empty when the key is missing or a build setting was left unset. */
internal fun plistValue(key: String): String = (NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String)?.trim().orEmpty()
