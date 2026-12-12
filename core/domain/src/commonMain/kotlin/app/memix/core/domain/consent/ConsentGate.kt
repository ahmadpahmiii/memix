package app.memix.core.domain.consent

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Where the start-up consent check is (spec P5-01 → Entry and exit). */
enum class ConsentPhase {
    /** Asking the SDK for the status. Nothing is on screen. */
    Checking,

    /** Google's form is loading or showing: the Region sheet must not rise over it, however long it takes. */
    FormShowing,

    /** The check is over (answered, not needed, closed or failed). */
    Settled,
}

/**
 * The one place that decides when consent, ads and analytics start (P5-01). One per process, in the app's scope.
 *
 * - **Order at start:** Home is already on screen. [start] asks the SDK for the status; when a form is required it shows
 *   over Home as soon as [setFormAllowed] says nothing else is up, and the Region sheet waits ([awaitSettled], capped).
 *   A form that is not ready until after the cap is held until the Region sheet is gone, so two overlays never stack.
 * - **Ads:** [Ads.initialize] runs the first time the SDK says ads may be requested, never before.
 * - **Analytics:** collection follows [analyticsCollectionAllowed] and is switched whenever the SDK's answer or the
 *   statistics switch changes.
 */
class ConsentGate(
    private val consent: AdsConsent,
    private val ads: Ads,
    private val statistics: UsageStatistics,
    private val analytics: Analytics,
    private val logger: Logger,
    private val scope: CoroutineScope,
) {
    private val phaseState = MutableStateFlow(ConsentPhase.Checking)
    private val formAllowed = MutableStateFlow(false)
    private val heldEvent = MutableStateFlow<AnalyticsEvent?>(null)

    // One SDK call at a time (the start-up check, the About sheet's tap): the SDK keeps one form and one status.
    private val sdkCalls = Mutex()
    private var started = false

    val state: StateFlow<ConsentState> get() = consent.state
    val phase: StateFlow<ConsentPhase> = phaseState.asStateFlow()

    /** Begins the start-up work once per process; later calls do nothing. Call it from the app's first composition. */
    fun start() {
        if (started) return
        started = true
        scope.launch { keepAnalyticsCollectionInStep() }
        scope.launch { startAdsWhenAllowed() }
        scope.launch { checkAndShowForm() }
    }

    /** True while nothing else is on screen over Home: the app root sets it. Google's form only shows while it is true. */
    fun setFormAllowed(allowed: Boolean) {
        formAllowed.value = allowed
    }

    /**
     * Waits until the start-up check is over. The wait for the answer is capped at [cap] (a slow or missing network must not
     * hold up a first-time person); once Google's form is showing the wait has no cap, because the form is not ours to hurry.
     */
    suspend fun awaitSettled(cap: Duration) {
        withTimeoutOrNull(cap) { phaseState.first { it != ConsentPhase.Checking } }
        phaseState.first { it != ConsentPhase.FormShowing }
    }

    /**
     * Opens "Privacy choices". When the SDK has not said that the entry is required (first launch offline, status unknown) it
     * asks again first, and shows the first-time form if that is what is due.
     */
    suspend fun openPrivacyChoices(): Outcome<Unit> {
        if (consent.state.value.privacyOptions != PrivacyOptionsRequirement.Required) {
            val updated = sdkCalls.withLock { consent.updateInfo() }
            if (updated is Outcome.Failure) return updated
        }
        val current = consent.state.value
        return when {
            current.status == ConsentStatus.Required -> sdkCalls.withLock { consent.showFormIfRequired() }
            current.privacyOptions == PrivacyOptionsRequirement.Required -> sdkCalls.withLock { consent.showPrivacyOptions() }
            // The region turned out to be outside the consent regions: the About sheet now shows the switch instead.
            else -> Outcome.Success(Unit)
        }
    }

    /**
     * Logs [event] now when the region is known; otherwise holds it (one event only, `onboarding_complete`) until the SDK
     * answers, then sends it if analytics may collect and drops it if not (spec P5-01 → Analytics).
     */
    fun logWhenRegionKnown(event: AnalyticsEvent) {
        heldEvent.value = event
        releaseHeldEventIfKnown()
    }

    private suspend fun checkAndShowForm() {
        val updated = sdkCalls.withLock { consent.updateInfo() }
        if (updated is Outcome.Failure) logger.error(TAG, "Consent check failed: ${updated.error}")
        if (updated is Outcome.Success && consent.state.value.status == ConsentStatus.Required) showFormOverHome()
        phaseState.value = ConsentPhase.Settled
    }

    private suspend fun showFormOverHome() {
        formAllowed.first { it }
        phaseState.value = ConsentPhase.FormShowing
        val shown = sdkCalls.withLock { consent.showFormIfRequired() }
        if (shown is Outcome.Failure) logger.error(TAG, "Consent form failed: ${shown.error}")
    }

    private suspend fun startAdsWhenAllowed() {
        consent.state.map { it.canRequestAds }.first { it }
        ads.initialize()
    }

    private suspend fun keepAnalyticsCollectionInStep() {
        combine(consent.state, statistics.enabled) { state, statisticsOn -> state to statisticsOn }
            .distinctUntilChanged()
            .collect { (state, statisticsOn) ->
                analytics.setCollectionEnabled(analyticsCollectionAllowed(state, statisticsOn))
                releaseHeldEventIfKnown()
            }
    }

    private fun releaseHeldEventIfKnown() {
        val state = consent.state.value
        if (state.status == ConsentStatus.Unknown) return
        val taken = heldEvent.getAndUpdate { null }
        // The collection switch above is already in step with this state, so a dropped event is dropped by us, not lost by Firebase.
        if (analyticsCollectionAllowed(state, statistics.enabled.value)) taken?.let(analytics::log)
    }

    private companion object {
        const val TAG = "ConsentGate"
    }
}
