package app.memix.core.domain.consent

import app.memix.core.domain.Outcome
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

    /** Asks the SDK for the current status (needs the network once; nothing is shown). Updates [state]. */
    suspend fun updateInfo(): Outcome<Unit>

    /** Loads and shows the consent form when [state] says one is required; returns when it is closed. Shows nothing otherwise. */
    suspend fun showFormIfRequired(): Outcome<Unit>

    /** Shows the privacy options form (change the answer) and returns when it is closed. */
    suspend fun showPrivacyOptions(): Outcome<Unit>
}

/**
 * The ad SDK itself (Google Mobile Ads on Android). Separate from consent so no ad code runs before [ConsentState.canRequestAds].
 * P5-02 and P5-03 add the rewarded and interstitial calls here.
 */
interface Ads {
    /** Starts the SDK once; later calls do nothing. Runs off the main thread. Called only after consent allows ads. */
    suspend fun initialize()
}
