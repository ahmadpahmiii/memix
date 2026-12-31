package app.memix.platform.services

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppConfig
import app.memix.core.domain.account.GoogleSignIn
import app.memix.core.domain.credits.LicenseNotices
import app.memix.core.domain.ads.InterstitialRules
import app.memix.core.domain.AppError
import app.memix.core.domain.DeviceRegion
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.Ads
import app.memix.core.domain.consent.AdsConsent
import app.memix.core.domain.consent.NoTrackingPermission
import app.memix.core.domain.consent.TrackingPermission
import app.memix.core.domain.Outcome
import app.memix.core.domain.drafts.AppFilePlaces
import app.memix.core.domain.limitProblems
import app.memix.core.domain.drafts.LocalCalendar
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaInspector
import app.memix.core.domain.photo.PictureClipboard
import app.memix.core.domain.region.AppLanguageSwitch
import app.memix.core.domain.share.Sharer
import app.memix.core.domain.sound.MediaVolume
import app.memix.core.domain.sound.NetworkStatus
import app.memix.core.domain.sound.SoundLibrary
import app.memix.core.domain.sticker.CatalogStickerSource
import app.memix.core.domain.template.ReadyTemplates
import app.memix.core.domain.translate.TextTranslator
import app.memix.core.domain.stickerpack.WhatsAppStickers
import app.memix.core.domain.video.AppExitReasons
import app.memix.core.domain.video.ExportForeground
import app.memix.core.model.AppLanguage
import com.google.android.gms.tasks.Task
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.FirebaseAnalytics.ConsentStatus
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.google.firebase.remoteconfig.FirebaseRemoteConfigValue
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

actual val platformServicesModule = module {
    single<DeviceRegion> { AndroidDeviceRegion(androidContext()) }
    single<AppLanguageSwitch> { AndroidAppLanguageSwitch(androidContext()) }
    single<Logger> { AndroidLogger() }
    single<AppConfig> { FirebaseAppConfig(androidContext()) }
    single<Analytics> { FirebaseAnalyticsLogger(androidContext()) }
    // Registered at start so the consent form never misses the first activity; the consent SDK and the ad SDK only run when the gate asks.
    single(createdAtStart = true) { CurrentActivity(androidContext() as Application) }
    single<AdsConsent> { AndroidAdsConsent(androidContext(), get()) }
    // Signing in with Google (L-76).
    single<GoogleSignIn> { AndroidGoogleSignIn(androidContext(), get(), get(), get(), Dispatchers.Main) }
    // Android has no tracking permission to ask for (the iOS one is App Tracking Transparency).
    single<TrackingPermission> { NoTrackingPermission }
    single<Ads> { AndroidAds(androidContext(), get(), get(), get(), Dispatchers.IO, Dispatchers.Main) }
    single<MediaFiles> { AndroidMediaFiles(androidContext(), Dispatchers.IO, get()) }
    single<AppFilePlaces> { AndroidFilePlaces(androidContext()) }
    single<MediaInspector> { AndroidMediaInspector(androidContext(), Dispatchers.IO, get()) }
    single<SoundLibrary> { BundledSoundLibrary(get(), get(), Dispatchers.IO) }
    single<ReadyTemplates> { BundledTemplates(get(), get(), get(), get(), get(), Dispatchers.IO) }
    single<CatalogStickerSource> { BundledStickers(get(), get(), Dispatchers.IO) }
    single<ExportForeground> { AndroidExportForeground(androidContext(), get()) }
    single<Sharer> { AndroidSharer(androidContext(), get(), Dispatchers.IO) }
    single<PictureClipboard> { AndroidPictureClipboard(androidContext()) }
    single<AppExitReasons> { AndroidAppExitReasons(androidContext(), Dispatchers.IO) }
    single<LocalCalendar> { AndroidLocalCalendar() }
    single<MediaVolume> { AndroidMediaVolume(androidContext()) }
    single<NetworkStatus> { AndroidNetworkStatus(androidContext()) }
    single<TextTranslator> { AndroidTextTranslator(androidContext(), get(), Dispatchers.IO, get()) }
    single<WhatsAppStickers> { AndroidWhatsAppStickers(androidContext(), Dispatchers.IO, get()) }
    // The Fonts and Open-source software lists of the Credits screen (P5-07), written by the Android build.
    single<LicenseNotices> { androidLicenseNotices(androidContext(), get()) }
}

private class AndroidDeviceRegion(private val context: Context) : DeviceRegion {
    // The phone's regional setting, not the per-app language's: a Hindi app on a US phone is still in the US.
    override fun regionCode(): String? = systemLocale(context).country.ifEmpty { null }

    override fun displayName(regionCode: String, language: AppLanguage): String =
        Locale.Builder().setRegion(regionCode).build().getDisplayCountry(Locale.forLanguageTag(language.code))
}

/** Logcat plus Crashlytics: debug lines become breadcrumbs on the next crash report, errors become non-fatal reports. */
private class AndroidLogger : Logger {
    private val crashlytics = FirebaseCrashlytics.getInstance()

    override fun debug(tag: String, message: String) {
        Log.d(tag, message)
        crashlytics.log("$tag: $message")
    }

    override fun error(tag: String, message: String, throwable: Throwable?) {
        Log.e(tag, message, throwable)
        crashlytics.log("$tag: $message")
        crashlytics.recordException(throwable ?: IllegalStateException("$tag: $message"))
    }
}

/**
 * Firebase Analytics with Google consent mode (P5-04). The manifest starts with collection off and every consent type denied
 * (`google_analytics_default_allow_*`), so nothing is collected before the consent gate decides. [setCollectionEnabled] then
 * sets the analytics consent and the collection switch together. The three ad consent types are never set here: the SDK reads
 * them from the TCF keys Google's form wrote, so they follow the form. Debug builds also print each event to logcat (tag
 * MemixAnalytics), with any breach of Firebase's limits, so a hand check can see it fire while collection is off; events carry
 * no personal data.
 */
private class FirebaseAnalyticsLogger(private val context: Context) : Analytics {
    // Fetched on the first event, not when the import screen's ViewModel is built during app start.
    private val firebase by lazy { firebaseAnalytics() }
    private val isDebugBuild by lazy { (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 }

    // Its permissions (INTERNET, ACCESS_NETWORK_STATE, WAKE_LOCK) come from firebase-analytics' own manifest, merged
    // into the app's; lint on this library module alone can't see the merged manifest.
    @SuppressLint("MissingPermission")
    private fun firebaseAnalytics(): FirebaseAnalytics = FirebaseAnalytics.getInstance(context)

    override fun log(event: AnalyticsEvent) {
        val params = Bundle()
        event.params.forEach { (key, value) -> params.putString(key, value) }
        firebase.logEvent(event.name, params)
        if (isDebugBuild) logForHandCheck(event)
    }

    // Crashlytics has its own switch and stays on: the "Share usage statistics" switch covers analytics only (spec P5-01).
    // Both calls queue on Firebase's own thread in this order: consent is granted before collection starts, and collection
    // stops before consent is denied, so no event can fall between the two. With collection off an event is dropped, not
    // kept (no pings leave the phone), which is why no event is logged before the answer.
    override fun setCollectionEnabled(enabled: Boolean) {
        val consent = mapOf(FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE to if (enabled) ConsentStatus.GRANTED else ConsentStatus.DENIED)
        if (enabled) {
            firebase.setConsent(consent)
            firebase.setAnalyticsCollectionEnabled(true)
        } else {
            firebase.setAnalyticsCollectionEnabled(false)
            firebase.setConsent(consent)
        }
        if (isDebugBuild) Log.d(ANALYTICS_TAG, "collection ${if (enabled) "on" else "off"}")
    }

    private fun logForHandCheck(event: AnalyticsEvent) {
        Log.d(ANALYTICS_TAG, "${event.name} ${event.params}")
        event.limitProblems().forEach { Log.w(ANALYTICS_TAG, "${event.name}: $it") }
    }

    private companion object {
        const val ANALYTICS_TAG = "MemixAnalytics"
    }
}

private class FirebaseAppConfig(private val context: Context) : AppConfig {
    private val remoteConfig = FirebaseRemoteConfig.getInstance().apply {
        setDefaultsAsync(
            mapOf(
                MEDIA_BASE_URL to "",
                PRIVACY_POLICY_URL to "",
                GIF_SEARCH_KEY to "",
                READ_ALOUD_ENABLED to false,
                TOOLS_OFF to "",
                INTERSTITIAL_ENABLED to InterstitialRules.Default.enabled,
                INTERSTITIAL_EVERY_N_EXPORTS to InterstitialRules.DEFAULT_EVERY_NTH_EXPORT.toLong(),
                MIN_VERSION to 0L,
            ),
        )
    }

    // Firebase's own limit is one fetch in 12 hours; a forced update (P6-17) has to arrive sooner. A debug build always asks, for the hand checks.
    private val fetchSettings = FirebaseRemoteConfigSettings.Builder()
        .setMinimumFetchIntervalInSeconds(if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) 0 else FETCH_INTERVAL_S)
        .build()

    override suspend fun refresh(): Outcome<Unit> = try {
        remoteConfig.setConfigSettingsAsync(fetchSettings).await()
        remoteConfig.fetchAndActivate().await()
        Outcome.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Outcome.Failure(AppError.Offline)
    } catch (e: Exception) {
        Outcome.Failure(AppError.Unexpected(e))
    }

    // Remote Config wins (the move to R2 is one console edit). Until the console key exists, the build's value from
    // local.properties (memix.media.baseUrl), which androidApp's manifest carries as meta-data, keeps media loading.
    override val mediaBaseUrl: String
        get() = remoteConfig.getString(MEDIA_BASE_URL).trim().ifEmpty { buildTimeMediaBaseUrl }

    override val privacyPolicyUrl: String
        get() = remoteConfig.getString(PRIVACY_POLICY_URL).trim().ifEmpty { buildTimeValue(PRIVACY_POLICY_URL_META_DATA) }

    override val gifSearchKey: String get() = remoteConfig.getString(GIF_SEARCH_KEY).trim()

    override val isReadAloudOn: Boolean get() = valueOrNull(READ_ALOUD_ENABLED) { it.asBoolean() } ?: false

    override val toolsOff: String get() = remoteConfig.getString(TOOLS_OFF)

    private val packageInfo by lazy { context.packageManager.getPackageInfo(context.packageName, 0) }

    override val versionLabel: String get() = "${packageInfo.versionName.orEmpty()} (${packageInfo.longVersionCode})"

    override val versionCode: Long get() = VersionCodeCheck.pretended ?: packageInfo.longVersionCode

    override val minVersionCode: Long get() = valueOrNull(MIN_VERSION) { it.asLong() } ?: 0L

    override val storePageUrl: String get() = "https://play.google.com/store/apps/details?id=${context.packageName}"

    override val rewardedAdUnitId: String get() = buildTimeValue(REWARDED_AD_UNIT_META_DATA)

    override val interstitialAdUnitId: String get() = buildTimeValue(INTERSTITIAL_AD_UNIT_META_DATA)

    // A key with no fetched and no default value reads as false or 0, which would switch the ad off. setDefaultsAsync above makes that
    // case rare (a read before the defaults are applied), so this guard is mostly belt and braces: until the console has a value the in-app default stands.
    override val interstitialRules: InterstitialRules
        get() = InterstitialRules.of(
            enabled = valueOrNull(INTERSTITIAL_ENABLED) { it.asBoolean() } ?: InterstitialRules.Default.enabled,
            everyNthExport = valueOrNull(INTERSTITIAL_EVERY_N_EXPORTS) { it.asLong() } ?: 0L,
        )

    private fun <T> valueOrNull(key: String, read: (FirebaseRemoteConfigValue) -> T): T? {
        val value = remoteConfig.getValue(key)
        if (value.source == FirebaseRemoteConfig.VALUE_SOURCE_STATIC) return null
        // A console typo ("yes", "three") throws; the default stands then.
        return try {
            read(value)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    override val supabaseUrl: String get() = buildTimeValue(SUPABASE_URL_META_DATA)

    override val supabasePublishableKey: String get() = buildTimeValue(SUPABASE_PUBLISHABLE_KEY_META_DATA)

    override val googleWebClientId: String get() = buildTimeValue(GOOGLE_WEB_CLIENT_ID_META_DATA)

    private val buildTimeMediaBaseUrl: String get() = buildTimeValue(MEDIA_BASE_URL_META_DATA)

    // Read once: the manifest values are fixed for the build, and a PackageManager call per sound row would be a binder hop.
    private val manifestMetaData: Bundle? by lazy {
        val packageManager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(context.packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        }
        info.metaData
    }

    private fun buildTimeValue(metaDataName: String): String = manifestMetaData?.getString(metaDataName).orEmpty().trim()

    private companion object {
        const val MEDIA_BASE_URL = "media_base_url"
        const val PRIVACY_POLICY_URL = "privacy_policy_url"
        const val GIF_SEARCH_KEY = "gif_search_key"
        const val READ_ALOUD_ENABLED = "read_aloud_enabled"
        const val TOOLS_OFF = "tools_off"
        const val INTERSTITIAL_ENABLED = "interstitial_enabled"
        const val INTERSTITIAL_EVERY_N_EXPORTS = "interstitial_every_n_exports"
        const val MIN_VERSION = "min_version_android"
        const val FETCH_INTERVAL_S = 3_600L
        const val PRIVACY_POLICY_URL_META_DATA = "app.memix.privacy_policy_url"
        const val REWARDED_AD_UNIT_META_DATA = "app.memix.admob_rewarded_id"
        const val INTERSTITIAL_AD_UNIT_META_DATA = "app.memix.admob_interstitial_id"
        const val MEDIA_BASE_URL_META_DATA = "app.memix.media_base_url"
        const val GOOGLE_WEB_CLIENT_ID_META_DATA = "app.memix.google_web_client_id"
        const val SUPABASE_URL_META_DATA = "app.memix.supabase_url"
        const val SUPABASE_PUBLISHABLE_KEY_META_DATA = "app.memix.supabase_publishable_key"
    }
}

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        val error = task.exception
        when {
            // A cancelled task has no exception and throws when its result is read.
            task.isCanceled -> continuation.cancel()
            error == null -> continuation.resume(task.result)
            else -> continuation.resumeWithException(error)
        }
    }
}
