package app.memix.core.domain.template

import app.memix.core.domain.Outcome
import app.memix.core.domain.community.HiddenItems
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateFeed
import app.memix.core.model.template.TemplateFeedContent
import app.memix.core.model.template.TemplateSide
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** The category chips of one side (Video or Photo) from the phone's copy. */
class ObserveTemplateCategoriesUseCase(private val repository: TemplateRepository) {
    operator fun invoke(side: TemplateSide): Flow<List<TemplateCategory>> =
        repository.observeCategories().map { categories -> categories.filter { it.isFor(side) } }
}

/** Refreshes the category chips when they are stale; [force] is the pull-to-refresh or "Try again". */
class RefreshTemplateCategoriesUseCase(private val repository: TemplateRepository) {
    suspend operator fun invoke(force: Boolean = false): Outcome<Unit> = repository.refreshCategories(force)
}

/** One Templates-tab list (Trending, All or a category, Video or Photo side) from the phone's copy, without the hidden ones (L-71); shows at once, offline included. */
class ObserveTemplateFeedUseCase(private val repository: TemplateRepository, private val hidden: HiddenItems) {
    operator fun invoke(feed: TemplateFeed): Flow<TemplateFeedContent> =
        repository.observeFeed(feed).combine(hidden.observe()) { content, ids -> content.copy(templates = content.templates.filterNot { it.id in ids }) }
}

/** Brings one page of a feed up to date from the network; see [TemplateRepository.loadFeedPage]. */
class LoadTemplateFeedPageUseCase(private val repository: TemplateRepository) {
    suspend operator fun invoke(feed: TemplateFeed, pageIndex: Int, force: Boolean = false): Outcome<Unit> =
        repository.loadFeedPage(feed, pageIndex, force)
}

/** One template for the Template screen, from the phone's copy; null while the phone has never seen it. */
class ObserveTemplateUseCase(private val repository: TemplateRepository) {
    operator fun invoke(id: String): Flow<Template?> = repository.observeTemplate(id)
}

/** Refreshes one template's row (24 h rule); the saved copy stays in use when this fails. */
class RefreshTemplateUseCase(private val repository: TemplateRepository) {
    suspend operator fun invoke(id: String, force: Boolean = false): Outcome<Unit> = repository.refreshTemplate(id, force)
}

/** Gets the files of a template onto the phone for Open in editor: ready at once when they are there, else a download with its progress. */
class PrepareTemplateAssetsUseCase(private val assets: TemplateAssets) {
    operator fun invoke(template: Template): Flow<TemplateAssetsState> = assets.prepare(template)
}
