import ComposeApp
import FirebaseCore
import Foundation

/// Hands the Swift-only SDKs (Firebase, Google Mobile Ads, Google's User Messaging Platform, Apple's Translation) to Kotlin (P7-08a2, L-63).
///
/// Kotlin cannot call Swift packages, so each SDK is wrapped by a small class in this folder that implements an interface declared in
/// `platform/services/src/iosMain/.../IosNativeBridges.kt`. The classes only forward to the SDK: every rule (consent order, ad limits, analytics
/// consent, Remote Config defaults) lives in Kotlin. Call `install()` once, before Koin starts.
///
/// A slot is left empty when its SDK has no config in this build, and Kotlin then does nothing for it, so the app still runs:
/// - Firebase needs `GoogleService-Info.plist` in the app bundle (a gitignored file: docs/CREDENTIALS.md). Without it Firebase is not configured and
///   Analytics, Crashlytics and Remote Config stay off (calling them unconfigured would crash).
/// - Ads need `GADApplicationIdentifier` in Info.plist (a build setting from the local xcconfig; Debug builds always carry Google's test id).
enum NativeServices {
    static func install() {
        let services = IosNativeServices.shared
        services.translation = SystemTranslationBridge()

        if Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil {
            FirebaseApp.configure()
            services.analytics = FirebaseAnalyticsBridge()
            services.crashReporter = CrashlyticsBridge()
            services.remoteConfig = RemoteConfigBridge()
        }

        let adMobAppId = Bundle.main.object(forInfoDictionaryKey: "GADApplicationIdentifier") as? String
        if let adMobAppId, !adMobAppId.isEmpty {
            services.consent = UmpConsentBridge()
            services.ads = AdMobBridge()
        }
    }
}
