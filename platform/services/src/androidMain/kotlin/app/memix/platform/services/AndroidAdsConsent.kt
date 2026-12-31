package app.memix.platform.services

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.consent.AdsConsent
import app.memix.core.domain.consent.ConsentState
import app.memix.core.domain.consent.ConsentStatus
import app.memix.core.domain.consent.FormEnd
import app.memix.core.domain.consent.PrivacyOptionsRequirement
import app.memix.core.domain.consent.TcfChoices
import com.google.android.ump.ConsentForm
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import kotlin.coroutines.resume
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * [AdsConsent] on Google's User Messaging Platform 4.0.0. Calls that need a screen run on the main thread (the SDK's listeners
 * and forms need it) and suspend until their listener fires, or until the screen they started on is destroyed: a rotation or a
 * language switch can kill the activity under a form, and the SDK may then never call back, so each call also watches for that
 * and ends instead of hanging. Building this object does no work; [loadSavedAnswer] reads the saved answer off the main thread.
 */
internal class AndroidAdsConsent(
    private val context: Context,
    private val activities: CurrentActivity,
) : AdsConsent {
    private val information: ConsentInformation by lazy { UserMessagingPlatform.getConsentInformation(context) }
    private val mutableState = MutableStateFlow(ConsentState.Unknown)
    private var loadedForm: ConsentForm? = null

    override val state: StateFlow<ConsentState> = mutableState.asStateFlow()

    override suspend fun loadSavedAnswer() {
        withContext(Dispatchers.IO) { publishState() }
    }

    override suspend fun updateInfo(): Outcome<Unit> = onActivity(waitForScreen = true) { activity ->
        suspendCancellableCoroutine<Outcome<Unit>> { continuation ->
            information.requestConsentInfoUpdate(
                activity,
                requestParameters(),
                { publishState(); continuation.resume(Outcome.Success(Unit)) },
                { error -> publishState(); continuation.resume(error.asFailure()) },
            )
        }
    }

    override suspend fun showFormIfRequired(): Outcome<Unit> = onActivity(waitForScreen = false) { activity ->
        suspendCancellableCoroutine<Outcome<Unit>> { continuation ->
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                publishState()
                continuation.resume(error?.asFailure() ?: Outcome.Success(Unit))
            }
        }
    }

    override suspend fun showPrivacyOptions(): Outcome<Unit> = onActivity(waitForScreen = false) { activity ->
        suspendCancellableCoroutine<Outcome<Unit>> { continuation ->
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
                publishState()
                continuation.resume(error?.asFailure() ?: Outcome.Success(Unit))
            }
        }
    }

    override suspend fun loadForm(): Outcome<Unit> = withContext(Dispatchers.Main.immediate) {
        loadedForm = null
        suspendCancellableCoroutine { continuation ->
            UserMessagingPlatform.loadConsentForm(
                context,
                { form -> loadedForm = form; continuation.resume(Outcome.Success(Unit)) },
                { error -> continuation.resume(error.asFailure()) },
            )
        }
    }

    override suspend fun showLoadedForm(): Outcome<FormEnd> = withContext(Dispatchers.Main.immediate) {
        val form = loadedForm ?: return@withContext NO_FORM
        loadedForm = null // a form is shown once; a retry loads a new one
        val activity = activities.awaitActivity()
        val ended = untilScreenDestroyed(activity) {
            suspendCancellableCoroutine<Outcome<FormEnd>> { continuation ->
                form.show(activity) { error ->
                    publishState()
                    continuation.resume(error?.asFailure() ?: Outcome.Success(FormEnd.Closed))
                }
            }
        }
        ended ?: Outcome.Success(FormEnd.ScreenLost)
    }

    // Runs [call] on the screen in front. If that screen is destroyed first the call is dropped and tried once more on the next
    // one. [waitForScreen] true waits for a screen when there is none (start-up); false fails at once (the About sheet is itself a screen).
    private suspend fun onActivity(waitForScreen: Boolean, call: suspend (Activity) -> Outcome<Unit>): Outcome<Unit> =
        withContext(Dispatchers.Main.immediate) {
            repeat(SCREEN_ATTEMPTS) {
                val activity = if (waitForScreen) activities.awaitActivity() else activities.activity ?: return@withContext NO_SCREEN
                untilScreenDestroyed(activity) { call(activity) }?.let { return@withContext it }
            }
            SCREEN_LOST
        }

    // The call's result, or null when [activity] was destroyed first: the SDK may never answer a call whose screen is gone.
    private suspend fun <T : Any> untilScreenDestroyed(activity: Activity, call: suspend () -> T): T? = coroutineScope {
        val result = async { call() }
        val destroyed = async<T?> { activities.awaitDestroyed(activity); null }
        select<T?> {
            result.onAwait { it }
            destroyed.onAwait { null }
        }.also {
            result.cancel()
            destroyed.cancel()
        }
    }

    // Under 18 is not asked: Memix knows no age here (the year of birth of L-73 and L-76 stays out of ads); Google's age setting covers the rest in the AdMob console.
    private fun requestParameters(): ConsentRequestParameters {
        val builder = ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(false)
        ConsentDebug.settings(context)?.let(builder::setConsentDebugSettings)
        return builder.build()
    }

    private fun publishState() {
        mutableState.value = readState()
    }

    private fun readState(): ConsentState {
        val saved = savedPreferences()
        val tcf = readTcfChoices(saved)
        val usPrivacyMessage = GPP_KEYS.any { it in saved }
        return ConsentState(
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
            tcf = tcf,
            usPrivacyMessage = usPrivacyMessage,
        ).also(::logKeysForHandCheck)
    }

    // The form writes the IAB TCF and GPP keys into the app's default preferences (`<package>_preferences`, where Firebase reads
    // them too). A small file, already in memory once [loadSavedAnswer] has run, so `.all` does no disk work on the main thread.
    private fun savedPreferences(): Map<String, *> =
        context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE).all

    // Null only when `IABTCF_gdprApplies` is absent; a form with no purposes (GDPR does not apply) gives an empty string.
    private fun readTcfChoices(saved: Map<String, *>): TcfChoices? {
        val applies = (saved[TCF_GDPR_APPLIES] as? Number)?.toInt() ?: return null
        return TcfChoices(gdprApplies = applies == 1, purposeConsents = saved[TCF_PURPOSE_CONSENTS] as? String ?: "")
    }

    // Debug and benchmark builds: which key families the SDK left, so a hand check can see what the status rests on.
    private fun logKeysForHandCheck(state: ConsentState) {
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
        val keys = listOfNotNull("TCF".takeIf { state.tcf != null }, "GPP".takeIf { state.usPrivacyMessage }).ifEmpty { listOf("none") }
        Log.d("MemixAnalytics", "consent status=${state.status} keys=${keys.joinToString("+")} gdprApplies=${state.tcf?.gdprApplies} purposes=${state.tcf?.purposeConsents}")
    }

    private fun FormError.asFailure(): Outcome.Failure = Outcome.Failure(
        if (errorCode == FormError.ErrorCode.INTERNET_ERROR) AppError.Offline else AppError.Unexpected(IllegalStateException("UMP $errorCode: $message")),
    )

    private companion object {
        const val SCREEN_ATTEMPTS = 2
        const val TCF_PURPOSE_CONSENTS = "IABTCF_PurposeConsents"
        const val TCF_GDPR_APPLIES = "IABTCF_gdprApplies"
        // The two GPP keys UMP 4.0.0 reads (class strings in its AAR); a US-state message writes these and no TCF purposes.
        val GPP_KEYS = listOf("IABGPP_HDR_GppString", "IABGPP_GppSID")
        val NO_SCREEN = Outcome.Failure(AppError.Unexpected(IllegalStateException("No screen to show the consent form on")))
        val SCREEN_LOST = Outcome.Failure(AppError.Unexpected(IllegalStateException("The screen was closed during the consent call")))
        val NO_FORM = Outcome.Failure(AppError.Unexpected(IllegalStateException("No consent form is loaded")))
    }
}
