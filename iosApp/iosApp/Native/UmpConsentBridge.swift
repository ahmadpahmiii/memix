import ComposeApp
import Foundation
import UIKit
import UserMessagingPlatform

/// Google's User Messaging Platform (the consent form). Forwards each call from Kotlin's `ConsentGate` and reports how it ended; when to ask is
/// decided in Kotlin. Kotlin calls every method on the main thread. The IAB TCF and GPP answers the form writes to `UserDefaults` are read by
/// Kotlin, not passed through here.
///
/// Debug builds only (launch arguments, so a hand check needs no code change):
/// - `-memix.consentDebugGeography eea` makes UMP behave as if the phone were in the EEA.
/// - `-memix.consentReset YES` clears the saved answer before the first check, so the form can be seen again.
final class UmpConsentBridge: NSObject, NativeConsent {
    // The debug reset clears the saved answer once per launch, not before every later check.
    private static var didResetThisLaunch = false

    private var loadedForm: ConsentForm?

    func snapshot() -> NativeConsentSnapshot {
        let information = ConsentInformation.shared
        let status: NativeConsentStatus
        switch information.consentStatus {
        case .required: status = .required
        case .notRequired: status = .notRequired
        case .obtained: status = .obtained
        default: status = .unknown
        }
        let privacyOptions: NativePrivacyOptions
        switch information.privacyOptionsRequirementStatus {
        case .required: privacyOptions = .required
        case .notRequired: privacyOptions = .notRequired
        default: privacyOptions = .unknown
        }
        return NativeConsentSnapshot(status: status, canRequestAds: information.canRequestAds, privacyOptions: privacyOptions)
    }

    func requestInfoUpdate(done: NativeCompletion) {
        let parameters = RequestParameters()
        #if DEBUG
        let launch = UserDefaults.standard
        if launch.bool(forKey: "memix.consentReset"), !Self.didResetThisLaunch {
            Self.didResetThisLaunch = true
            ConsentInformation.shared.reset()
        }
        if launch.string(forKey: "memix.consentDebugGeography") == "eea" {
            let debugSettings = DebugSettings()
            debugSettings.geography = .EEA
            parameters.debugSettings = debugSettings
        }
        #endif
        // Under-age consent stays at its default (not tagged): Memix has no accounts and no age; Google's age setting covers the rest in AdMob.
        ConsentInformation.shared.requestConsentInfoUpdate(with: parameters) { error in
            done.finished(error: error.map(nativeError(from:)))
        }
    }

    func loadForm(done: NativeCompletion) {
        loadedForm = nil
        ConsentForm.load { [weak self] form, error in
            guard let form else {
                return done.finished(error: error.map(nativeError(from:)) ?? NativeError(offline: false, message: "UMP returned no form"))
            }
            self?.loadedForm = form
            done.finished(error: nil)
        }
    }

    func presentLoadedForm(from: UIViewController?, done: NativeCompletion) {
        guard let form = loadedForm else {
            return done.finished(error: NativeError(offline: false, message: "No consent form is loaded"))
        }
        loadedForm = nil // a form is shown once; a retry loads a new one
        Task { @MainActor in
            form.present(from: from ?? frontViewController()) { error in
                done.finished(error: error.map(nativeError(from:)))
            }
        }
    }

    func presentIfRequired(from: UIViewController?, done: NativeCompletion) {
        Task { @MainActor in
            do {
                try await ConsentForm.loadAndPresentIfRequired(from: from)
                done.finished(error: nil)
            } catch {
                done.finished(error: nativeError(from: error))
            }
        }
    }

    func presentPrivacyOptions(from: UIViewController?, done: NativeCompletion) {
        Task { @MainActor in
            do {
                try await ConsentForm.presentPrivacyOptionsForm(from: from)
                done.finished(error: nil)
            } catch {
                done.finished(error: nativeError(from: error))
            }
        }
    }
}
