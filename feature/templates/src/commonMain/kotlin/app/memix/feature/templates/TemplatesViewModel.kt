package app.memix.feature.templates

import androidx.lifecycle.viewModelScope
import app.memix.core.domain.AppError
import app.memix.core.domain.HiddenToolsUseCase
import app.memix.core.domain.Outcome
import app.memix.core.domain.SwitchableTool
import app.memix.core.domain.region.ObserveRegionUseCase
import app.memix.core.domain.template.LogTemplateWebSearchUseCase
import app.memix.core.domain.template.FoundTemplates
import app.memix.core.domain.template.LoadTemplateFeedPageUseCase
import app.memix.core.domain.template.LogTemplateOpenUseCase
import app.memix.core.domain.template.ObserveTemplateCategoriesUseCase
import app.memix.core.domain.template.ObserveTemplateFeedUseCase
import app.memix.core.domain.template.OpenReadyTemplateUseCase
import app.memix.core.domain.template.ReadyTemplatePosters
import app.memix.core.domain.template.RefreshTemplateCategoriesUseCase
import app.memix.core.domain.template.SearchTemplatesUseCase
import app.memix.core.model.Region
import app.memix.core.model.catalog.isCollection
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateFeed
import app.memix.core.model.template.TemplateFeedContent
import app.memix.core.model.template.TemplateSide
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * The Templates tab (spec P4-05). Every list shows from the phone's copy at once and the network refreshes it behind (offline
 * works from the copy). Two feeds run at a time: the side's Trending, which decides whether the Trending chip exists and opens
 * first, and the feed of the chip that is selected (All or a category). While something is typed in the search box, the grid shows what the search found
 * on both sides instead (L-28).
 */
class TemplatesViewModel(
    private val observeCategories: ObserveTemplateCategoriesUseCase,
    private val refreshCategories: RefreshTemplateCategoriesUseCase,
    private val observeFeed: ObserveTemplateFeedUseCase,
    private val loadFeedPage: LoadTemplateFeedPageUseCase,
    private val observeRegion: ObserveRegionUseCase,
    private val logTemplateOpen: LogTemplateOpenUseCase,
    private val openReady: OpenReadyTemplateUseCase,
    private val searchTemplates: SearchTemplatesUseCase,
    private val logWebSearch: LogTemplateWebSearchUseCase,
    private val hiddenTools: HiddenToolsUseCase,
    val posters: ReadyTemplatePosters,
) : MemixViewModel<TemplatesUiState, TemplatesIntent>(TemplatesUiState()) {
    private val mutableEvents = Channel<TemplatesEvent>(Channel.BUFFERED)
    val events: Flow<TemplatesEvent> = mutableEvents.receiveAsFlow()

    private var regionCode: String? = null
    private var regionKnown = false

    /** The side being looked through; a search has its own ([searchSide]) and comes back to this one. */
    private var side = TemplateSide.PHOTO

    /** The chip picked on each side during this visit (spec: the last choice is remembered). */
    private val pickedChips = mutableMapOf<TemplateSide, TemplateChip>()
    private var categories: List<TemplateCategory> = emptyList()

    private var trending = TemplateFeedContent.NotLoaded
    private var trendingSettled = false
    private var trendingOffline = false
    private var trendingJob: Job? = null
    private var categoriesJob: Job? = null

    /** The side's All list, always watched, so a category chip with no template on this side can be left out. */
    private var everything = TemplateFeedContent.NotLoaded
    private var everythingSettled = false
    private var everythingJob: Job? = null

    private var activeFeed: TemplateFeed.Latest? = null
    private var latest = TemplateFeedContent.NotLoaded
    private var latestFailure: AppError? = null
    private var latestOffline = false
    private var placeholdersDue = false
    private var loadingMore = false
    private var moreFailed = false
    private var feedJob: Job? = null
    private var moreJob: Job? = null
    private var lastResultCount: Int? = null
    private var opening: Job? = null

    private var found: FoundTemplates? = null
    private var searchJob: Job? = null
    /** The side tapped during this search; null: the one with results. */
    private var searchSide: TemplateSide? = null
    private var searchChip: TemplateChip = TemplateChip.All

    init {
        viewModelScope.launch { observeRegion().collect(::regionChanged) }
        viewModelScope.launch {
            val canSearch = SwitchableTool.PICTURE_SEARCH !in hiddenTools()
            updateState { it.copy(canSearchPictures = canSearch) }
        }
    }

    override fun onIntent(intent: TemplatesIntent) {
        when (intent) {
            is TemplatesIntent.SelectSide -> if (state.value.searching) filterSearch(intent.side, TemplateChip.All) else selectSide(intent.side)
            is TemplatesIntent.SelectChip -> if (state.value.searching) filterSearch(state.value.side, intent.chip) else selectChip(intent.chip)
            is TemplatesIntent.QueryChanged -> search(intent.query)
            TemplatesIntent.FindOnline -> openPictureSearch()
            is TemplatesIntent.OpenTemplate -> openTemplate(intent.id, intent.languageCode)
            TemplatesIntent.LoadMore -> loadMore(afterFailure = false)
            TemplatesIntent.RetryMore -> loadMore(afterFailure = true)
            TemplatesIntent.Retry -> showSide(force = true)
        }
    }

    // ---- Side, chips and region ----

    private fun regionChanged(region: Region) {
        val code = (region as? Region.Country)?.code
        if (regionKnown && code == regionCode) return
        regionCode = code
        regionKnown = true
        showSide(force = false)
    }

    private fun selectSide(side: TemplateSide) {
        if (side == this.side) return
        this.side = side
        showSide(force = false)
    }

    private fun selectChip(chip: TemplateChip) {
        if (pickedChips[side] == chip || (pickedChips[side] == null && chip == effectiveChip())) return
        pickedChips[side] = chip
        lastResultCount = null
        updateState { it.copy(scrollResets = it.scrollResets + 1) }
        ensureFeed()
        render()
    }

    /** Starts the side over: its categories and Trending come from the phone at once, then the network refreshes them. */
    private fun showSide(force: Boolean) {
        if (!regionKnown) return
        val side = side
        categoriesJob?.cancel()
        trendingJob?.cancel()
        everythingJob?.cancel()
        feedJob?.cancel()
        moreJob?.cancel()
        categories = emptyList()
        trending = TemplateFeedContent.NotLoaded
        trendingSettled = false
        trendingOffline = false
        everything = TemplateFeedContent.NotLoaded
        everythingSettled = false
        activeFeed = null
        resetLatest()
        lastResultCount = null
        updateState { it.copy(scrollResets = it.scrollResets + 1) }
        render()
        categoriesJob = viewModelScope.launch {
            launch { observeCategories(side).collect { categories = it; render() } }
            refreshCategories(force)
        }
        val everythingFeed = TemplateFeed.Latest(side, regionCode)
        everythingJob = viewModelScope.launch {
            launch { observeFeed(everythingFeed).collect { everything = it; if (it.loadedPages > 0) everythingSettled = true; render() } }
            loadFeedPage(everythingFeed, pageIndex = 0, force = force)
            // Offline and never saved: no way to know which categories are empty, so they all show.
            everythingSettled = true
            render()
        }
        val trendingFeed = TemplateFeed.Trending(side, regionCode)
        trendingJob = viewModelScope.launch {
            launch {
                observeFeed(trendingFeed).collect {
                    trending = it
                    // A saved list settles the question at once; only a never-saved one waits for the network.
                    if (it.loadedPages > 0) trendingSettled = true
                    ensureFeed()
                    render()
                }
            }
            val result = loadFeedPage(trendingFeed, pageIndex = 0, force = force)
            trendingOffline = (result as? Outcome.Failure)?.error == AppError.Offline
            trendingSettled = true
            ensureFeed()
            render()
        }
    }

    private fun resetLatest() {
        latest = TemplateFeedContent.NotLoaded
        latestFailure = null
        latestOffline = false
        placeholdersDue = false
        loadingMore = false
        moreFailed = false
    }

    /** The chip that is on: the person's pick if it still makes sense, else Trending when it has rows, else All. */
    private fun effectiveChip(): TemplateChip {
        val trendingShows = trending.templates.isNotEmpty()
        return when (val pick = pickedChips[side]) {
            is TemplateChip.Category, TemplateChip.All -> pick
            TemplateChip.Trending, null -> if (trendingShows) TemplateChip.Trending else TemplateChip.All
        }
    }

    // ---- Feeds ----

    /** Makes sure the list of the chip that is on is the one loading; Trending needs none (it is already running). */
    private fun ensureFeed() {
        if (!trendingSettled) return
        val chip = effectiveChip()
        val wanted = when (chip) {
            TemplateChip.Trending -> null
            TemplateChip.All -> TemplateFeed.Latest(side, regionCode)
            is TemplateChip.Category -> TemplateFeed.Latest(side, regionCode, chip.id)
        }
        if (wanted == activeFeed) return
        feedJob?.cancel()
        moreJob?.cancel()
        activeFeed = wanted
        resetLatest()
        if (wanted == null) return
        feedJob = viewModelScope.launch {
            launch {
                delay(PLACEHOLDER_DELAY_MILLIS)
                placeholdersDue = true
                render()
            }
            launch { observeFeed(wanted).collect { latest = it; render() } }
            reloadFirstPage(wanted)
        }
    }

    private suspend fun reloadFirstPage(feed: TemplateFeed.Latest) {
        when (val result = loadFeedPage(feed, pageIndex = 0, force = false)) {
            is Outcome.Success -> {
                latestOffline = false
                latestFailure = null
            }
            is Outcome.Failure -> {
                latestOffline = result.error == AppError.Offline
                if (latest.loadedPages == 0) latestFailure = result.error
            }
        }
        render()
    }

    private fun loadMore(afterFailure: Boolean) {
        val feed = activeFeed ?: return
        if (state.value.searching || loadingMore || latest.loadedPages == 0 || latest.endReached) return
        if (moreFailed && !afterFailure) return
        loadingMore = true
        moreFailed = false
        render()
        moreJob = viewModelScope.launch {
            val result = loadFeedPage(feed, pageIndex = latest.loadedPages, force = false)
            loadingMore = false
            if (result is Outcome.Failure) {
                moreFailed = true
                latestOffline = result.error == AppError.Offline
            }
            render()
        }
    }

    private fun openTemplate(id: String, languageCode: String) {
        // A second tap while the draft is being made would make two.
        if (opening?.isActive == true) return
        val shown = if (state.value.searching) found?.templates.orEmpty() else shownContent().templates
        val template = shown.firstOrNull { it.id == id } ?: return
        logTemplateOpen(template.id, template.kind)
        opening = viewModelScope.launch { mutableEvents.send(openReady.eventFor(template, languageCode)) }
    }

    // ---- Search ----

    private fun search(query: String) {
        updateState { it.copy(query = query, scrollResets = it.scrollResets + 1) }
        searchJob?.cancel()
        searchChip = TemplateChip.All
        if (state.value.searching) {
            // What was found for the word so far stays until the longer one has its answer.
            searchJob = viewModelScope.launch { searchTemplates(query, regionCode).collect { found = it; render() } }
        } else {
            found = null
            searchSide = null
        }
        render()
    }

    private fun filterSearch(side: TemplateSide, chip: TemplateChip) {
        searchSide = side
        searchChip = chip
        updateState { it.copy(scrollResets = it.scrollResets + 1) }
        render()
    }

    private fun openPictureSearch() {
        if (!state.value.canSearchPictures) return
        logWebSearch(found?.templates.orEmpty().size)
        mutableEvents.trySend(TemplatesEvent.Browse(state.value.query.trim().ifEmpty { ANY_MEME }))
    }

    // ---- State ----

    private fun shownContent(): TemplateFeedContent = if (effectiveChip() == TemplateChip.Trending) trending else latest

    private fun renderSearch() {
        val templates = found?.templates.orEmpty()
        val counts = TemplateSide.entries.associateWith { side -> templates.count { it.side == side } }
        val shownSide = searchSide ?: TemplateSide.entries.filter { counts[it] != 0 }.let { if (side in it || it.isEmpty()) side else it.first() }
        val here = templates.filter { it.side == shownSide }
        val present = here.mapTo(HashSet()) { it.categoryId }
        val chips = found?.categories.orEmpty().filter { it.id in present }.map { TemplateChip.Category(it.id, it.name) }
        val chip = searchChip.takeIf { it in chips } ?: TemplateChip.All
        val shown = if (chip is TemplateChip.Category) here.filter { it.categoryId == chip.id } else here
        val settled = found?.state.let { it != null && it != FoundTemplates.State.SEARCHING }
        updateState {
            it.copy(
                side = shownSide,
                counts = counts.toImmutableMap(),
                // One category is no choice.
                chips = if (chips.size > 1) (listOf(TemplateChip.All) + chips).toImmutableList() else persistentListOf(),
                selected = chip,
                body = when {
                    shown.isNotEmpty() -> TemplatesBody.CARDS
                    settled -> TemplatesBody.NOTHING_FOUND
                    else -> TemplatesBody.SEARCHING
                },
                cards = shown.map { template -> template.toCard() }.toImmutableList(),
                offlineLine = found?.state == FoundTemplates.State.OFFLINE,
                footer = TemplatesFooter.NONE,
                resultCount = here.size.takeIf { settled },
            )
        }
    }

    private fun render() {
        if (state.value.searching) return renderSearch()
        val chip = effectiveChip()
        val trendingShown = chip == TemplateChip.Trending
        val content = if (trendingShown) trending else latest
        val offline = if (trendingShown) trendingOffline else latestOffline
        val failure = if (trendingShown) null else latestFailure
        val loaded = content.loadedPages > 0
        val body = when {
            !trendingSettled -> TemplatesBody.WAITING
            loaded && content.templates.isEmpty() -> if (chip == TemplateChip.All) TemplatesBody.EMPTY_CATALOG else TemplatesBody.EMPTY_CATEGORY
            loaded -> TemplatesBody.CARDS
            // A category that was never saved is empty with the offline line; the other lists have nothing to show at all.
            failure == AppError.Offline -> if (chip is TemplateChip.Category) TemplatesBody.EMPTY_CATEGORY else TemplatesBody.OFFLINE
            failure != null -> TemplatesBody.FAILED
            placeholdersDue -> TemplatesBody.PLACEHOLDERS
            else -> TemplatesBody.WAITING
        }
        // Spoken once per chip or side: later pages joining the list say nothing.
        if (loaded && lastResultCount == null) lastResultCount = content.templates.size
        val chips = if (trendingSettled && everythingSettled) chipRow(side).toImmutableList() else persistentListOf()
        val cards = content.templates.map { it.toCard() }.toImmutableList()
        val footer = when {
            loadingMore -> TemplatesFooter.LOADING_MORE
            moreFailed -> TemplatesFooter.MORE_FAILED
            else -> TemplatesFooter.NONE
        }
        val offlineLine = (offline && loaded) || (body == TemplatesBody.EMPTY_CATEGORY && failure == AppError.Offline)
        updateState {
            it.copy(
                side = side,
                counts = persistentMapOf(),
                chips = chips,
                selected = chip,
                body = body,
                cards = cards,
                offlineLine = offlineLine,
                footer = footer,
                resultCount = lastResultCount,
            )
        }
    }

    private fun chipRow(side: TemplateSide): List<TemplateChip> = buildList {
        if (trending.templates.isNotEmpty()) add(TemplateChip.Trending)
        add(TemplateChip.All)
        // A category with no template on this side is left out once the whole All list is known (spec: chips come from the data).
        val present = everything.templates.mapTo(HashSet()) { it.categoryId }
        val allKnown = everything.endReached
        categories.filter { it.isFor(side) && (!allKnown || it.id in present || isCollection(it.id)) }.forEach { add(TemplateChip.Category(it.id, it.name)) }
    }

    private companion object {
        /** Placeholders show only when a first answer takes longer than this (spec P4-05 → States). */
        const val PLACEHOLDER_DELAY_MILLIS = 300L

        /** What the picture search looks for when nothing is typed. */
        const val ANY_MEME = "meme template"
    }
}

/** Where a tapped template goes: a ready one straight to its editor as a new draft, any other to its own screen. */
internal suspend fun OpenReadyTemplateUseCase.eventFor(template: Template, languageCode: String): TemplatesEvent {
    if (!template.isReady) return TemplatesEvent.OpenTemplate(template.id)
    val opened = (this(template, languageCode) as? Outcome.Success)?.value ?: return TemplatesEvent.CouldntOpen
    return TemplatesEvent.OpenEditor(opened.projectId, opened.type)
}
