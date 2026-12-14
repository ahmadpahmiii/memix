package app.memix.feature.credits

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.credits.ListLicenseNoticesUseCase
import app.memix.core.domain.credits.ReadLicenseTextUseCase
import app.memix.core.model.credits.NoticeKind
import app.memix.core.model.credits.NoticeSummary
import app.memix.core.model.credits.NoticeText
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class NoticeListUiState(
    /** False until the bundled file has been read (a few milliseconds; no loading look is drawn for it). */
    val loaded: Boolean = false,
    val rows: ImmutableList<NoticeSummary> = persistentListOf(),
    val query: String = "",
)

/**
 * The Fonts or Open-source software list: bundled, so there is no network state. The software list has about 270 rows, so the
 * search is a plain contains-match on the loaded rows.
 */
class NoticeListViewModel(private val kind: NoticeKind, private val list: ListLicenseNoticesUseCase) : ViewModel() {
    private var all: List<NoticeSummary> = emptyList()
    private val mutableState = MutableStateFlow(NoticeListUiState())
    val state: StateFlow<NoticeListUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            all = list(kind)
            mutableState.update { it.copy(loaded = true, rows = narrow(it.query)) }
        }
    }

    fun onQueryChanged(query: String) = mutableState.update { it.copy(query = query, rows = narrow(query)) }

    private fun narrow(query: String): ImmutableList<NoticeSummary> {
        val needle = query.trim()
        return all.filter { needle.isEmpty() || it.name.contains(needle, ignoreCase = true) || it.licenseName.contains(needle, ignoreCase = true) }
            .toImmutableList()
    }
}

/** One font's or library's license text; null [text] after loading means the id is unknown. */
@Immutable
data class LicenseTextUiState(val loaded: Boolean = false, val text: NoticeText? = null)

class LicenseTextViewModel(kind: NoticeKind, id: String, read: ReadLicenseTextUseCase) : ViewModel() {
    private val mutableState = MutableStateFlow(LicenseTextUiState())
    val state: StateFlow<LicenseTextUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch { mutableState.value = LicenseTextUiState(loaded = true, text = read(kind, id)) }
    }
}
