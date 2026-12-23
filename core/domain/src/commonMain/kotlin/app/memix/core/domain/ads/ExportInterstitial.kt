package app.memix.core.domain.ads

import app.memix.core.domain.AppConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.Ads
import app.memix.core.domain.consent.AdsConsent
import app.memix.core.domain.video.ExportPreferences
import kotlin.coroutines.cancellation.CancellationException

/**
 * The interstitial after an export (P5-03): decides with [isInterstitialDue], asks the ad SDK for the ad only while consent
 * allows ad requests, and remembers which export it showed after. One per process.
 *
 * Two moments, never an editor and never during an export:
 * - [prepareForNextExport], on the tabs and on a result screen: loads the ad only when the next finished export would be due, so a
 *   phone that is not about to see an ad never holds one.
 * - [showAfterExport], at the result screen's one place between Exporting and Exported.
 */
class ExportInterstitial(
    private val appConfig: AppConfig,
    private val exports: ExportPreferences,
    private val history: InterstitialHistory,
    private val consent: AdsConsent,
    private val ads: Ads,
    private val logger: Logger,
) {
    /**
     * Starts loading an ad when the next export would show one. Waits at most for the ad SDK to start, never for the ad itself.
     * An ad-layer failure is logged and swallowed: a missing ad must never break the screen that asked.
     */
    suspend fun prepareForNextExport() {
        try {
            if (!consent.state.value.canRequestAds) return
            val nextExport = exports.finishedExportCount() + 1
            if (!isInterstitialDue(nextExport, history.lastShownAtExport(), appConfig.interstitialRules)) return
            // No lock with the show below: starting the ad SDK can take seconds, and a result screen must never wait behind it. The ads layer
            // ignores a second request while one is loaded or on its way.
            ads.preloadInterstitial()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "interstitial: preload failed", e)
        }
    }

    /**
     * Shows the interstitial now if this export (already counted) is due and an ad is ready, and returns when the person has
     * closed it. False at once, without waiting, when nothing is due, consent does not allow ads, no ad is loaded, or the app is not
     * in front: the screen just goes on, and the export stays "due" for the next one. Never throws except for cancellation.
     *
     * The export is marked as "ad shown" before the ad goes up, so a process death or a cancelled screen during the ad cannot make the
     * next export due at once; the mark goes back when the ad did not show.
     */
    suspend fun showAfterExport(): Boolean {
        var previous: Int? = null
        try {
            val finished = exports.finishedExportCount()
            val rules = appConfig.interstitialRules
            val lastShown = history.lastShownAtExport()
            if (!isInterstitialDue(finished, lastShown, rules)) {
                logger.debug(TAG, "interstitial: not due (export $finished, last shown at $lastShown, every ${rules.everyNthExport}, enabled ${rules.enabled})")
                return false
            }
            if (!consent.state.value.canRequestAds) return false
            history.markShownAt(finished)
            previous = lastShown
            val shown = ads.showInterstitial()
            logger.debug(TAG, "interstitial: due at export $finished, ${if (shown) "shown" else "skipped (no ad ready or app not in front)"}")
            if (!shown) history.markShownAt(lastShown)
            return shown
        } catch (e: CancellationException) {
            // The ad may be up: the mark stays.
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "interstitial: show failed", e)
            previous?.let { runCatching { history.markShownAt(it) } }
            return false
        }
    }

    private companion object {
        const val TAG = "MemixAds"
    }
}
