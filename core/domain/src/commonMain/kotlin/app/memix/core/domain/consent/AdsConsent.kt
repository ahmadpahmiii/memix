package app.memix.core.domain.consent

import app.memix.core.domain.Outcome
import kotlin.time.Duration
import kotlinx.coroutines.flow.StateFlow

/**
 * The platform's consent SDK (UMP on Android), the thin layer under [ConsentGate]. Nothing here decides when to ask:
 * [ConsentGate] does, so the first-launch order lives in one place.
 *
 * Every function suspends until the SDK is done and is safe to call from any thread. Each returns a failure (offline,
 * no screen to show on, SDK error) instead of throwing. Google's forms are Google's UI; the app only chooses the moment.
 */
interface AdsConsent {
    /** The SDK's answer now. Starts from what the last run saved, so a returning person is known before any network call. */
    val state: StateFlow<ConsentState>

    /**
     * Reads what the last run saved into [state], off the main thread. Called once at start, so building this object costs the
     * main thread nothing and a returning person is known before any network call.
     */
    suspend fun loadSavedAnswer()

    /** Asks the SDK for the current status (needs the network once; nothing is shown). Updates [state]. */
    suspend fun updateInfo(): Outcome<Unit>

    /**
     * Loads and shows the consent form when [state] says one is required; returns when it is closed. Used by the About sheet,
     * which is itself on screen. The start-up check uses [loadForm] and [showLoadedForm] so it can wait for Home.
     */
    suspend fun showFormIfRequired(): Outcome<Unit>

    /** Loads the consent form without showing anything. Nothing is visible while it loads. */
    suspend fun loadForm(): Outcome<Unit>

    /**
     * Shows the form from [loadForm] on the screen in front, waiting for one if the app has none yet, and returns when it is
     * closed. [FormEnd.ScreenLost] when that screen was destroyed (a rotation, a language switch) while the form was up: the
     * loaded form is then spent and the caller loads again.
     */
    suspend fun showLoadedForm(): Outcome<FormEnd>

    /** Shows the privacy options form (change the answer) and returns when it is closed. */
    suspend fun showPrivacyOptions(): Outcome<Unit>
}

/** How [AdsConsent.showLoadedForm] ended. */
enum class FormEnd { Closed, ScreenLost }

/**
 * The ad SDK itself (Google Mobile Ads on Android). Separate from consent so no ad code runs before [ConsentState.canRequestAds].
 * P5-03 adds the interstitial calls; P5-02 adds the rewarded ones. One ad of each kind is loaded at a time.
 * Every ad call comes from a caller that has checked [ConsentState.canRequestAds]; nothing here asks consent again.
 */
interface Ads {
    /** Starts the SDK once; later calls do nothing. Runs off the main thread. Called only after consent allows ads. */
    suspend fun initialize()

    /**
     * Asks for one interstitial (P5-03) unless one is already loaded or on its way, and returns at once: the answer arrives
     * later and is kept for [showInterstitial]. A failed or empty answer is only logged; the next call asks again. Starts the
     * SDK first when [initialize] has not finished. Never shows anything.
     */
    suspend fun preloadInterstitial()

    /**
     * Shows the loaded interstitial over the screen and returns when the person has closed it: true when it was shown.
     * False at once when no unexpired ad is loaded, the app is not in front, or the ad could not start within a moment; the
     * caller goes on and the loaded ad (if any) stays for later. One ad is shown once.
     */
    suspend fun showInterstitial(): Boolean

    /**
     * Asks for one rewarded ad (P5-02) unless one is already loaded or on its way, and returns at once: the answer is kept for
     * [showRewarded]. A failed or empty answer is only logged. Starts the SDK first when [initialize] has not finished. Never shows anything.
     */
    suspend fun preloadRewarded()

    /**
     * Makes sure a rewarded ad is loaded: asks for one when none is loaded or on its way, and waits at most [loadWait] for it. True when one
     * is ready for [showRewarded]. Shows nothing, so a caller may stop waiting (cancel) at any time.
     */
    suspend fun awaitRewardedAd(loadWait: Duration): Boolean

    /**
     * Shows the loaded rewarded ad over the screen, from the person's own tap, and returns when it is closed. Once called it is not
     * to be cancelled: the ad is up. [RewardedOutcome.NoFill] at once when none is loaded or the app is not in front. Never throws except
     * for cancellation.
     *
     * [onRewardEarned] runs (on the main thread) whenever the SDK grants the reward, once per ad, even after this call has already returned
     * [RewardedOutcome.NoFill] because the ad came up later than the start timeout: a person who watches a late ad to its end still earns it.
     * [RewardedOutcome.Earned] only when it was granted before the ad closed; the SDK has no other "completed" signal. One ad is shown once.
     */
    suspend fun showRewarded(onRewardEarned: () -> Unit): RewardedOutcome
}

/** How [Ads.showRewarded] ended. */
enum class RewardedOutcome {
    /** The SDK granted the reward: the person watched to the point the ad allows. */
    Earned,

    /** The ad was shown and closed before the reward point. */
    ClosedEarly,

    /** No ad came up: nothing loaded in time, the SDK had no ad or failed to show it, or the app was not in front. */
    NoFill,
}
