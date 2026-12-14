package app.memix.feature.credits

import androidx.lifecycle.viewModelScope
import app.memix.core.domain.AppError
import app.memix.core.domain.credits.ArrangeCreditsUseCase
import app.memix.core.domain.credits.CreditsRefresh
import app.memix.core.domain.credits.ReadSavedCreditsUseCase
import app.memix.core.domain.credits.RefreshCreditsUseCase
import app.memix.core.model.credits.CreditEntry
import app.memix.core.model.credits.CreditSection
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One catalog credits list (spec P5-07). The phone's saved copy shows at once; the live list is read page by page behind it. With a
 * saved copy the live list replaces it only when whole, so rows never jump under the finger; without one, pages appear as they arrive.
 */
class CreditsListViewModel(
    private val section: CreditSection,
    private val readSaved: ReadSavedCreditsUseCase,
    private val refresh: RefreshCreditsUseCase,
    private val arrange: ArrangeCreditsUseCase,
) : MemixViewModel<CreditsListUiState, CreditsListIntent>(CreditsListUiState()) {
    /** Everything the screen is drawn from; one value, so a change redraws once. */
    private data class Inputs(
        val entries: List<CreditEntry>? = null,
        val fromSavedCopy: Boolean = false,
        val refreshing: Boolean = true,
        val failure: AppError? = null,
        val query: String = "",
        val language: String = "en",
    )

    private val inputs = MutableStateFlow(Inputs())
    private var refreshJob: Job? = null

    init {
        // collectLatest: typing quickly drops the arrangement of an older query.
        viewModelScope.launch { inputs.collectLatest { render(it) } }
        viewModelScope.launch {
            readSaved(section)?.let { saved -> inputs.update { it.copy(entries = saved, fromSavedCopy = true) } }
            startRefresh()
        }
    }

    override fun onIntent(intent: CreditsListIntent) = when (intent) {
        is CreditsListIntent.QueryChanged -> inputs.update { it.copy(query = intent.query) }
        CreditsListIntent.ClearQuery -> inputs.update { it.copy(query = "") }
        is CreditsListIntent.LanguageChanged -> inputs.update { it.copy(language = intent.code) }
        CreditsListIntent.Retry -> {
            inputs.update { it.copy(failure = null, refreshing = true) }
            startRefresh()
        }
    }

    private fun startRefresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            refresh(section).collect { step ->
                when (step) {
                    is CreditsRefresh.Loaded -> inputs.update { current ->
                        // A saved copy stays on screen until the live list is whole.
                        if (current.fromSavedCopy && !step.isComplete) {
                            current
                        } else {
                            current.copy(entries = step.entries, fromSavedCopy = false, refreshing = !step.isComplete)
                        }
                    }
                    is CreditsRefresh.Failed -> inputs.update { it.copy(failure = step.error, refreshing = false) }
                }
            }
        }
    }

    private suspend fun render(input: Inputs) {
        val entries = input.entries
        val rows = if (entries == null) emptyList() else arrange(entries, input.language, input.query)
        val language = input.language
        val liveButPartial = entries != null && !input.fromSavedCopy
        val offline = input.failure is AppError.Offline
        updateState {
            it.copy(
                phase = phaseOf(input),
                rows = rows.map { entry -> entry.toRow(language) }.toImmutableList(),
                query = input.query,
                offlineStrip = entries != null && offline,
                loadingMore = liveButPartial && input.refreshing,
                pageFailed = liveButPartial && input.failure != null,
            )
        }
    }

    private fun phaseOf(input: Inputs): CreditsPhase {
        val entries = input.entries
        return when {
            entries == null && input.failure != null -> CreditsPhase.Failed(offline = input.failure is AppError.Offline)
            entries == null -> CreditsPhase.Loading
            // A saved list with no rows may be out of date: wait for the live answer before saying nothing needs a credit.
            entries.isEmpty() && input.refreshing -> CreditsPhase.Loading
            entries.isEmpty() -> CreditsPhase.Empty
            else -> CreditsPhase.Ready
        }
    }
}

private fun CreditEntry.toRow(language: String) = CreditRowUi(id, title.inLanguage(language), credit, sourceUrl, licenseType)
