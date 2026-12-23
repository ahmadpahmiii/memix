package app.memix.feature.credits

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** One row of a catalog credits list; [title] is already in the app's language. [credit] is legal text, shown exactly as stored. */
@Immutable
data class CreditRowUi(
    val id: String,
    val title: String,
    val credit: String,
    val sourceUrl: String?,
    val licenseType: String,
)

/** What a catalog list screen is showing; see the States table of the spec. */
sealed interface CreditsPhase {
    /** Nothing to read yet: placeholder rows and "Loading credits…". */
    data object Loading : CreditsPhase

    /** The list (possibly narrowed to nothing by the search). */
    data object Ready : CreditsPhase

    /** The live catalog has no item in this section that needs a credit. */
    data object Empty : CreditsPhase

    /** No list at all: [offline] picks the body copy. */
    data class Failed(val offline: Boolean) : CreditsPhase
}

@Immutable
data class CreditsListUiState(
    val phase: CreditsPhase = CreditsPhase.Loading,
    val rows: ImmutableList<CreditRowUi> = persistentListOf(),
    val query: String = "",
    /** The saved copy is showing because the catalog can't be reached. */
    val offlineStrip: Boolean = false,
    /** The saved copy is showing because refreshing failed for a reason other than the connection. */
    val staleOtherStrip: Boolean = false,
    /** Later pages are still coming (the first page is already readable). */
    val loadingMore: Boolean = false,
    /** A later page failed; the footer offers Try again. */
    val pageFailed: Boolean = false,
) {
    /** The search only covers what has been read so far. */
    val searchIsPartial: Boolean get() = loadingMore && query.isNotBlank()
}

sealed interface CreditsListIntent {
    data class QueryChanged(val query: String) : CreditsListIntent
    data object ClearQuery : CreditsListIntent
    data class LanguageChanged(val code: String) : CreditsListIntent
    data object Retry : CreditsListIntent
}
