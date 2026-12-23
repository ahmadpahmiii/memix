package app.memix.core.domain.credits

import app.memix.core.domain.AppError
import app.memix.core.model.credits.CreditEntry
import app.memix.core.model.credits.CreditSection
import kotlinx.coroutines.flow.Flow

/**
 * The credits of every active catalog item that asks for one (spec P5-07). The catalog is read online; the last complete list is
 * kept on the phone, so the screen shows it at once and offline.
 */
interface CreditsRepository {
    /** The last complete list saved for [section] (empty when the catalog had none), or null when this phone never saved one. Not ordered. */
    suspend fun saved(section: CreditSection): List<CreditEntry>?

    /**
     * Reads the whole list from the catalog page by page. Each [CreditsRefresh.Loaded] holds everything read so far; the last one
     * has `isComplete` and has been saved. A failure is the last item: the saved copy is left as it was. Cancelling is safe.
     */
    fun refresh(section: CreditSection): Flow<CreditsRefresh>
}

sealed interface CreditsRefresh {
    data class Loaded(val entries: List<CreditEntry>, val isComplete: Boolean) : CreditsRefresh

    /** [AppError.Offline] when the catalog could not be reached, else unexpected. */
    data class Failed(val error: AppError) : CreditsRefresh
}
