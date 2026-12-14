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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Where the start-up consent check is (spec P5-01 → Entry and exit). */
enum class ConsentPhase {
    /** Asking the SDK for the status, or loading or holding the form. Nothing is on screen. */
    Checking,

    /** Google's form is on screen: the Region sheet must not rise over it, however long it takes. (A form still loading, or waiting for Home, is `Checking`.) */
    FormShowing,

    /** The check is over (answered, not needed, closed or failed). */
    Settled,
}

/**
 * The one place that decides when consent, ads and analytics start (P5-01). One per process, in the app's scope.
 *
 * - **Order at start:** Home is already on screen. [start] asks the SDK for the status; when a form is required it loads at
 *   once and shows over Home as soon as [setFormAllowed] says nothing else is up, and the Region sheet waits ([awaitSettled],
 *   capped). A form that is not ready until after the cap is held until the Region sheet is gone, and one that is ready
 *   while Home is not free (an editor opened) waits for Home, so two overlays never stack and it never shows over an editor.
 * - **Ads:** [Ads.initialize] runs the first time the SDK says ads may be requested, never before.
 * - **Analytics:** collection follows [analyticsCollectionAllowed] and is switched whenever the SDK's answer or the
 *   statistics switch changes. Inside the consent regions that is the person's answer to Google's form (P5-04).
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
    private val started = MutableStateFlow(false)

    val state: StateFlow<ConsentState> get() = consent.state
    val phase: StateFlow<ConsentPhase> = phaseState.asStateFlow()

    /** Begins the start-up work once per process; later calls do nothing. Call it from the app's first composition. */
    fun start() {
        if (!started.compareAndSet(expect = false, update = true)) return
        scope.launch {
            // Everything that reads the phone's storage happens here, off the main thread, before the first collector looks.
            statistics.load()
            consent.loadSavedAnswer()
            launch { keepAnalyticsCollectionInStep() }
            launch { startAdsWhenAllowed() }
            checkAndShowForm()
        }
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
     * The person tapped something that needs an ad (the rewarded Remove, P5-02): true when ads may be requested now. Where the
     * answer is still missing (a consent region, or the first check failed) this asks the SDK again and shows Google's form,
     * and returns when it is closed; closing it without consent leaves this false. Never shows a form where none is due.
     */
    suspend fun askForAdsConsent(): Boolean {
        if (consent.state.value.canRequestAds) return true
        if (consent.state.value.status == ConsentStatus.Unknown) sdkCalls.withLock { consent.updateInfo() }
        if (consent.state.value.status == ConsentStatus.Required) sdkCalls.withLock { consent.showFormIfRequired() }
        return consent.state.value.canRequestAds
    }

    /**
     * Logs [event] now when the region is known and, inside a consent region, answered; otherwise holds it (one event only,
     * `onboarding_complete`) until the answer comes, then sends it if analytics may collect and drops it if not (spec P5-01 →
     * Analytics, P5-04). A held event that never gets an answer is lost with the process: it is not saved.
     */
    fun logWhenRegionKnown(event: AnalyticsEvent) {
        heldEvent.value = event
    }

    private suspend fun checkAndShowForm() {
        val updated = sdkCalls.withLock { consent.updateInfo() }
        if (updated is Outcome.Failure) logger.error(TAG, "Consent check failed: ${updated.error}")
        if (updated is Outcome.Success && consent.state.value.status == ConsentStatus.Required) showFormOverHome()
        phaseState.value = ConsentPhase.Settled
    }

    // The form loads at once, invisibly, however long that takes; it shows only while Home has the screen to itself. If its
    // screen is destroyed while it is up (a language switch, a rotation) it is loaded again, once, on the new one.
    private suspend fun showFormOverHome() {
        repeat(MAX_FORM_ATTEMPTS) {
            if (consent.state.value.status != ConsentStatus.Required) return
            val loaded = sdkCalls.withLock { consent.loadForm() }
            if (loaded is Outcome.Failure) return logger.error(TAG, "Consent form failed to load: ${loaded.error}")
            val shown = showWhileHomeIsFree()
            if (shown is Outcome.Failure) return logger.error(TAG, "Consent form failed: ${shown.error}")
            if ((shown as Outcome.Success).value == FormEnd.Closed) return
            phaseState.value = ConsentPhase.Checking
        }
    }

    // Home's state can change between the wait and the call, so it is checked again once the SDK is ours.
    private suspend fun showWhileHomeIsFree(): Outcome<FormEnd> {
        while (true) {
            formAllowed.first { it }
            val shown = sdkCalls.withLock {
                if (!formAllowed.value) return@withLock null
                phaseState.value = ConsentPhase.FormShowing
                consent.showLoadedForm()
            }
            if (shown != null) return shown
        }
    }

    private suspend fun startAdsWhenAllowed() {
        consent.state.map { it.canRequestAds }.first { it }
        ads.initialize()
    }

    private suspend fun keepAnalyticsCollectionInStep() {
        var applied: Boolean? = null
        combine(consent.state, statistics.enabled, heldEvent) { state, statisticsOn, held -> Triple(state, statisticsOn, held) }
            .collect { (state, statisticsOn, held) ->
                val allowed = analyticsCollectionAllowed(state, statisticsOn)
                if (allowed != applied) {
                    analytics.setCollectionEnabled(allowed)
                    applied = allowed
                }
                // Only from here, after the switch above has run, so the held event is never sent into a collection that is still off.
                if (held != null && state.status.isAnswered && heldEvent.compareAndSet(held, null) && allowed) analytics.log(held)
            }
    }

    private companion object {
        const val TAG = "ConsentGate"
        const val MAX_FORM_ATTEMPTS = 2
    }
}
