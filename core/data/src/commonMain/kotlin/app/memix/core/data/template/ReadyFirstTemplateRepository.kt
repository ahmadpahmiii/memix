package app.memix.core.data.template

import app.memix.core.domain.Outcome
import app.memix.core.domain.template.ReadyTemplates
import app.memix.core.domain.template.TemplateRepository
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateFeed
import app.memix.core.model.template.TemplateFeedContent
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * The [catalog] with the app's own templates ([ReadyTemplates], L-25) in front: every list but Trending starts with them, so the Templates tab is full
 * from the first start, offline included. They count as page 0 together with the catalog's first page.
 */
internal class ReadyFirstTemplateRepository(private val catalog: TemplateRepository, private val ready: ReadyTemplates) : TemplateRepository {
    override fun observeCategories(): Flow<List<TemplateCategory>> = flow {
        val own = ready.categories()
        emitAll(catalog.observeCategories().map { (own + it).distinctBy { category -> category.id } })
    }

    override suspend fun refreshCategories(force: Boolean): Outcome<Unit> = catalog.refreshCategories(force)

    override fun observeFeed(feed: TemplateFeed): Flow<TemplateFeedContent> = flow {
        val own = ownIn(feed)
        emitAll(
            catalog.observeFeed(feed).map { content ->
                if (own.isEmpty()) content else content.copy(templates = own + content.templates, loadedPages = max(1, content.loadedPages))
            },
        )
    }

    // Offline at first, the list shows the app's own as page 0; the "next" page is then still the catalog's first.
    override suspend fun loadFeedPage(feed: TemplateFeed, pageIndex: Int, force: Boolean): Outcome<Unit> =
        catalog.loadFeedPage(feed, if (pageIndex == 0) 0 else min(pageIndex, catalog.observeFeed(feed).first().loadedPages), force)

    override suspend fun search(query: String, regionCode: String?): Outcome<List<Template>> = catalog.search(query, regionCode)

    override fun observeTemplate(id: String): Flow<Template?> = flow {
        val own = ready.templates().firstOrNull { it.id == id }
        if (own != null) emit(own) else emitAll(catalog.observeTemplate(id))
    }

    override suspend fun refreshTemplate(id: String, force: Boolean): Outcome<Unit> =
        if (ready.templates().any { it.id == id }) Outcome.Success(Unit) else catalog.refreshTemplate(id, force)

    private suspend fun ownIn(feed: TemplateFeed): List<Template> = when (feed) {
        is TemplateFeed.Trending -> emptyList()
        is TemplateFeed.Latest -> ready.templates().filter { it.side == feed.side && (feed.categoryId == null || it.categoryId == feed.categoryId) }
    }
}
