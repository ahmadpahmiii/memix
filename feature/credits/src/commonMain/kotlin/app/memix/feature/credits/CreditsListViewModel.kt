package app.memix.feature.credits

import androidx.lifecycle.viewModelScope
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
    /** The app language when the screen opens, so the first sort is already in it; later changes come as [CreditsListIntent.LanguageChanged]. */
    initialLanguage: String,
) : MemixViewModel<CreditsListUiState, CreditsListIntent>(CreditsListUiState()) {
    private val inputs = MutableStateFlow(CreditsInputs(language = initialLanguage))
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

    private suspend fun render(input: CreditsInputs) {
        val entries = input.entries
        val language = input.language
        val rows = if (entries == null) emptyList() else arrange(entries, language, input.query) { it.toRow(language) }
        val notices = input.notices()
        updateState {
            it.copy(
                phase = input.phase(),
                rows = rows.toImmutableList(),
                query = input.query,
                offlineStrip = notices.offlineStrip,
                staleOtherStrip = notices.staleOtherStrip,
                loadingMore = notices.loadingMore,
                pageFailed = notices.pageFailed,
            )
        }
    }
}

// The link check runs again on the way out: the saved copy is read back from disk.
private fun CreditEntry.toRow(language: String) =
    CreditRowUi(id, title.inLanguage(language), credit, sourceUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }, licenseType)
