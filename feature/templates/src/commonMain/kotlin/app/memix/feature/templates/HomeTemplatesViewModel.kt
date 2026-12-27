package app.memix.feature.templates

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.Outcome
import app.memix.core.domain.region.ObserveRegionUseCase
import app.memix.core.domain.template.LoadTemplateFeedPageUseCase
import app.memix.core.domain.template.LogTemplateOpenUseCase
import app.memix.core.domain.template.ObserveTemplateFeedUseCase
import app.memix.core.domain.template.OpenReadyTemplateUseCase
import app.memix.core.domain.template.ReadyTemplatePosters
import app.memix.core.domain.template.ReadyTemplates
import app.memix.core.model.Region
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateFeed
import app.memix.core.model.template.TemplateSide
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Home's "Meme templates" row; with no [cards] the section is not drawn. */
@Immutable
data class HomeTemplatesUiState(val cards: ImmutableList<TemplateCardUi> = persistentListOf())

sealed interface HomeTemplatesIntent {
    /** Home has drawn its first frame; the catalog is not read before that. */
    data object ScreenShown : HomeTemplatesIntent

    data class Opened(val id: String, val languageCode: String) : HomeTemplatesIntent
}

/**
 * Home's "Meme templates" row (L-03): the first [HOME_TEMPLATE_COUNT] templates that trend for the user's region, videos first and photo templates
 * after them, filled up with the app's own (L-25), so the row is there from the first start. The phone's copy shows at once and the network refreshes
 * it behind; a failed refresh says nothing here, because the Templates tab already does.
 */
class HomeTemplatesViewModel(
    private val observeFeed: ObserveTemplateFeedUseCase,
    private val loadFeedPage: LoadTemplateFeedPageUseCase,
    private val observeRegion: ObserveRegionUseCase,
    private val logTemplateOpen: LogTemplateOpenUseCase,
    private val ready: ReadyTemplates,
    private val openReady: OpenReadyTemplateUseCase,
    val posters: ReadyTemplatePosters,
) : MemixViewModel<HomeTemplatesUiState, HomeTemplatesIntent>(HomeTemplatesUiState()) {
    private val mutableEvents = Channel<TemplatesEvent>(Channel.BUFFERED)
    val events: Flow<TemplatesEvent> = mutableEvents.receiveAsFlow()

    private var watching: Job? = null
    private var opening: Job? = null
    private var shown: List<Template> = emptyList()

    override fun onIntent(intent: HomeTemplatesIntent) {
        when (intent) {
            HomeTemplatesIntent.ScreenShown -> watch()
            is HomeTemplatesIntent.Opened -> open(intent.id, intent.languageCode)
        }
    }

    private fun open(id: String, languageCode: String) {
        if (opening?.isActive == true) return
        val template = shown.firstOrNull { it.id == id } ?: return
        logTemplateOpen(template.id, template.kind)
        opening = viewModelScope.launch { mutableEvents.send(openReady.eventFor(template, languageCode)) }
    }

    private fun watch() {
        if (watching != null) return
        watching = viewModelScope.launch {
            var feedJob: Job? = null
            observeRegion().map { region -> (region as? Region.Country)?.code }.distinctUntilChanged().collect { code ->
                feedJob?.cancel()
                feedJob = launch { show(TemplateFeed.Trending(TemplateSide.VIDEO, code), TemplateFeed.Trending(TemplateSide.PHOTO, code)) }
            }
        }
    }

    private suspend fun show(videos: TemplateFeed, photos: TemplateFeed) = coroutineScope {
        val failed = MutableStateFlow(false)
        // Photo templates first: only the words change, the quickest meme there is.
        val own = ready.templates()
        val spare = own.filter { it.side == TemplateSide.PHOTO }.take(HOME_TEMPLATE_COUNT - 1) + own.filter { it.side == TemplateSide.VIDEO }.take(1)
        launch {
            combine(observeFeed(videos), observeFeed(photos), failed) { video, photo, oneFailed ->
                // With nothing saved the row stays as it was until both sides are in or one failed, so cards don't move under a finger.
                val isIn = oneFailed || video.templates.size >= HOME_TEMPLATE_COUNT || (video.loadedPages > 0 && photo.loadedPages > 0)
                if (isIn) (video.templates + photo.templates + spare).take(HOME_TEMPLATE_COUNT) else null
            }
                .filterNotNull()
                .distinctUntilChanged()
                .collect { templates ->
                    shown = templates
                    updateState { HomeTemplatesUiState(templates.map { it.toCard() }.toImmutableList()) }
                }
        }
        val loads = awaitAll(async { loadFeedPage(videos, pageIndex = 0) }, async { loadFeedPage(photos, pageIndex = 0) })
        failed.value = loads.any { it is Outcome.Failure }
    }

    private companion object {
        const val HOME_TEMPLATE_COUNT = 5
    }
}
