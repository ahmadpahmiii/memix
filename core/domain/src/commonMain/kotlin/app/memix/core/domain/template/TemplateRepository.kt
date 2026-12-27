package app.memix.core.domain.template

import app.memix.core.domain.Outcome
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateFeed
import app.memix.core.model.template.TemplateFeedContent
import kotlinx.coroutines.flow.Flow

/** Templates listed per page on every feed. */
const val TEMPLATE_PAGE_SIZE = 30

/**
 * The online template catalog with a copy on the phone, so the Templates tab and a template's preview open at once and work
 * offline (spec P4-05). Implemented in :core:data, in the pattern of [app.memix.core.domain.catalog.SoundCatalogRepository].
 *
 * `observe…` always answers from the phone's copy and never waits for the network. The `load…`/`refresh…` calls go to the
 * network when the copy is older than its refresh time (categories 24 h, pages and trending 6 h, one template 24 h) or when
 * forced, and keep the copy untouched when they fail. Every function is safe to call from the main thread.
 *
 * A template whose preset the app can't read (a newer version, damaged JSON) or whose kind it doesn't know is never listed.
 * Media addresses on [Template] are built from `AppConfig.mediaBaseUrl` each time a row is read.
 */
interface TemplateRepository {
    /** The template categories (every side) in catalog order; empty until the first refresh has ever succeeded. */
    fun observeCategories(): Flow<List<TemplateCategory>>

    /** Refreshes the categories when older than 24 hours, or always when [force]. Fails with Offline when the catalog can't be reached. */
    suspend fun refreshCategories(force: Boolean): Outcome<Unit>

    /** The pages of [feed] saved so far, in feed order; emits again after each load. */
    fun observeFeed(feed: TemplateFeed): Flow<TemplateFeedContent>

    /**
     * Makes page [pageIndex] (0 is the first) of [feed] current. Does nothing when the saved page is under 6 hours old and
     * [force] is false. Loading page N replaces every saved page from N on. Trending is one page; later pages do nothing.
     */
    suspend fun loadFeedPage(feed: TemplateFeed, pageIndex: Int, force: Boolean): Outcome<Unit>

    /**
     * Typo-tolerant search over the whole catalog, both sides, best first, for [regionCode] and global; at most [TEMPLATE_PAGE_SIZE]. Fails with
     * Offline when the catalog can't be reached. The app's own templates are not in it ([SearchTemplatesUseCase] looks through those).
     */
    suspend fun search(query: String, regionCode: String?): Outcome<List<Template>>

    /** One template from the phone's copy; null while the phone has never seen it. Emits again after a refresh. */
    fun observeTemplate(id: String): Flow<Template?>

    /**
     * Refreshes one template when the saved row is older than 24 hours, or always when [force]. Fails with
     * [app.memix.core.domain.AppError.NotFound] when the catalog no longer lists it (the saved copy stays usable) and with
     * Offline when the catalog can't be reached.
     */
    suspend fun refreshTemplate(id: String, force: Boolean): Outcome<Unit>
}
