package app.memix.core.domain.credits

import app.memix.core.model.credits.NoticeKind
import app.memix.core.model.credits.NoticeSummary
import app.memix.core.model.credits.NoticeText

/**
 * The fonts and software lists, written at build time from the dependency graph and the bundled font files (TECHNICAL_DESIGN ->
 * Credits and licenses). Always offline. Reads files: call from a background dispatcher.
 */
interface LicenseNotices {
    /** The rows of [kind], sorted A to Z by name; empty when the build carries none (iOS until P7-08). */
    suspend fun list(kind: NoticeKind): List<NoticeSummary>

    /** The text page of one row, or null when [id] is not in the list. */
    suspend fun text(kind: NoticeKind, id: String): NoticeText?
}
