package app.memix.platform.services

import android.content.Context
import app.memix.core.domain.AppConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.Ads
import app.memix.core.domain.consent.RewardedOutcome
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [Ads] on Google Mobile Ads 25.5.0. The SDK's manifest provider only checks the app id; nothing starts, and no ad request
 * is made, until [initialize] runs, which the consent gate calls only once the SDK says ads may be requested.
 *
 * The interstitial (P5-03) and the rewarded ad (P5-02) are each one loaded ad at a time ([AdSlot]), touched on the main thread only
 * (the SDK's callbacks arrive there). The rewarded ad has no server-side verification: there is no server, and the reward is the
 * SDK's `OnUserEarnedRewardListener` callback alone. The person's consent choice reaches the ads by itself: the SDK reads the IAB TCF keys Google's form wrote (`IABTCF_TCString`,
 * `IABTCF_gdprApplies`, `IABTCF_PurposeConsents`, found in the 25.5.0 runtime), so the request carries no consent extras.
 */
internal class AndroidAds(
    private val context: Context,
    private val appConfig: AppConfig,
    private val logger: Logger,
    private val activities: CurrentActivity,
    private val ioDispatcher: CoroutineDispatcher,
    private val mainDispatcher: CoroutineDispatcher,
) : Ads {
    private val lock = Mutex()
    private var initialized = false

    // One slot for each kind of ad, touched on the main thread only.
    private val interstitials = AdSlot<InterstitialAd>("interstitial", logger)
    private val rewardeds = AdSlot<RewardedAd>("rewarded", logger)

    override suspend fun initialize() {
        lock.withLock {
            if (initialized) return
            // Google asks for a background thread: the first start reads files and spins up the SDK's own threads.
            // Teen at most (P6-05a F1), set before the first request. The child-directed and under-age tags stay unspecified: nobody under 13
            // is the audience and the consent layer already carries the under-age answer.
            MobileAds.setRequestConfiguration(RequestConfiguration.Builder().setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_T).build())
            withContext(ioDispatcher) {
                suspendCancellableCoroutine { continuation ->
                    logger.debug(TAG, "MobileAds.initialize (consent allows ad requests)")
                    MobileAds.initialize(context) { continuation.resume(Unit) }
                }
            }
            initialized = true
            logger.debug(TAG, "MobileAds ready")
        }
    }

    override suspend fun preloadInterstitial() {
        initialize()
        withContext(mainDispatcher) {
            val unitId = appConfig.interstitialAdUnitId
            if (unitId.isEmpty()) return@withContext logger.debug(TAG, "interstitial: no unit id in this build, not loading")
            val request = interstitials.beginLoad() ?: return@withContext
            InterstitialAd.load(context, unitId, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitials.onLoaded(request, ad)
                }

                override fun onAdFailedToLoad(error: LoadAdError) = interstitials.onFailed(request, error.code, error.message)
            })
        }
    }

    /**
     * True when the ad came up and was closed, or came up so late that it is handed over: the SDK cannot cancel a show, so an ad that did not
     * appear within [INTERSTITIAL_START_TIMEOUT] is counted as shown (it may still appear over the result; the person then closes it) rather
     * than left to appear unmarked. False only when it clearly did not show (nothing loaded, app away, the SDK said it failed).
     */
    override suspend fun showInterstitial(): Boolean = withContext(mainDispatcher) {
        if (!interstitials.hasReady()) {
            logger.debug(TAG, "interstitial: nothing loaded, skipping")
            return@withContext false
        }
        // Paused or stopped means the person left (a notification, the home button): the ad stays loaded for the next export.
        val activity = activities.resumedActivity
        if (activity == null) {
            logger.debug(TAG, "interstitial: app not in front, skipping")
            return@withContext false
        }
        val ad = interstitials.take() ?: return@withContext false
        val end = activities.runFullScreenAd(activity, "interstitial", logger, INTERSTITIAL_START_TIMEOUT, { ad.fullScreenContentCallback = it }, { ad.show(activity) })
        end != AdShowEnd.FailedToShow
    }

    override suspend fun preloadRewarded() {
        initialize()
        withContext(mainDispatcher) { startRewardedLoad() }
    }

    override suspend fun awaitRewardedAd(loadWait: Duration): Boolean {
        initialize()
        return withContext(mainDispatcher) {
            startRewardedLoad()
            val answer = rewardeds.awaitAnswer(loadWait)
            if (answer !is AdSlot.State.Ready) logger.debug(TAG, "rewarded: no ad within $loadWait (${answer::class.simpleName})")
            answer is AdSlot.State.Ready
        }
    }

    /**
     * [RewardedOutcome.Earned] only when the SDK's reward listener ran before the close; an ad that did not come up within
     * [REWARDED_START_TIMEOUT] counts as [RewardedOutcome.NoFill] for the row, but its reward listener stays attached to the ad, so a person who
     * then watches it to the end still earns the reward through [onRewardEarned].
     */
    override suspend fun showRewarded(onRewardEarned: () -> Unit): RewardedOutcome = withContext(mainDispatcher) {
        // Paused or stopped means the person left: the ad stays loaded for the next tap.
        val activity = activities.resumedActivity
        if (activity == null) {
            logger.debug(TAG, "rewarded: app not in front, skipping")
            return@withContext RewardedOutcome.NoFill
        }
        val ad = rewardeds.take() ?: return@withContext RewardedOutcome.NoFill
        var earned = false
        val end = activities.runFullScreenAd(
            activity, "rewarded", logger, REWARDED_START_TIMEOUT,
            { ad.fullScreenContentCallback = it },
            { ad.show(activity) { earned = true; onRewardEarned() } },
        )
        logger.debug(TAG, "rewarded: $end, ${if (earned) "reward earned" else "no reward"}")
        when {
            earned -> RewardedOutcome.Earned
            end == AdShowEnd.Closed || end == AdShowEnd.NeverClosed -> RewardedOutcome.ClosedEarly
            else -> RewardedOutcome.NoFill
        }
    }

    // Asks for a rewarded ad unless one is loaded or on its way. Main thread.
    private fun startRewardedLoad() {
        val unitId = appConfig.rewardedAdUnitId
        if (unitId.isEmpty()) return logger.debug(TAG, "rewarded: no unit id in this build, not loading")
        val request = rewardeds.beginLoad() ?: return
        RewardedAd.load(context, unitId, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) {
                rewardeds.onLoaded(request, ad)
            }

            override fun onAdFailedToLoad(error: LoadAdError) = rewardeds.onFailed(request, error.code, error.message)
        })
    }

    private companion object {
        const val TAG = "MemixAds"
        val INTERSTITIAL_START_TIMEOUT = 2.seconds
        val REWARDED_START_TIMEOUT = 5.seconds
    }
}
