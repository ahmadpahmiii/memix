package app.memix.platform.services

import android.app.Activity
import app.memix.core.domain.Logger
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.FullScreenContentCallback
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How a full-screen ad's time on screen ended (P5-02, P5-03). */
internal enum class AdShowEnd {
    /** The SDK said it could not show the ad. */
    FailedToShow,

    /** It came up and the person closed it. */
    Closed,

    /** It did not come up within the start timeout. The SDK cannot cancel a show, so it may still appear late. */
    NeverCameUp,

    /** It came up and no close arrived within [MAX_AD_WAIT]. */
    NeverClosed,
}

private val MAX_AD_WAIT = 10.minutes

/**
 * Runs one full-screen ad over [activity] and waits for how it ends: the part the interstitial and the rewarded ad share.
 * [install] gives the ad the callback (null removes it again), [show] starts it. The wait for the ad to come up is [startTimeout];
 * once it is up, the person decides how long it stays (within a safety limit). Our own screen coming back to the front also ends
 * the wait, in case the dismissal callback never arrives. The callback is removed at the end, which drops the ad's hold on this
 * code and with it the activity it was shown over.
 */
internal suspend fun CurrentActivity.runFullScreenAd(
    activity: Activity,
    kind: String,
    logger: Logger,
    startTimeout: Duration,
    install: (FullScreenContentCallback?) -> Unit,
    show: () -> Unit,
): AdShowEnd {
    val appeared = CompletableDeferred<Boolean>()
    val closed = CompletableDeferred<Unit>()
    install(object : FullScreenContentCallback() {
        override fun onAdShowedFullScreenContent() {
            appeared.complete(true)
        }

        override fun onAdFailedToShowFullScreenContent(error: AdError) {
            logger.debug(AD_TAG, "$kind: failed to show (${error.code}) ${error.message}")
            appeared.complete(false)
            closed.complete(Unit)
        }

        override fun onAdDismissedFullScreenContent() {
            closed.complete(Unit)
        }
    })
    try {
        return coroutineScope {
            val comesBack = launch(start = CoroutineStart.UNDISPATCHED) {
                resumes.first { it.javaClass == activity.javaClass }
                closed.complete(Unit)
            }
            show()
            val end = when (withTimeoutOrNull(startTimeout) { appeared.await() }) {
                null -> {
                    logger.debug(AD_TAG, "$kind: did not come up in $startTimeout")
                    AdShowEnd.NeverCameUp
                }
                false -> AdShowEnd.FailedToShow
                true -> if (withTimeoutOrNull(MAX_AD_WAIT) { closed.await() } == null) {
                    logger.debug(AD_TAG, "$kind: never reported closed, going on")
                    AdShowEnd.NeverClosed
                } else {
                    AdShowEnd.Closed
                }
            }
            comesBack.cancel()
            end
        }
    } finally {
        install(null)
    }
}

private const val AD_TAG = "MemixAds"
