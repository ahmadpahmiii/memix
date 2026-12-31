package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.hub.HubProfile
import app.memix.core.domain.hub.HubProfileUseCase
import app.memix.core.domain.hub.MyHubComment
import app.memix.core.domain.hub.MyHubPost
import app.memix.core.domain.hub.MyHubPostsUseCase
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Immutable
sealed interface HubDelete {
    data class One(val postId: String) : HubDelete

    data class Comment(val commentId: String) : HubDelete

    data object Everything : HubDelete
}

@Immutable
data class MyHubUiState(
    val status: HubFeedStatus = HubFeedStatus.LOADING,
    val posts: ImmutableList<MyHubPost> = persistentListOf(),
    val comments: ImmutableList<MyHubComment> = persistentListOf(),
    /** This phone took part, so there is something to delete even without posts. */
    val hasAny: Boolean = false,
    /** The question that is up. */
    val confirm: HubDelete? = null,
    val deleting: Boolean = false,
    val toast: HubToast? = null,
    val profile: HubProfile? = null,
    /** Only where the hub is open; My memes itself works while it is shut, too. */
    val showsProfile: Boolean = false,
)

sealed interface MyHubIntent {
    data object TryAgain : MyHubIntent
    data class AllowVersions(val postId: String, val allow: Boolean) : MyHubIntent
    data class AskDelete(val what: HubDelete) : MyHubIntent
    data object Delete : MyHubIntent
    data object Cancel : MyHubIntent
}

/** My memes: how others see the user (L-77), what became of each meme, and taking them back. It works while the hub is shut, too (spec L-73 → My memes). */
class MyHubViewModel(private val mine: MyHubPostsUseCase, private val profiles: HubProfileUseCase) : MemixViewModel<MyHubUiState, MyHubIntent>(MyHubUiState()) {
    private var loading: Job? = null
    private var toastJob: Job? = null

    init {
        load()
        viewModelScope.launch { profiles.observeWithHub().collect { (profile, hasHub) -> updateState { it.copy(profile = profile, showsProfile = hasHub) } } }
        viewModelScope.launch { profiles.refresh() }
    }

    override fun onIntent(intent: MyHubIntent) {
        when (intent) {
            MyHubIntent.TryAgain -> load()
            is MyHubIntent.AllowVersions -> allowVersions(intent.postId, intent.allow)
            is MyHubIntent.AskDelete -> updateState { it.copy(confirm = intent.what) }
            MyHubIntent.Delete -> delete()
            MyHubIntent.Cancel -> updateState { if (it.deleting) it else it.copy(confirm = null) }
        }
    }

    private fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            updateState { it.copy(status = HubFeedStatus.LOADING) }
            val hasAny = mine.hasAny()
            when (val read = mine.all()) {
                is Outcome.Success -> updateState { it.copy(status = HubFeedStatus.READY, posts = read.value.posts.toImmutableList(), comments = read.value.comments.toImmutableList(), hasAny = hasAny) }
                is Outcome.Failure -> updateState { it.copy(status = HubFeedStatus.FAILED, hasAny = hasAny) }
            }
        }
    }

    // The switch moves at once, and back when the server didn't take it.
    private fun allowVersions(postId: String, allow: Boolean) {
        setVersions(postId, allow)
        viewModelScope.launch {
            val result = mine.allowVersions(postId, allow)
            if (result is Outcome.Failure) {
                setVersions(postId, !allow)
                say(result.error)
            }
        }
    }

    private fun setVersions(postId: String, allow: Boolean) = updateState { shown ->
        shown.copy(posts = shown.posts.map { if (it.post.id == postId) it.copy(post = it.post.copy(allowsVersions = allow)) else it }.toImmutableList())
    }

    private fun delete() {
        val what = state.value.confirm ?: return
        if (state.value.deleting) return
        updateState { it.copy(deleting = true) }
        viewModelScope.launch {
            val result = when (what) {
                is HubDelete.One -> mine.delete(what.postId)
                is HubDelete.Comment -> mine.deleteComment(what.commentId)
                HubDelete.Everything -> mine.deleteEverything()
            }
            updateState { it.copy(deleting = false, confirm = null) }
            when (result) {
                is Outcome.Failure -> say(result.error)
                is Outcome.Success -> updateState { shown ->
                    when (what) {
                        // A deleted meme takes what was said under it along; the user's own comments there may be among them.
                        is HubDelete.One -> shown.copy(
                            posts = shown.posts.filterNot { it.post.id == what.postId }.toImmutableList(),
                            comments = shown.comments.filterNot { it.comment.postId == what.postId }.toImmutableList(),
                        )
                        is HubDelete.Comment -> shown.copy(comments = shown.comments.filterNot { it.comment.id == what.commentId }.toImmutableList())
                        HubDelete.Everything -> shown.copy(posts = persistentListOf(), comments = persistentListOf(), hasAny = false)
                    }
                }
            }
        }
    }

    private fun say(error: AppError) {
        updateState { it.copy(toast = if (error == AppError.Offline) HubToast.OFFLINE else HubToast.FAILED) }
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(TOAST_MILLIS)
            updateState { it.copy(toast = null) }
        }
    }

    private companion object {
        const val TOAST_MILLIS = 6_000L
    }
}
