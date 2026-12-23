package app.memix.core.domain.ads

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.AdsConsent
import app.memix.core.domain.consent.ConsentGate
import app.memix.core.domain.consent.RewardedOutcome
import app.memix.core.domain.consent.Ads
import app.memix.core.domain.photo.ExportPhotoUseCase
import app.memix.core.domain.photo.PhotoExportState
import app.memix.core.domain.sound.NetworkStatus
import app.memix.core.domain.video.ExportJobState
import app.memix.core.domain.video.ExportVideoUseCase
import app.memix.core.model.ads.WatermarkAdState
import app.memix.core.model.project.ProjectType
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The rewarded ad behind the Export sheets' "Remove" (P5-02): preloads when a sheet opens, shows on the person's tap, and holds
 * the reward in [WatermarkReward] until one export uses it. One per process, in the app's scope, so the ad outlives a rotation
 * and a reward earned just as the screen is rebuilt is never lost. Both editors read [state]; only one sheet is open at a time.
 *
 * Rules (spec P5-02 → Rules): the ad starts only from [remove]; never at sheet open (only a silent request); a request at most every
 * [retryWindow]; the load is waited for at most [loadWait] after a tap. Never while an export runs: an attempt that has not yet put the
 * ad on screen (waiting out the retry window, the connection check, the consent form, the load) is cancelled when a video or photo
 * export starts and by [sheetClosed]; once the ad is up it is left alone.
 * Calls come from the main thread. Ad-layer failures never throw out of here.
 */
class RemoveWatermarkUseCase(
    private val ads: Ads,
    private val consent: AdsConsent,
    private val consentGate: ConsentGate,
    private val network: NetworkStatus,
    private val reward: WatermarkReward,
    private val videoExport: ExportVideoUseCase,
    private val photoExport: ExportPhotoUseCase,
    private val analytics: Analytics,
    private val logger: Logger,
    private val scope: CoroutineScope,
    private val loadWait: Duration = LOAD_WAIT,
    private val retryWindow: Duration = RETRY_WINDOW,
) {
    // What the last attempt left behind (Loading, ClosedEarly, ...); the reward overrides it with Done.
    private val attempt = MutableStateFlow(WatermarkAdState.Available)
    private var attemptJob: Job? = null
    private var lastRequestAt: TimeMark? = null

    // True from the moment the ad is handed to the screen: from then on it is not cancelled (its reward must land).
    private var adUp = false

    /** The row's state: [WatermarkAdState.Done] while a reward is held, else how the last attempt ended. */
    val state: StateFlow<WatermarkAdState> = combine(reward.held, attempt) { held, last -> if (held) WatermarkAdState.Done else last }
        .stateIn(scope, SharingStarted.Eagerly, WatermarkAdState.Available)

    init {
        // An export starting ends an attempt that is still loading or asking, so no ad can come up over it.
        scope.launch {
            combine(videoExport.state, photoExport.state) { video, photo -> video is ExportJobState.Running || photo is PhotoExportState.Running }
                .collect { running -> if (running) cancelAttemptBeforeAd() }
        }
    }

    /**
     * A sheet with the row opened: forgets an old "ended early" or "no ad" line and asks for an ad silently, so it is ready on
     * the tap. Only when consent allows ad requests and nothing is exporting; never shows anything.
     */
    fun sheetOpened() {
        if (!isAttempting()) attempt.value = WatermarkAdState.Available
        scope.launch {
            try {
                if (reward.held.value || isExporting() || !consent.state.value.canRequestAds) return@launch
                ads.preloadRewarded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "rewarded: preload failed", e)
            }
        }
    }

    /** The sheet closed or the editor was left: an attempt that has not put the ad on screen yet ends, so it cannot come up later over something else. */
    fun sheetClosed() = cancelAttemptBeforeAd()

    /** Remove, Try again: shows the ad. Does nothing while one attempt runs, while a reward is held or while an export runs. */
    fun remove(editor: ProjectType) {
        if (reward.held.value || isAttempting() || isExporting()) return
        attempt.value = WatermarkAdState.Loading
        adUp = false
        attemptJob = scope.launch {
            // A cancel has already put the row back to Available; nothing is written after it.
            attempt.value = attemptRemoval(editor)
        }
    }

    private fun cancelAttemptBeforeAd() {
        if (adUp || !isAttempting()) return
        logger.debug(TAG, "rewarded: attempt cancelled before the ad came up")
        attemptJob?.cancel()
        attempt.value = WatermarkAdState.Available
    }

    private suspend fun attemptRemoval(editor: ProjectType): WatermarkAdState {
        try {
            waitForRetryWindow()
            lastRequestAt = TimeSource.Monotonic.markNow()
            // The check is instant and says more than a failed request would (spec → Notes: Offline vs No fill).
            if (!network.observeOnline().first()) return WatermarkAdState.Offline
            if (!consentGate.askForAdsConsent()) return WatermarkAdState.NoFill
            if (!ads.awaitRewardedAd(loadWait)) return WatermarkAdState.NoFill
            // Last look before the screen is handed over: an export may have started while the ad loaded.
            if (isExporting()) return WatermarkAdState.Available
            adUp = true
            return withContext(NonCancellable) { showAndGrant(editor) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "rewarded: show failed", e)
            return WatermarkAdState.NoFill
        }
    }

    private suspend fun showAndGrant(editor: ProjectType): WatermarkAdState = when (ads.showRewarded { grantReward(editor) }) {
        // The reward was granted by the callback the moment the SDK gave it, so there is nothing more to do here.
        RewardedOutcome.Earned -> WatermarkAdState.Available
        RewardedOutcome.ClosedEarly -> WatermarkAdState.ClosedEarly
        RewardedOutcome.NoFill -> WatermarkAdState.NoFill
    }

    // Also runs for an ad that came up late and was watched to its end after the row had already said "no ad": the reward then simply
    // holds for the next export (a reward already held does not stack, and a running export keeps the claim it took).
    private fun grantReward(editor: ProjectType) {
        reward.grant()
        if (!isAttempting()) attempt.value = WatermarkAdState.Available
        analytics.log(AnalyticsEvent.WatermarkRemoved(editor))
    }

    // Taps inside the window keep the "Loading ad…" label and wait for the rest of it, so a person tapping Try again cannot flood the SDK.
    private suspend fun waitForRetryWindow() {
        val last = lastRequestAt ?: return
        val remaining = retryWindow - last.elapsedNow()
        if (remaining.isPositive()) delay(remaining)
    }

    // The state itself is the flag: it flips to Loading in the tap and to the result in one write, so a tap right after a result is never ignored.
    private fun isAttempting(): Boolean = attempt.value == WatermarkAdState.Loading

    private fun isExporting(): Boolean =
        videoExport.state.value is ExportJobState.Running || photoExport.state.value is PhotoExportState.Running

    private companion object {
        const val TAG = "MemixAds"
        val LOAD_WAIT = 8.seconds
        val RETRY_WINDOW = 5.seconds
    }
}
