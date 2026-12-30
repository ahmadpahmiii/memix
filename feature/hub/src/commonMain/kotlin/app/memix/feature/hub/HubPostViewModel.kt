package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.drafts.DescribeEditTimeUseCase
import app.memix.core.domain.hub.BrowseHubUseCase
import app.memix.core.domain.hub.HubAgeUseCase
import app.memix.core.domain.hub.HubReactionsUseCase
import app.memix.core.domain.hub.MakeHubVersionUseCase
import app.memix.core.domain.hub.ShareHubPostUseCase
import app.memix.core.domain.hub.isLeftOut
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class HubPostScreenStatus { LOADING, READY, GONE, FAILED }

@Immutable
data class HubPostUiState(
    val status: HubPostScreenStatus = HubPostScreenStatus.LOADING,
    val card: HubPostUi? = null,
    /** Null: they couldn't be read, so the screen says nothing about them. */
    val versions: ImmutableList<HubPostUi>? = persistentListOf(),
)

sealed interface HubPostIntent {
    data object TryAgain : HubPostIntent
    data class Do(val action: HubAction) : HubPostIntent
}

/** One post on its own screen, with the versions people made of it (spec L-73 → The post's own screen). */
class HubPostViewModel(
    private val postId: String,
    private val browse: BrowseHubUseCase,
    describeTime: DescribeEditTimeUseCase,
    reactions: HubReactionsUseCase,
    age: HubAgeUseCase,
    makeVersion: MakeHubVersionUseCase,
    sharePost: ShareHubPostUseCase,
) : MemixViewModel<HubPostUiState, HubPostIntent>(HubPostUiState()) {
    val actions = HubActions(viewModelScope, reactions, age, makeVersion, sharePost)
    private val cards = HubPostCards(describeTime)
    private var loading: Job? = null

    init {
        browse.viewed()
        load()
    }

    override fun onIntent(intent: HubPostIntent) {
        when (intent) {
            HubPostIntent.TryAgain -> load()
            is HubPostIntent.Do -> actions.on(intent.action)
        }
    }

    private fun load() {
        loading?.cancel()
        updateState { HubPostUiState() }
        loading = viewModelScope.launch {
            val versionsRead = async { browse.versionsOf(postId) }
            val post = when (val read = browse.post(postId)) {
                is Outcome.Success -> read.value
                is Outcome.Failure -> {
                    versionsRead.cancel()
                    return@launch updateState { it.copy(status = if (read.error == AppError.NotFound) HubPostScreenStatus.GONE else HubPostScreenStatus.FAILED) }
                }
            }
            val versions = (versionsRead.await() as? Outcome.Success)?.value
            val authorId = browse.authorId()
            val laughedBefore = browse.observeLaughs().first()
            combine(browse.observeLeftOut(), browse.observeLaughs()) { hidden, laughed ->
                HubPostUiState(
                    // Hidden, reported or blocked just now: out of sight here too. Undo brings it back.
                    status = if (post.isLeftOut(hidden)) HubPostScreenStatus.GONE else HubPostScreenStatus.READY,
                    card = cards.of(listOf(post), laughedBefore, laughed, authorId).single(),
                    versions = versions?.let { all -> cards.of(all.filterNot { it.isLeftOut(hidden) }, laughedBefore, laughed, authorId).toImmutableList() },
                )
            }.collect { shown -> updateState { shown } }
        }
    }
}
