import ComposeApp
import FirebaseAnalytics
import FirebaseCrashlytics
import FirebaseRemoteConfig
import Foundation

/// Firebase Analytics. Collection starts off and every consent type is denied by Info.plist (`FIREBASE_ANALYTICS_COLLECTION_ENABLED`,
/// `GOOGLE_ANALYTICS_DEFAULT_ALLOW_*`), so nothing is collected until Kotlin's consent gate decides. The project links `FirebaseAnalyticsCore`: the
/// same `FirebaseAnalytics` module with the measurement library that has no advertising-identifier support (the plain `FirebaseAnalytics` product
/// adds `GoogleAppMeasurementIdentitySupport`), so analytics never reads the advertising identifier.
final class FirebaseAnalyticsBridge: NSObject, NativeAnalytics {
    func log(name: String, params: [String: String]) {
        Analytics.logEvent(name, parameters: params)
    }

    /// One decision: turning on grants consent first and then collects; turning off stops collecting first and then denies consent, so no event
    /// can fall between the two calls.
    func setCollectionEnabled(enabled: Bool) {
        let consent: [ConsentType: ConsentStatus] = [.analyticsStorage: enabled ? .granted : .denied]
        if enabled {
            Analytics.setConsent(consent)
            Analytics.setAnalyticsCollectionEnabled(true)
        } else {
            Analytics.setAnalyticsCollectionEnabled(false)
            Analytics.setConsent(consent)
        }
    }
}

/// Crashlytics: breadcrumbs and non-fatal reports. Fatal crashes are caught by the SDK itself. It stays on whatever the analytics consent says,
/// exactly as on Android (the "Share usage statistics" switch covers analytics only).
final class CrashlyticsBridge: NSObject, NativeCrashReporter {
    func log(message: String) {
        Crashlytics.crashlytics().log(message)
    }

    func recordNonFatal(message: String, stackTrace: String) {
        let error = NSError(
            domain: "app.memix.nonfatal",
            code: 1,
            userInfo: [NSLocalizedDescriptionKey: message, "kotlinStackTrace": stackTrace]
        )
        Crashlytics.crashlytics().record(error: error)
    }
}

/// Remote Config. Values travel as strings; Kotlin parses them and decides what a missing value means.
final class RemoteConfigBridge: NSObject, NativeRemoteConfig {
    private let config = RemoteConfig.remoteConfig()

    func setDefaults(defaults: [String: String]) {
        config.setDefaults(defaults.mapValues { NSString(string: $0) as NSObject })
    }

    func fetchAndActivate(done: NativeCompletion) {
        config.fetchAndActivate { _, error in
            done.finished(error: error.map(nativeError(from:)))
        }
    }

    /// The fetched value, else the in-app default; nil only for a key that has neither.
    func value(key: String) -> String? {
        let value = config.configValue(forKey: key)
        return value.source == .static ? nil : value.stringValue
    }
}
