package app.memix.core.domain.consent

import app.memix.core.domain.region.GetRegionSetupUseCase
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/**
 * The phone's own tracking permission (App Tracking Transparency on iOS, P7-08a2). Android has none: [NoTrackingPermission].
 *
 * Memix asks once, with no screen of its own before the system alert, and a "no" changes nothing in the product (spec
 * P7-ios-adaptations, section 3). The answer is never logged as an analytics event and does not gate Firebase Analytics; it only
 * decides whether the ad SDK may use the advertising identifier, which the SDK reads itself.
 */
interface TrackingPermission {
    /** True where the platform has such a permission. False hides the About "Ad tracking" row and skips every call below. */
    val isApplicable: Boolean

    /** False only while the person has never been asked (iOS "not determined"); true once they answered, or where there is nothing to ask. */
    val isDecided: StateFlow<Boolean>

    /**
     * Shows the system alert when the person has never been asked and the app is in front, and returns when the alert is closed.
     * Returns at once, showing nothing, when already asked, when the app is not in front or when the system forbids asking.
     */
    suspend fun askIfUndecided()

    /** Opens the app's page in the phone's Settings, where the person can change the answer. False when it could not be opened. */
    fun openSettings(): Boolean
}

/** Android: no tracking permission, so nothing to ask and nothing to show. */
object NoTrackingPermission : TrackingPermission {
    override val isApplicable: Boolean = false
    override val isDecided: StateFlow<Boolean> = MutableStateFlow(true)

    override suspend fun askIfUndecided() = Unit

    override fun openSettings(): Boolean = false
}

/** The system alert comes this long after the Region sheet has gone, so it never lands on a sheet that is still sliding away (spec P7 section 3). */
private val TRACKING_PROMPT_DELAY = 800.milliseconds

/**
 * Asks for the tracking permission at the right moment (spec P7 section 3, decision 4A): after Google's consent form (where one is
 * due) and after the first-run Region sheet, 0.8 s after Home has the screen to itself again. The app root calls it each time Home becomes
 * free and cancels it when anything else comes up, so an overlay that rises during the delay cancels the ask and a later free
 * moment tries again. Never asked in an editor or during an export: those are not Home.
 */
class AskTrackingPermissionUseCase(
    private val tracking: TrackingPermission,
    private val gate: ConsentGate,
    private val getRegionSetup: GetRegionSetupUseCase,
) {
    suspend operator fun invoke() {
        if (!tracking.isApplicable || tracking.isDecided.value) return
        // Google's form first: it is the previous step, and two system dialogs must never stack.
        gate.phase.first { it == ConsentPhase.Settled }
        // The Region sheet is the step before this one; on a first run it has not been confirmed yet, and its closing frees Home again.
        if (getRegionSetup().firstRun) return
        delay(TRACKING_PROMPT_DELAY)
        tracking.askIfUndecided()
    }
}

/** The About sheet's "Ad tracking" row (iOS only): opens the app's page in Settings. False when it could not be opened (the sheet then says so). */
class OpenAdTrackingSettingsUseCase(private val tracking: TrackingPermission) {
    operator fun invoke(): Boolean = tracking.openSettings()
}
