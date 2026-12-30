package app.memix.platform.services

import platform.UIKit.UIViewController

/*
 * The seam between Kotlin and the three Swift packages the iOS app uses (P7-08a2): Firebase, Google Mobile Ads and Google's User Messaging
 * Platform. Those SDKs ship only as Swift packages, which Kotlin/Native cannot call, and neither can it call Apple's Translation framework (L-63), so the app target (iosApp/iosApp/Native) implements
 * these small interfaces and hands the objects over in [IosNativeServices] before Koin starts.
 *
 * Every interface here is plain data and callbacks, with no feature logic: the Kotlin classes next to this file (IosAnalytics, IosAdsConsent,
 * IosAds, ...) own the rules and the Swift side only forwards to the SDK. The framework exports this module, so Swift sees these types.
 * Callbacks use small named interfaces rather than Kotlin lambdas because a Kotlin lambda reaches Swift returning `KotlinUnit`.
 *
 * Any slot left null (a build without `GoogleService-Info.plist`, or CI) makes the matching service do
 * nothing, so the app always runs.
 */

/** An SDK failure told to Kotlin. [offline] is true for "no internet", which the About sheet words differently. */
class NativeError(val offline: Boolean, val message: String)

/** How a Swift call that has no result ended: [error] is null on success. Called exactly once, on any thread. */
interface NativeCompletion {
    fun finished(error: NativeError?)
}

/** What the Swift SDK holds, handed to Kotlin by [IosNativeServices]. Set once at launch, before [app.memix.platform.services.platformServicesModule] builds anything. */
object IosNativeServices {
    var analytics: NativeAnalytics? = null
    var crashReporter: NativeCrashReporter? = null
    var remoteConfig: NativeRemoteConfig? = null
    var consent: NativeConsent? = null
    var ads: NativeAds? = null
    var translation: NativeTranslation? = null
}

/** Firebase Analytics. Events carry no personal data; names and values are within Firebase's limits already (checked in Kotlin). */
interface NativeAnalytics {
    fun log(name: String, params: Map<String, String>)

    /** Grants or denies `analytics_storage` and switches collection, as one decision (on: consent first; off: collection first). */
    fun setCollectionEnabled(enabled: Boolean)
}

/** Firebase Crashlytics: breadcrumbs and non-fatal reports. Fatal crashes it catches by itself. */
interface NativeCrashReporter {
    fun log(message: String)

    fun recordNonFatal(message: String, stackTrace: String)
}

/** Firebase Remote Config. Values travel as strings; Kotlin parses them. */
interface NativeRemoteConfig {
    /** In-app defaults, applied before the first read. */
    fun setDefaults(defaults: Map<String, String>)

    fun fetchAndActivate(done: NativeCompletion)

    /** The value of [key] from the last activation, else the in-app default; null when the key has neither. */
    fun value(key: String): String?
}

/** UMP's consent status, as Google names it. Upper snake case on purpose: Kotlin/Native exports it to Swift as `.notRequired`, while a CamelCase entry such as `NotRequired` is not found by that name. */
enum class NativeConsentStatus { UNKNOWN, REQUIRED, NOT_REQUIRED, OBTAINED }

/** Whether UMP wants a "Privacy choices" entry in the app. */
enum class NativePrivacyOptions { UNKNOWN, NOT_REQUIRED, REQUIRED }

class NativeConsentSnapshot(val status: NativeConsentStatus, val canRequestAds: Boolean, val privacyOptions: NativePrivacyOptions)

/**
 * Google's User Messaging Platform. Every call runs on the main thread inside Swift and ends with [NativeCompletion.finished] once. The IAB TCF
 * and GPP keys the form writes are read by Kotlin from `UserDefaults`, so Swift passes no consent strings.
 */
interface NativeConsent {
    fun snapshot(): NativeConsentSnapshot

    fun requestInfoUpdate(done: NativeCompletion)

    /** Loads the form and keeps it inside Swift for [presentLoadedForm]; nothing is shown. */
    fun loadForm(done: NativeCompletion)

    /** Shows the form kept by [loadForm] over [from] (the front-most controller); [done] runs when it is closed. */
    fun presentLoadedForm(from: UIViewController?, done: NativeCompletion)

    /** Loads and shows the form when one is required, for the About sheet. */
    fun presentIfRequired(from: UIViewController?, done: NativeCompletion)

    fun presentPrivacyOptions(from: UIViewController?, done: NativeCompletion)
}

/** The answer to a request for an ad: [loaded] hands over the ad (kept by Kotlin until shown), [failed] says why not. */
interface NativeAdLoadResult {
    fun loaded(ad: NativeFullScreenAd)

    fun failed(code: Int, message: String)
}

/** One loaded interstitial or rewarded ad. Shown once. */
interface NativeFullScreenAd {
    /** Shows the ad over the front-most screen and reports to [events]. [NativeAdEvents.rewardEarned] fires only for a rewarded ad. */
    fun present(events: NativeAdEvents)
}

interface NativeAdEvents {
    fun didAppear()

    fun failedToPresent(message: String)

    fun didDismiss()

    fun rewardEarned()
}

/** Google Mobile Ads. Starting it is the first thing Kotlin asks, and only after consent and the tracking answer allow ads. */
interface NativeAds {
    /** Starts the SDK (teen content rating set first). [done] runs when it has initialised. */
    fun start(done: NativeCompletion)

    fun loadInterstitial(unitId: String, result: NativeAdLoadResult)

    fun loadRewarded(unitId: String, result: NativeAdLoadResult)
}

interface NativeLanguages {
    fun found(tags: List<String>)
}

/** How a translation ended: [texts], or [error], or neither when the user closed the system's sheet. Called exactly once, on any thread. */
interface NativeTranslated {
    fun finished(texts: List<String>?, error: NativeError?)
}

/** Apple's Translation framework (iOS 18). Every call is made on the main thread. */
interface NativeTranslation {
    /** The languages the system translates (BCP 47); none before iOS 18. */
    fun languages(result: NativeLanguages)

    /** Translates [texts] over the front-most controller [over], where the system asks first when a language has to be downloaded. */
    fun translate(texts: List<String>, from: String, to: String, over: UIViewController?, result: NativeTranslated)

    /** Ends what [translate] started and takes its view away. */
    fun stop()
}
