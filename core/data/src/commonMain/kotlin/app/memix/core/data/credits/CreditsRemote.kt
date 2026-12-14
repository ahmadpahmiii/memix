package app.memix.core.data.credits

import app.memix.core.model.credits.CreditEntry
import app.memix.core.model.credits.CreditSection

internal const val CREDITS_PAGE_SIZE = 500

/** The catalog's credit columns as the repository needs them. [SupabaseCreditsRemote] is the real one. */
internal interface CreditsRemote {
    /**
     * One page of the active [section] rows whose credit is not empty, ordered by id so page boundaries don't move between requests.
     * [CreditsPage.rawCount] is how many rows the server sent; a page shorter than [CREDITS_PAGE_SIZE] is the last. Throws
     * `CatalogUnreachableException` when the catalog can't be reached.
     */
    suspend fun page(section: CreditSection, offset: Int): CreditsPage
}

internal class CreditsPage(val entries: List<CreditEntry>, val rawCount: Int)
