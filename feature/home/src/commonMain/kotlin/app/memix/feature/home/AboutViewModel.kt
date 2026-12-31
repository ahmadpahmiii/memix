package app.memix.feature.home

import androidx.lifecycle.viewModelScope
import app.memix.core.domain.Outcome
import app.memix.core.domain.account.MyAccountUseCase
import app.memix.core.domain.consent.GetAboutInfoUseCase
import app.memix.core.domain.consent.ObservePrivacyEntryUseCase
import app.memix.core.domain.consent.OpenAdTrackingSettingsUseCase
import app.memix.core.domain.consent.OpenPrivacyChoicesUseCase
import app.memix.core.domain.consent.PrivacyEntry
import app.memix.core.domain.consent.SetUsageStatisticsUseCase
import app.memix.core.domain.hub.MyHubPostsUseCase
import app.memix.core.ui.MemixViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// The row says "Opening…" only when Google's form is slow to appear; a quick form needs no words (spec P5-01 → States).
private const val OPENING_NOTICE_DELAY_MILLIS = 300L
private const val TOAST_MILLIS = 6_000L

/**
 * Owns the About sheet for the app: Home's About button sends [AboutIntent.Open] and the app root places the sheet over the
 * tabs. What consent means and what the statistics switch does is the use cases' job; this class decides what the sheet shows.
 */
class AboutViewModel(
    observePrivacyEntry: ObservePrivacyEntryUseCase,
    private val setUsageStatistics: SetUsageStatisticsUseCase,
    private val openPrivacyChoices: OpenPrivacyChoicesUseCase,
    private val getAboutInfo: GetAboutInfoUseCase,
    private val openAdTrackingSettings: OpenAdTrackingSettingsUseCase,
    private val myHubPosts: MyHubPostsUseCase,
    private val myAccount: MyAccountUseCase,
) : MemixViewModel<AboutUiState, AboutIntent>(AboutUiState()) {
    private var choicesJob: Job? = null
    private var toastJob: Job? = null

    init {
        viewModelScope.launch {
            observePrivacyEntry().collect { entry ->
                updateState { it.copy(privacy = entry.toRow(keepOpeningFrom = it.privacy)) }
            }
        }
    }

    override fun onIntent(intent: AboutIntent) = when (intent) {
        AboutIntent.Open -> open()
        AboutIntent.Dismiss -> updateState { it.copy(visible = false) }
        is AboutIntent.SetUsageStatistics -> setUsageStatistics(intent.enabled)
        AboutIntent.OpenPrivacyChoices -> openChoices()
        AboutIntent.OpenAdTrackingSettings -> openSettingsPage()
        AboutIntent.PolicyLinkFailed -> showToast(AboutToast.LinkFailed)
        AboutIntent.ToastShown -> updateState { it.copy(toast = null) }
    }

    private fun open() {
        // The sheet rises at once; the policy row and the version line fill in a moment later (read off the main thread).
        updateState { it.copy(visible = true) }
        viewModelScope.launch {
            val info = getAboutInfo()
            val hasPosted = myHubPosts.hasAny()
            val account = myAccount.observe().first()
            updateState { it.copy(privacyPolicyUrl = info.privacyPolicyUrl, versionLabel = info.versionLabel, showsAdTracking = info.showsAdTracking, showsMyMemes = hasPosted, accountEmail = account?.email) }
        }
    }

    private fun openSettingsPage() {
        if (!openAdTrackingSettings()) showToast(AboutToast.LinkFailed)
    }

    private fun openChoices() {
        if (choicesJob?.isActive == true) return
        choicesJob = viewModelScope.launch {
            val noticeJob = launch {
                delay(OPENING_NOTICE_DELAY_MILLIS)
                setOpening(true)
            }
            val outcome = openPrivacyChoices()
            noticeJob.cancel()
            setOpening(false)
            if (outcome is Outcome.Failure) showToast(AboutToast.PrivacyChoicesFailed)
        }
    }

    private fun setOpening(opening: Boolean) = updateState { state ->
        val row = state.privacy
        when (row) {
            is PrivacyRowUi.Choices -> state.copy(privacy = row.copy(opening = opening))
            is PrivacyRowUi.ChoicesAndSwitch -> state.copy(privacy = row.copy(opening = opening))
            is PrivacyRowUi.Switch -> state
        }
    }

    private fun showToast(toast: AboutToast) {
        updateState { it.copy(toast = toast) }
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(TOAST_MILLIS)
            updateState { it.copy(toast = null) }
        }
    }

    // A change of the SDK's answer must not clear "Opening…" while the form is still loading.
    private fun PrivacyEntry.toRow(keepOpeningFrom: PrivacyRowUi): PrivacyRowUi {
        val wasOpening = when (keepOpeningFrom) {
            is PrivacyRowUi.Choices -> keepOpeningFrom.opening
            is PrivacyRowUi.ChoicesAndSwitch -> keepOpeningFrom.opening
            is PrivacyRowUi.Switch -> false
        }
        return when (this) {
            PrivacyEntry.Choices -> PrivacyRowUi.Choices(opening = wasOpening)
            is PrivacyEntry.ChoicesAndSwitch -> PrivacyRowUi.ChoicesAndSwitch(opening = wasOpening, on = on)
            is PrivacyEntry.Switch -> PrivacyRowUi.Switch(on)
        }
    }
}
