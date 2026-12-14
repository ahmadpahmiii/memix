package app.memix.feature.credits

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.credits.ListLicenseNoticesUseCase
import app.memix.core.domain.credits.ReadLicenseTextUseCase
import app.memix.core.model.credits.NoticeKind
import app.memix.core.model.credits.NoticeSummary
import app.memix.core.model.credits.NoticeText
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch

@Immutable
data class NoticeListUiState(
    /** False until the bundled file has been read (a few milliseconds; no loading look is drawn for it). */
    val loaded: Boolean = false,
    val rows: ImmutableList<NoticeSummary> = persistentListOf(),
    val query: String = "",
)

sealed interface NoticeListIntent {
    data class QueryChanged(val query: String) : NoticeListIntent
}

/**
 * The Fonts or Open-source software list: bundled, so there is no network state. The software list has about 270 rows, so the
 * search is a plain contains-match on the loaded rows.
 */
class NoticeListViewModel(private val kind: NoticeKind, private val list: ListLicenseNoticesUseCase) :
    MemixViewModel<NoticeListUiState, NoticeListIntent>(NoticeListUiState()) {
    private var all: List<NoticeSummary> = emptyList()

    init {
        viewModelScope.launch {
            all = list(kind)
            updateState { it.copy(loaded = true, rows = narrow(it.query)) }
        }
    }

    override fun onIntent(intent: NoticeListIntent) = when (intent) {
        is NoticeListIntent.QueryChanged -> updateState { it.copy(query = intent.query, rows = narrow(intent.query)) }
    }

    private fun narrow(query: String): ImmutableList<NoticeSummary> {
        val needle = query.trim()
        return all.filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) || it.licenseName.contains(needle, ignoreCase = true) }
            .toImmutableList()
    }
}

/** One font's or library's license text; null [text] after loading means the id is unknown. */
@Immutable
data class LicenseTextUiState(val loaded: Boolean = false, val text: NoticeText? = null)

/** The text page has nothing to do but read, so it takes no intents. */
class LicenseTextViewModel(kind: NoticeKind, id: String, read: ReadLicenseTextUseCase) :
    MemixViewModel<LicenseTextUiState, Nothing>(LicenseTextUiState()) {
    init {
        viewModelScope.launch {
            val text = read(kind, id)
            updateState { LicenseTextUiState(loaded = true, text = text) }
        }
    }

    override fun onIntent(intent: Nothing) = Unit
}
