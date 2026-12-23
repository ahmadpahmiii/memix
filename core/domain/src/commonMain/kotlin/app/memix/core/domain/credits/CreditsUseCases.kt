package app.memix.core.domain.credits

import app.memix.core.model.credits.CreditEntry
import app.memix.core.model.credits.CreditSection
import app.memix.core.model.credits.NoticeKind
import app.memix.core.model.credits.NoticeSummary
import app.memix.core.model.credits.NoticeText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** The copy of a credits list saved on this phone; null when there is none. */
class ReadSavedCreditsUseCase(private val repository: CreditsRepository) {
    suspend operator fun invoke(section: CreditSection): List<CreditEntry>? = repository.saved(section)
}

/** Reads the live list from the catalog; see [CreditsRepository.refresh]. */
class RefreshCreditsUseCase(private val repository: CreditsRepository) {
    operator fun invoke(section: CreditSection): Flow<CreditsRefresh> = repository.refresh(section)
}

/**
 * The rows to show: sorted A to Z by title in [language] (English when a title has none), narrowed to those whose title or
 * credit contains [query], and turned into the screen's row type by [toRow]. All of it runs on a background dispatcher, because a
 * list can have thousands of rows.
 */
class ArrangeCreditsUseCase(private val default: CoroutineDispatcher) {
    suspend operator fun <R> invoke(entries: List<CreditEntry>, language: String, query: String, toRow: (CreditEntry) -> R): List<R> =
        withContext(default) {
            val needle = query.trim()
            entries
                .filter { needle.isEmpty() || it.matches(needle, language) }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title.inLanguage(language) })
                .map(toRow)
        }

    private fun CreditEntry.matches(needle: String, language: String): Boolean =
        title.inLanguage(language).contains(needle, ignoreCase = true) || credit.contains(needle, ignoreCase = true)
}

/** The Fonts or Open-source software list. */
class ListLicenseNoticesUseCase(private val notices: LicenseNotices, private val io: CoroutineDispatcher) {
    suspend operator fun invoke(kind: NoticeKind): List<NoticeSummary> = withContext(io) { notices.list(kind) }
}

/** The text page of one font or library. */
class ReadLicenseTextUseCase(private val notices: LicenseNotices, private val io: CoroutineDispatcher) {
    suspend operator fun invoke(kind: NoticeKind, id: String): NoticeText? = withContext(io) { notices.text(kind, id) }
}
