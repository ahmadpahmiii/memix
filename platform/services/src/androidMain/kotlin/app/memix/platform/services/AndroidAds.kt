package app.memix.platform.services

import android.content.Context
import android.os.SystemClock
import app.memix.core.domain.AppConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.Ads
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [Ads] on Google Mobile Ads 25.5.0. The SDK's manifest provider only checks the app id; nothing starts, and no ad request
 * is made, until [initialize] runs, which the consent gate calls only once the SDK says ads may be requested.
 *
 * The interstitial (P5-03) is one loaded ad at a time, touched on the main thread only (the SDK's callbacks arrive there). The
 * person's consent choice reaches the ads by itself: the SDK reads the IAB TCF keys Google's form wrote (`IABTCF_TCString`,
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

    // Main thread only.
    private var loaded: LoadedInterstitial? = null
    private var loadingSinceMs: Long? = null

    override suspend fun initialize() {
        lock.withLock {
            if (initialized) return
            // Google asks for a background thread: the first start reads files and spins up the SDK's own threads.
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
            dropExpiredInterstitial()
            val unitId = appConfig.interstitialAdUnitId
            if (unitId.isEmpty()) return@withContext logger.debug(TAG, "interstitial: no unit id in this build, not loading")
            if (loaded != null || isLoading()) return@withContext
            loadingSinceMs = SystemClock.elapsedRealtime()
            logger.debug(TAG, "interstitial: loading")
            InterstitialAd.load(context, unitId, AdRequest.Builder().build(), loadCallback())
        }
    }

    override suspend fun showInterstitial(): Boolean = withContext(mainDispatcher) {
        dropExpiredInterstitial()
        val ready = loaded
        if (ready == null) {
            logger.debug(TAG, "interstitial: nothing loaded, skipping")
            return@withContext false
        }
        // Paused or stopped means the person left (a notification, the home button): the ad stays loaded for the next export.
        val activity = activities.resumedActivity
        if (activity == null) {
            logger.debug(TAG, "interstitial: app not in front, skipping")
            return@withContext false
        }
        loaded = null
        val appeared = CompletableDeferred<Boolean>()
        val closed = CompletableDeferred<Unit>()
        ready.ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                appeared.complete(true)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                logger.debug(TAG, "interstitial: failed to show (${error.code}) ${error.message}")
                appeared.complete(false)
                closed.complete(Unit)
            }

            override fun onAdDismissedFullScreenContent() {
                closed.complete(Unit)
            }
        }
        try {
            ready.ad.show(activity)
            // The screen waits only for the ad to come up; once it is up, the person decides how long it stays.
            val shown = withTimeoutOrNull(SHOW_START_TIMEOUT) { appeared.await() } ?: false
            if (shown) closed.await() else logger.debug(TAG, "interstitial: did not come up in $SHOW_START_TIMEOUT, going on")
            shown
        } finally {
            // Drops the ad's hold on this code, and with it the activity the ad was shown over.
            ready.ad.fullScreenContentCallback = null
        }
    }

    private fun loadCallback() = object : InterstitialAdLoadCallback() {
        override fun onAdLoaded(ad: InterstitialAd) {
            loadingSinceMs = null
            loaded = LoadedInterstitial(ad, SystemClock.elapsedRealtime())
            logger.debug(TAG, "interstitial: loaded")
        }

        override fun onAdFailedToLoad(error: LoadAdError) {
            loadingSinceMs = null
            logger.debug(TAG, "interstitial: failed to load (${error.code}) ${error.message}")
        }
    }

    // A request the SDK never answers must not stop every later one.
    private fun isLoading(): Boolean {
        val since = loadingSinceMs ?: return false
        return SystemClock.elapsedRealtime() - since < LOAD_GIVE_UP.inWholeMilliseconds
    }

    // Google: a loaded interstitial expires after an hour. Dropped a little earlier, so a stale one is never the one the person sees fail.
    private fun dropExpiredInterstitial() {
        val ready = loaded ?: return
        if (SystemClock.elapsedRealtime() - ready.loadedAtMs < AD_LIFETIME.inWholeMilliseconds) return
        logger.debug(TAG, "interstitial: loaded ad is too old, dropped")
        loaded = null
    }

    private class LoadedInterstitial(val ad: InterstitialAd, val loadedAtMs: Long)

    private companion object {
        const val TAG = "MemixAds"
        val SHOW_START_TIMEOUT = 2.seconds
        val LOAD_GIVE_UP = 1.minutes
        val AD_LIFETIME = 55.minutes
    }
}
