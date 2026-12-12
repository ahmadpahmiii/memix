package app.memix.platform.services

import android.content.Context
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.consent.AdsConsent
import app.memix.core.domain.consent.ConsentState
import app.memix.core.domain.consent.ConsentStatus
import app.memix.core.domain.consent.PrivacyOptionsRequirement
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * [AdsConsent] on Google's User Messaging Platform 4.0.0. Every SDK call runs on the main thread (the SDK's listeners and forms
 * need it) and suspends until its listener fires. The SDK keeps the saved answer, so [state] starts from the last run's.
 */
internal class AndroidAdsConsent(
    private val context: Context,
    private val activities: CurrentActivity,
) : AdsConsent {
    private val information: ConsentInformation = UserMessagingPlatform.getConsentInformation(context)
    private val mutableState = MutableStateFlow(readState())

    override val state: StateFlow<ConsentState> = mutableState.asStateFlow()

    override suspend fun updateInfo(): Outcome<Unit> = onActivity { activity ->
        suspendCancellableCoroutine<Outcome<Unit>> { continuation ->
            information.requestConsentInfoUpdate(
                activity,
                requestParameters(),
                { publishState(); continuation.resume(Outcome.Success(Unit)) },
                { error -> publishState(); continuation.resume(error.asFailure()) },
            )
        }
    }

    override suspend fun showFormIfRequired(): Outcome<Unit> = onActivity { activity ->
        suspendCancellableCoroutine<Outcome<Unit>> { continuation ->
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                publishState()
                continuation.resume(error?.asFailure() ?: Outcome.Success(Unit))
            }
        }
    }

    override suspend fun showPrivacyOptions(): Outcome<Unit> = onActivity { activity ->
        suspendCancellableCoroutine<Outcome<Unit>> { continuation ->
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
                publishState()
                continuation.resume(error?.asFailure() ?: Outcome.Success(Unit))
            }
        }
    }

    private suspend fun onActivity(call: suspend (android.app.Activity) -> Outcome<Unit>): Outcome<Unit> =
        withContext(Dispatchers.Main.immediate) {
            val activity = activities.activity
            if (activity == null) NO_SCREEN else call(activity)
        }

    // Under 18 is not asked: Memix has no accounts and no age; Google's age setting covers the rest in the AdMob console.
    private fun requestParameters(): ConsentRequestParameters {
        val builder = ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(false)
        ConsentDebug.settings(context)?.let(builder::setConsentDebugSettings)
        return builder.build()
    }

    private fun publishState() {
        mutableState.value = readState()
    }

    private fun readState() = ConsentState(
        status = when (information.consentStatus) {
            ConsentInformation.ConsentStatus.NOT_REQUIRED -> ConsentStatus.NotRequired
            ConsentInformation.ConsentStatus.REQUIRED -> ConsentStatus.Required
            ConsentInformation.ConsentStatus.OBTAINED -> ConsentStatus.Obtained
            else -> ConsentStatus.Unknown
        },
        canRequestAds = information.canRequestAds(),
        privacyOptions = when (information.privacyOptionsRequirementStatus) {
            PrivacyOptionsRequirementStatus.REQUIRED -> PrivacyOptionsRequirement.Required
            PrivacyOptionsRequirementStatus.NOT_REQUIRED -> PrivacyOptionsRequirement.NotRequired
            PrivacyOptionsRequirementStatus.UNKNOWN -> PrivacyOptionsRequirement.Unknown
        },
    )

    private fun FormError.asFailure(): Outcome.Failure = Outcome.Failure(
        if (errorCode == FormError.ErrorCode.INTERNET_ERROR) AppError.Offline else AppError.Unexpected(IllegalStateException("UMP $errorCode: $message")),
    )

    private companion object {
        val NO_SCREEN = Outcome.Failure(AppError.Unexpected(IllegalStateException("No screen to show the consent form on")))
    }
}
