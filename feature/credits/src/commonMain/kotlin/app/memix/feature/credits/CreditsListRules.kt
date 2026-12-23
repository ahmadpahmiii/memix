package app.memix.feature.credits

import app.memix.core.domain.AppError
import app.memix.core.model.credits.CreditEntry

/** Everything a catalog list is drawn from, in one value so a change redraws once. */
internal data class CreditsInputs(
    /** The rows to show, saved or live; null until something has been read. */
    val entries: List<CreditEntry>? = null,
    /** [entries] is the phone's saved copy, not the live list. */
    val fromSavedCopy: Boolean = false,
    val refreshing: Boolean = true,
    val failure: AppError? = null,
    val query: String = "",
    val language: String = "en",
)

/** The strips and footers of a list; each is a different statement to the reader, so each has its own condition. */
internal data class CreditsNotices(
    /** "You're offline. Showing the list saved on this phone." Only when the rows on screen really are the saved copy. */
    val offlineStrip: Boolean,
    /** "Couldn't refresh the list. Showing the one saved on this phone." The saved copy shows and the failure was not the connection. */
    val staleOtherStrip: Boolean,
    val loadingMore: Boolean,
    /** A live list that stopped part-way: the footer offers Try again. */
    val pageFailed: Boolean,
)

internal fun CreditsInputs.notices(): CreditsNotices {
    val savedCopyShowing = entries != null && fromSavedCopy
    val livePartial = entries != null && !fromSavedCopy
    val offline = failure is AppError.Offline
    return CreditsNotices(
        offlineStrip = savedCopyShowing && offline,
        staleOtherStrip = savedCopyShowing && failure != null && !offline,
        loadingMore = livePartial && refreshing,
        pageFailed = livePartial && failure != null,
    )
}

internal fun CreditsInputs.phase(): CreditsPhase = when {
    entries == null && failure != null -> CreditsPhase.Failed(offline = failure is AppError.Offline)
    entries == null -> CreditsPhase.Loading
    // A saved list with no rows may be out of date: wait for the live answer before saying nothing needs a credit.
    entries.isEmpty() && refreshing -> CreditsPhase.Loading
    entries.isEmpty() -> CreditsPhase.Empty
    else -> CreditsPhase.Ready
}
