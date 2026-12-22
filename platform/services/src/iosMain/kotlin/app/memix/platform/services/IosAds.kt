package app.memix.platform.services

import app.memix.core.domain.AppConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.Ads
import app.memix.core.domain.consent.RewardedOutcome
import app.memix.core.domain.consent.TrackingPermission
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState

/**
 * [Ads] on Google Mobile Ads for iOS, through the Swift bridge ([NativeAds]). Same rules as Android's `AndroidAds`: nothing starts and no ad
 * request is made until [initialize] runs, which the consent gate calls only once consent allows ad requests, and on iOS only after the person
 * has answered the tracking prompt too (spec P7 section 3, step 5). Until then every ad call does nothing (no ad, no wait), so a first-run
 * export never waits for a dialog. The interstitial and the rewarded ad are one loaded ad at a time ([AdSlot]), touched on the main thread only.
 *
 * Debug builds always carry Google's test unit ids (Info.plist from the project's Debug settings), so a development phone never touches the real
 * units. The consent choice reaches the ads by itself: the SDK reads the IAB TCF keys the form wrote, so the request carries no consent extras.
 * Without a bridge (no ad SDK in this build) every call does nothing and no ad ever shows.
 */
internal class IosAds(
    private val bridge: NativeAds?,
    private val appConfig: AppConfig,
    private val tracking: TrackingPermission,
    private val logger: Logger,
) : Ads {
    private val startLock = Mutex()
    private val started = MutableStateFlow(false)

    // One slot for each kind of ad, touched on the main thread only.
    private val interstitials = AdSlot<NativeFullScreenAd>("interstitial", logger)
    private val rewardeds = AdSlot<NativeFullScreenAd>("rewarded", logger)

    override suspend fun initialize() {
        val native = bridge ?: return
        if (started.value) return
        startLock.withLock {
            if (started.value) return
            // No ad request before the tracking prompt has an answer; a person who has not been asked yet is waited for, not skipped.
            tracking.isDecided.first { it }
            withContext(Dispatchers.Main) {
                logger.debug(TAG, "MobileAds.start (consent allows ad requests)")
                suspendCancellableCoroutine { continuation ->
                    native.start(object : NativeCompletion {
                        override fun finished(error: NativeError?) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    })
                }
            }
            started.value = true
            logger.debug(TAG, "MobileAds ready")
        }
    }

    override suspend fun preloadInterstitial() {
        if (!isReadyToAsk()) return
        withContext(Dispatchers.Main) { startLoad(interstitials, appConfig.interstitialAdUnitId, "interstitial") { id, result -> loadInterstitial(id, result) } }
    }

    /**
     * True when the ad came up and was closed, or came up so late that it is handed over (the SDK cannot cancel a show: it is counted as shown
     * rather than left to appear unmarked). False only when it clearly did not show: nothing loaded, app away, the SDK said it failed.
     */
    override suspend fun showInterstitial(): Boolean = withContext(Dispatchers.Main) {
        if (!interstitials.hasReady()) {
            logger.debug(TAG, "interstitial: nothing loaded, skipping")
            return@withContext false
        }
        if (!isAppActive()) {
            logger.debug(TAG, "interstitial: app not in front, skipping")
            return@withContext false
        }
        val ad = interstitials.take() ?: return@withContext false
        present(ad, "interstitial", INTERSTITIAL_START_TIMEOUT).end != AdShowEnd.FailedToShow
    }

    override suspend fun preloadRewarded() {
        if (!isReadyToAsk()) return
        withContext(Dispatchers.Main) { startRewardedLoad() }
    }

    override suspend fun awaitRewardedAd(loadWait: Duration): Boolean {
        if (!isReadyToAsk()) return false
        return withContext(Dispatchers.Main) {
            startRewardedLoad()
            val answer = rewardeds.awaitAnswer(loadWait)
            if (answer !is AdSlot.State.Ready) logger.debug(TAG, "rewarded: no ad within $loadWait (${answer::class.simpleName})")
            answer is AdSlot.State.Ready
        }
    }

    /**
     * [RewardedOutcome.Earned] only when the SDK granted the reward before the close; an ad that did not come up within [REWARDED_START_TIMEOUT]
     * counts as [RewardedOutcome.NoFill] for the row, but its reward callback stays attached, so a person who then watches it to the end still
     * earns the reward through [onRewardEarned].
     */
    override suspend fun showRewarded(onRewardEarned: () -> Unit): RewardedOutcome = withContext(Dispatchers.Main) {
        if (!isAppActive()) {
            logger.debug(TAG, "rewarded: app not in front, skipping")
            return@withContext RewardedOutcome.NoFill
        }
        val ad = rewardeds.take() ?: return@withContext RewardedOutcome.NoFill
        val shown = present(ad, "rewarded", REWARDED_START_TIMEOUT, onRewardEarned)
        logger.debug(TAG, "rewarded: ${shown.end}, ${if (shown.earned) "reward earned" else "no reward"}")
        when {
            shown.earned -> RewardedOutcome.Earned
            shown.end == AdShowEnd.Closed || shown.end == AdShowEnd.NeverClosed -> RewardedOutcome.ClosedEarly
            else -> RewardedOutcome.NoFill
        }
    }

    // True once the SDK is running. Before that: starts it when the tracking answer is in; otherwise there is nothing to ask yet and the call is skipped.
    private suspend fun isReadyToAsk(): Boolean {
        if (bridge == null) return false
        if (started.value) return true
        if (!tracking.isDecided.value) {
            logger.debug(TAG, "ads wait for the tracking answer, skipping")
            return false
        }
        initialize()
        return started.value
    }

    // Inactive or in the background means the person left: the ad stays loaded for the next try (as on Android). Main thread.
    private fun isAppActive(): Boolean = UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive

    private fun startRewardedLoad() =
        startLoad(rewardeds, appConfig.rewardedAdUnitId, "rewarded") { id, result -> loadRewarded(id, result) }

    // Asks for an ad unless one is loaded or on its way. Main thread.
    private fun startLoad(slot: AdSlot<NativeFullScreenAd>, unitId: String, kind: String, load: NativeAds.(String, NativeAdLoadResult) -> Unit) {
        val native = bridge ?: return
        if (unitId.isEmpty()) return logger.debug(TAG, "$kind: no unit id in this build, not loading")
        val request = slot.beginLoad() ?: return
        native.load(
            unitId,
            object : NativeAdLoadResult {
                override fun loaded(ad: NativeFullScreenAd) {
                    slot.onLoaded(request, ad)
                }

                override fun failed(code: Int, message: String) = slot.onFailed(request, code, message)
            },
        )
    }

    private class Shown(val end: AdShowEnd, val earned: Boolean)

    // Runs one full-screen ad and waits for how it ends: [startTimeout] for it to come up, then as long as the person keeps it open (within a safety limit).
    private suspend fun present(ad: NativeFullScreenAd, kind: String, startTimeout: Duration, onRewardEarned: () -> Unit = {}): Shown {
        val appeared = CompletableDeferred<Boolean>()
        val closed = CompletableDeferred<Unit>()
        var earned = false
        ad.present(
            object : NativeAdEvents {
                override fun didAppear() {
                    appeared.complete(true)
                }

                override fun failedToPresent(message: String) {
                    logger.debug(TAG, "$kind: failed to show: $message")
                    appeared.complete(false)
                    closed.complete(Unit)
                }

                override fun didDismiss() {
                    closed.complete(Unit)
                }

                override fun rewardEarned() {
                    earned = true
                    onRewardEarned()
                }
            },
        )
        val end = when (withTimeoutOrNull(startTimeout) { appeared.await() }) {
            null -> {
                logger.debug(TAG, "$kind: did not come up in $startTimeout")
                AdShowEnd.NeverCameUp
            }
            false -> AdShowEnd.FailedToShow
            true -> if (withTimeoutOrNull(MAX_AD_WAIT) { closed.await() } == null) {
                logger.debug(TAG, "$kind: never reported closed, going on")
                AdShowEnd.NeverClosed
            } else {
                AdShowEnd.Closed
            }
        }
        return Shown(end, earned)
    }

    private companion object {
        const val TAG = "MemixAds"
        val INTERSTITIAL_START_TIMEOUT = 2.seconds
        val REWARDED_START_TIMEOUT = 5.seconds
    }
}
