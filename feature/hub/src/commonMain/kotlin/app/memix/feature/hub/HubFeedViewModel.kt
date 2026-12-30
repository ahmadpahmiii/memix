package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.Outcome
import app.memix.core.domain.drafts.DescribeEditTimeUseCase
import app.memix.core.domain.hub.BrowseHubUseCase
import app.memix.core.domain.hub.HubAgeUseCase
import app.memix.core.domain.hub.HubOpenUseCase
import app.memix.core.domain.hub.HubReactionsUseCase
import app.memix.core.domain.hub.HubSort
import app.memix.core.domain.hub.MakeHubVersionUseCase
import app.memix.core.domain.hub.ShareHubPostUseCase
import app.memix.core.domain.hub.isLeftOut
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Home's "Memes from people" row; with no [cards] it isn't drawn. */
@Immutable
data class HomeHubUiState(val cards: ImmutableList<HubPostUi> = persistentListOf())

sealed interface HomeHubIntent {
    /** Home has drawn its first frame; nothing is asked of the server before that. */
    data class ScreenShown(val language: String) : HomeHubIntent
}

class HomeHubViewModel(
    private val hubOpen: HubOpenUseCase,
    private val browse: BrowseHubUseCase,
    describeTime: DescribeEditTimeUseCase,
) : MemixViewModel<HomeHubUiState, HomeHubIntent>(HomeHubUiState()) {
    private val cards = HubPostCards(describeTime)
    private var watching: Job? = null

    override fun onIntent(intent: HomeHubIntent) = when (intent) {
        is HomeHubIntent.ScreenShown -> watch(intent.language)
    }

    private fun watch(language: String) {
        if (watching != null) return
        watching = viewModelScope.launch {
            launch { hubOpen.refresh() }
            hubOpen().collectLatest { open ->
                val posts = if (open) (browse.feed(HubSort.HOT, language) as? Outcome.Success)?.value?.posts.orEmpty() else emptyList()
                val shown = posts.filter { it.pictureUrl != null }
                browse.observeLeftOut().collect { hidden ->
                    val row = cards.of(shown.filterNot { it.isLeftOut(hidden) }.take(CARDS), emptySet(), emptySet(), authorId = null)
                    updateState { HomeHubUiState(row.toImmutableList()) }
                }
            }
        }
    }

    private companion object {
        const val CARDS = 6
    }
}

enum class HubFeedStatus { LOADING, READY, FAILED }

@Immutable
data class HubFeedUiState(
    val sort: HubSort = HubSort.HOT,
    val status: HubFeedStatus = HubFeedStatus.LOADING,
    val cards: ImmutableList<HubPostUi> = persistentListOf(),
    /** The phone is offline and shows what it loaded last. */
    val isSaved: Boolean = false,
)

sealed interface HubFeedIntent {
    data class Shown(val language: String) : HubFeedIntent
    data class Sort(val sort: HubSort) : HubFeedIntent
    data object TryAgain : HubFeedIntent
    data class Do(val action: HubAction) : HubFeedIntent
}

/** The Memes screen: one list that ends (spec L-73 → Memes). */
class HubFeedViewModel(
    private val browse: BrowseHubUseCase,
    describeTime: DescribeEditTimeUseCase,
    reactions: HubReactionsUseCase,
    age: HubAgeUseCase,
    makeVersion: MakeHubVersionUseCase,
    sharePost: ShareHubPostUseCase,
) : MemixViewModel<HubFeedUiState, HubFeedIntent>(HubFeedUiState()) {
    val actions = HubActions(viewModelScope, reactions, age, makeVersion, sharePost)
    private val cards = HubPostCards(describeTime)
    private var language: String? = null
    private var loading: Job? = null

    override fun onIntent(intent: HubFeedIntent) {
        when (intent) {
            is HubFeedIntent.Shown -> if (language != intent.language) {
                if (language == null) browse.opened()
                language = intent.language
                load()
            }
            is HubFeedIntent.Sort -> {
                updateState { it.copy(sort = intent.sort) }
                load()
            }
            HubFeedIntent.TryAgain -> load()
            is HubFeedIntent.Do -> actions.on(intent.action)
        }
    }

    private fun load() {
        val spoken = language ?: return
        loading?.cancel()
        updateState { it.copy(status = HubFeedStatus.LOADING, cards = persistentListOf(), isSaved = false) }
        loading = viewModelScope.launch {
            val feed = (browse.feed(state.value.sort, spoken) as? Outcome.Success)?.value ?: return@launch updateState { it.copy(status = HubFeedStatus.FAILED) }
            val authorId = browse.authorId()
            val laughedBefore = browse.observeLaughs().first()
            combine(browse.observeLeftOut(), browse.observeLaughs()) { hidden, laughed ->
                cards.of(feed.posts.filterNot { it.isLeftOut(hidden) }, laughedBefore, laughed, authorId)
            }.collect { shown -> updateState { it.copy(status = HubFeedStatus.READY, cards = shown.toImmutableList(), isSaved = feed.isSaved) } }
        }
    }
}
