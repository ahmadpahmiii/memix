package app.memix.platform.services

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.consent.AdsConsent
import app.memix.core.domain.consent.ConsentState
import app.memix.core.domain.consent.ConsentStatus
import app.memix.core.domain.consent.FormEnd
import app.memix.core.domain.consent.PrivacyOptionsRequirement
import app.memix.core.domain.consent.TcfChoices
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSUserDefaults

/**
 * [AdsConsent] on Google's User Messaging Platform for iOS, through the Swift bridge ([NativeConsent]). The Swift side only forwards each call
 * and reports how it ended; this class turns that into [Outcome]s and builds [ConsentState], including the IAB TCF and GPP answers the form
 * writes into `UserDefaults` (the same keys Android reads from its preferences), so analytics follow consent exactly as on Android (P5-04).
 *
 * Every call is made on the main thread, which the SDK needs. Without a bridge (no Swift SDK in this build) the region reads "not required":
 * the About sheet then shows the statistics switch and no ad SDK ever starts.
 */
internal class IosAdsConsent(private val bridge: NativeConsent?) : AdsConsent {
    private val mutableState = MutableStateFlow(if (bridge == null) NO_SDK_STATE else ConsentState.Unknown)
    // Written and read from the main thread only (every call hops there), so no further guard is needed.
    private var formIsLoaded = false

    override val state: StateFlow<ConsentState> = mutableState.asStateFlow()

    override suspend fun loadSavedAnswer() {
        if (bridge != null) withContext(Dispatchers.Main) { publishState() }
    }

    override suspend fun updateInfo(): Outcome<Unit> = call { done -> requestInfoUpdate(done) }

    override suspend fun showFormIfRequired(): Outcome<Unit> = call { done -> presentIfRequired(topViewController(), done) }

    override suspend fun showPrivacyOptions(): Outcome<Unit> = call { done -> presentPrivacyOptions(topViewController(), done) }

    override suspend fun loadForm(): Outcome<Unit> {
        formIsLoaded = false
        val outcome = call { done -> loadForm(done) }
        formIsLoaded = outcome is Outcome.Success
        return outcome
    }

    override suspend fun showLoadedForm(): Outcome<FormEnd> {
        if (!formIsLoaded) return NO_FORM
        formIsLoaded = false // a form is shown once; a retry loads a new one
        // iOS has no activity to lose under a form (no rotation, the language change relaunches the app), so a form always ends as closed.
        return when (val outcome = call { done -> presentLoadedForm(topViewController(), done) }) {
            is Outcome.Success -> Outcome.Success(FormEnd.Closed)
            is Outcome.Failure -> outcome
        }
    }

    // One bridge call on the main thread; the state is published again whatever the answer, as the SDK's status may have changed.
    private suspend fun call(start: NativeConsent.(NativeCompletion) -> Unit): Outcome<Unit> {
        val native = bridge ?: return Outcome.Success(Unit)
        return withContext(Dispatchers.Main) {
            val error = suspendCancellableCoroutine<NativeError?> { continuation ->
                native.start(object : NativeCompletion {
                    override fun finished(error: NativeError?) {
                        if (continuation.isActive) continuation.resume(error)
                    }
                })
            }
            publishState()
            if (error == null) Outcome.Success(Unit) else error.asFailure()
        }
    }

    private fun publishState() {
        val native = bridge ?: return
        val snapshot = native.snapshot()
        val saved = NSUserDefaults.standardUserDefaults.dictionaryRepresentation()
        mutableState.value = ConsentState(
            status = when (snapshot.status) {
                NativeConsentStatus.NOT_REQUIRED -> ConsentStatus.NotRequired
                NativeConsentStatus.REQUIRED -> ConsentStatus.Required
                NativeConsentStatus.OBTAINED -> ConsentStatus.Obtained
                NativeConsentStatus.UNKNOWN -> ConsentStatus.Unknown
            },
            canRequestAds = snapshot.canRequestAds,
            privacyOptions = when (snapshot.privacyOptions) {
                NativePrivacyOptions.REQUIRED -> PrivacyOptionsRequirement.Required
                NativePrivacyOptions.NOT_REQUIRED -> PrivacyOptionsRequirement.NotRequired
                NativePrivacyOptions.UNKNOWN -> PrivacyOptionsRequirement.Unknown
            },
            tcf = readTcfChoices(saved),
            usPrivacyMessage = GPP_KEYS.any { it in saved },
        )
    }

    // Null only when `IABTCF_gdprApplies` is absent; a form with no purposes (GDPR does not apply) gives an empty string.
    private fun readTcfChoices(saved: Map<Any?, *>): TcfChoices? {
        val applies = (saved[TCF_GDPR_APPLIES] as? Number)?.toInt() ?: return null
        return TcfChoices(gdprApplies = applies == 1, purposeConsents = saved[TCF_PURPOSE_CONSENTS] as? String ?: "")
    }

    private fun NativeError.asFailure(): Outcome.Failure =
        Outcome.Failure(if (offline) AppError.Offline else AppError.Unexpected(IllegalStateException("UMP: $message")))

    private companion object {
        const val TCF_PURPOSE_CONSENTS = "IABTCF_PurposeConsents"
        const val TCF_GDPR_APPLIES = "IABTCF_gdprApplies"
        // The two GPP keys the form writes for a US-state message (same as Android); it leaves no TCF purposes.
        val GPP_KEYS = listOf("IABGPP_HDR_GppString", "IABGPP_GppSID")
        val NO_SDK_STATE = ConsentState(ConsentStatus.NotRequired, canRequestAds = false, PrivacyOptionsRequirement.NotRequired)
        val NO_FORM = Outcome.Failure(AppError.Unexpected(IllegalStateException("No consent form is loaded")))
    }
}
