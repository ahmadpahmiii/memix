package app.memix.core.domain.consent

import app.memix.core.domain.AppConfig
import app.memix.core.domain.Outcome
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The longest a first-time person looks at an empty Home while the consent check runs (spec P5-01 → Entry and exit). */
private val CONSENT_WAIT_CAP = 3.seconds

/** Begins the consent check, ad start-up and analytics switching, once per process. The app root calls it from its first composition. */
class StartConsentUseCase(private val gate: ConsentGate) {
    operator fun invoke() = gate.start()
}

/** Tells the gate whether Home has the screen to itself, which is the only time Google's form may show. */
class SetConsentFormAllowedUseCase(private val gate: ConsentGate) {
    operator fun invoke(allowed: Boolean) = gate.setFormAllowed(allowed)
}

/** The Region sheet's first-run wait: returns when the consent check is over, after at most 3 s of checking (spec P5-01). */
class AwaitConsentUseCase(private val gate: ConsentGate) {
    suspend operator fun invoke() = gate.awaitSettled(CONSENT_WAIT_CAP)
}

/** True where the Region sheet's first run shows the one-line analytics notice: outside the consent regions, where Google's form says it instead. */
class ObserveAnalyticsNoticeUseCase(private val gate: ConsentGate) {
    operator fun invoke(): Flow<Boolean> = gate.state.map { it.isOutsideConsentRegions }.distinctUntilChanged()
}

/**
 * The About sheet's privacy rows (spec P5-01 → About sheet): Google's form where consent applies, else the statistics switch;
 * both for a US-state message, whose answer leaves the switch as the only way to turn analytics off (P5-04).
 */
sealed interface PrivacyEntry {
    data object Choices : PrivacyEntry
    data class ChoicesAndSwitch(val on: Boolean) : PrivacyEntry
    data class Switch(val on: Boolean) : PrivacyEntry
}

class ObservePrivacyEntryUseCase(private val gate: ConsentGate, private val statistics: UsageStatistics) {
    operator fun invoke(): Flow<PrivacyEntry> =
        combine(gate.state, statistics.enabled) { state, on ->
            when {
                state.showsSwitchWithChoices -> PrivacyEntry.ChoicesAndSwitch(on)
                state.showsPrivacyChoices -> PrivacyEntry.Choices
                else -> PrivacyEntry.Switch(on)
            }
        }.distinctUntilChanged()
}

class SetUsageStatisticsUseCase(private val statistics: UsageStatistics) {
    operator fun invoke(enabled: Boolean) = statistics.setEnabled(enabled)
}

/** Opens Google's form for "Privacy choices"; a failure (offline, SDK error) is for the sheet to say. */
class OpenPrivacyChoicesUseCase(private val gate: ConsentGate) {
    suspend operator fun invoke(): Outcome<Unit> = gate.openPrivacyChoices()
}

/** What the About sheet shows besides the privacy row. [privacyPolicyUrl] is null until the owner has published one (the row is then not drawn). */
data class AboutInfo(val privacyPolicyUrl: String?, val versionLabel: String, val showsAdTracking: Boolean)

/** Reads the policy URL and the version off the main thread. Only an `https://` address counts as a URL; anything else is "no URL yet". */
class GetAboutInfoUseCase(
    private val appConfig: AppConfig,
    private val tracking: TrackingPermission,
    private val dispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(): AboutInfo = withContext(dispatcher) {
        AboutInfo(appConfig.privacyPolicyUrl.trim().takeIf { it.startsWith("https://", ignoreCase = true) && it.length > "https://".length }, appConfig.versionLabel, tracking.isApplicable)
    }
}
