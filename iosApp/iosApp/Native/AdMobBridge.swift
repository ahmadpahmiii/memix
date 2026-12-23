import ComposeApp
import Foundation
import GoogleMobileAds
import UIKit

/// Google Mobile Ads. Kotlin's `IosAds` decides when to start the SDK (only after consent and the tracking answer) and when to load or show; this
/// class forwards. Loaded ads are handed to Kotlin as `NativeFullScreenAd` objects and shown once.
final class AdMobBridge: NSObject, NativeAds {
    func start(done: NativeCompletion) {
        // Teen at most, set before the first request (as on Android). The child-directed and under-age tags stay unspecified: nobody under 13 is
        // the audience and the consent layer carries the under-age answer.
        MobileAds.shared.requestConfiguration.maxAdContentRating = .teen
        MobileAds.shared.start { _ in
            done.finished(error: nil)
        }
    }

    func loadInterstitial(unitId: String, result: NativeAdLoadResult) {
        Task { @MainActor in
            do {
                let ad = try await InterstitialAd.load(with: unitId, request: Request())
                result.loaded(ad: InterstitialBox(ad))
            } catch {
                result.failed(code: Int32((error as NSError).code), message: error.localizedDescription)
            }
        }
    }

    func loadRewarded(unitId: String, result: NativeAdLoadResult) {
        Task { @MainActor in
            do {
                let ad = try await RewardedAd.load(with: unitId, request: Request())
                result.loaded(ad: RewardedBox(ad))
            } catch {
                result.failed(code: Int32((error as NSError).code), message: error.localizedDescription)
            }
        }
    }
}

/// One loaded interstitial. Holds the ad and is its delegate (the SDK keeps delegates weakly), and forwards the three moments Kotlin waits for.
private final class InterstitialBox: NSObject, NativeFullScreenAd, FullScreenContentDelegate {
    private let loadedAd: InterstitialAd
    private var events: NativeAdEvents?
    // The SDK holds its delegate weakly and Kotlin lets go of this object once present returns: the box keeps itself alive while its ad is on screen.
    private var keepAlive: AnyObject?

    init(_ ad: InterstitialAd) {
        self.loadedAd = ad
        super.init()
        ad.fullScreenContentDelegate = self
    }

    func present(events: NativeAdEvents) {
        self.events = events
        keepAlive = self
        // Kotlin calls this on the main thread; the SDK's present calls are main-actor isolated.
        MainActor.assumeIsolated {
            loadedAd.present(from: frontViewController())
        }
    }

    func adWillPresentFullScreenContent(_ ad: FullScreenPresentingAd) {
        events?.didAppear()
    }

    func ad(_ ad: FullScreenPresentingAd, didFailToPresentFullScreenContentWithError error: Error) {
        events?.failedToPresent(message: error.localizedDescription)
        events = nil
        keepAlive = nil
    }

    func adDidDismissFullScreenContent(_ ad: FullScreenPresentingAd) {
        events?.didDismiss()
        events = nil
        keepAlive = nil
    }
}

/// One loaded rewarded ad; the reward callback is forwarded as `rewardEarned`.
private final class RewardedBox: NSObject, NativeFullScreenAd, FullScreenContentDelegate {
    private let loadedAd: RewardedAd
    private var events: NativeAdEvents?
    // The SDK holds its delegate weakly and Kotlin lets go of this object once present returns: the box keeps itself alive while its ad is on screen.
    private var keepAlive: AnyObject?

    init(_ ad: RewardedAd) {
        self.loadedAd = ad
        super.init()
        ad.fullScreenContentDelegate = self
    }

    func present(events: NativeAdEvents) {
        self.events = events
        keepAlive = self
        MainActor.assumeIsolated {
            loadedAd.present(from: frontViewController()) {
                self.events?.rewardEarned()
            }
        }
    }

    func adWillPresentFullScreenContent(_ ad: FullScreenPresentingAd) {
        events?.didAppear()
    }

    func ad(_ ad: FullScreenPresentingAd, didFailToPresentFullScreenContentWithError error: Error) {
        events?.failedToPresent(message: error.localizedDescription)
        events = nil
        keepAlive = nil
    }

    func adDidDismissFullScreenContent(_ ad: FullScreenPresentingAd) {
        events?.didDismiss()
        events = nil
        keepAlive = nil
    }
}
