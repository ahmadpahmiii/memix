package app.memix.core.data.credits

import app.memix.core.model.credits.CreditEntry
import app.memix.core.model.credits.CreditSection

internal const val CREDITS_PAGE_SIZE = 500

/** The catalog's credit columns as the repository needs them. [SupabaseCreditsRemote] is the real one. */
internal interface CreditsRemote {
    /**
     * Up to [CREDITS_PAGE_SIZE] active [section] rows whose credit is not empty, ordered by id, starting after [afterId] (null: the
     * first page). Keyset paging, not an offset: a row added or removed while the list is being read can't repeat or skip another.
     * The end is an empty page ([CreditsPage.rawCount] 0), never a short one, so a server that caps a request lower than
     * [CREDITS_PAGE_SIZE] can't cut the list short. Throws `CatalogUnreachableException` when the catalog can't be reached.
     */
    suspend fun page(section: CreditSection, afterId: String?): CreditsPage
}

/**
 * [entries] are the usable rows; [rawCount] is how many rows the server sent and [lastRawId] the id of the last of them, kept
 * even when that row was dropped (an unusable credit), because the next page starts after it.
 */
internal class CreditsPage(val entries: List<CreditEntry>, val rawCount: Int, val lastRawId: String?)
