package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.drafts.DescribeEditTimeUseCase
import app.memix.core.domain.drafts.EditedTime
import app.memix.core.domain.hub.BrowseHubUseCase
import app.memix.core.domain.hub.HUB_READY_REPLIES
import app.memix.core.domain.hub.HubComment
import app.memix.core.domain.hub.HubCommentResult
import app.memix.core.domain.hub.HubCommentText
import app.memix.core.domain.hub.HubCommentsUseCase
import app.memix.core.domain.hub.HubName
import app.memix.core.domain.hub.HubPerson
import app.memix.core.domain.hub.hubCommentHasContact
import app.memix.core.domain.hub.isLeftOut
import app.memix.core.domain.template.OpenTemplatePreviewUseCase
import app.memix.core.domain.template.TemplatePreviewPlayer
import app.memix.core.ui.MemixViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HubPostScreenStatus { LOADING, READY, GONE, FAILED }

/** One comment as the list shows it. [isWaiting]: only its writer sees it, until the owner looked at it. */
@Immutable
data class HubCommentUi(val comment: HubComment, val isMine: Boolean, val isWaiting: Boolean, val time: EditedTime)

@Immutable
data class HubTalkUiState(
    /** Null: they couldn't be read, so the screen says nothing about them. */
    val comments: ImmutableList<HubCommentUi>? = persistentListOf(),
    /** The made-up name the user comments by, unless they have a username: then as [person]. */
    val name: HubName? = null,
    val person: HubPerson? = null,
    val sending: Boolean = false,
    /** What the user wrote has a link, an address or a number in it. */
    val hasContact: Boolean = false,
    /** Counts the comments sent from this screen, so the field empties after each. */
    val sentCount: Int = 0,
)

@Immutable
data class HubPostUiState(
    val status: HubPostScreenStatus = HubPostScreenStatus.LOADING,
    val card: HubPostUi? = null,
    /** Null: they couldn't be read, so the screen says nothing about them. */
    val versions: ImmutableList<HubPostUi>? = persistentListOf(),
    val answers: ImmutableList<HubPostUi> = persistentListOf(),
)

sealed interface HubPostIntent {
    data object TryAgain : HubPostIntent
    data class Do(val action: HubAction) : HubPostIntent

    /** Plays the video from its start, or pauses and goes on. */
    data object TogglePlay : HubPostIntent

    /** The screen is covered or the app is away. */
    data object StopVideo : HubPostIntent
    data class Comment(val text: HubCommentText, val language: String) : HubPostIntent

    /** The words in the field changed. */
    data object CommentEdited : HubPostIntent
}

/** One post on its own screen (spec L-74 → The post's own screen): its video, what people say under it, and the versions and answers they made. */
class HubPostViewModel(
    private val postId: String,
    private val browse: BrowseHubUseCase,
    private val comments: HubCommentsUseCase,
    private val openVideo: OpenTemplatePreviewUseCase,
    describeTime: DescribeEditTimeUseCase,
    actionCases: HubActionCases,
) : MemixViewModel<HubPostUiState, HubPostIntent>(HubPostUiState()) {
    val actions = HubActions(viewModelScope, actionCases)
    private val cards = HubPostCards(describeTime)
    private var loading: Job? = null

    private val mutablePlayer = MutableStateFlow<TemplatePreviewPlayer?>(null)

    /** The video's player from the first tap on; closed when the screen is left. */
    val player: StateFlow<TemplatePreviewPlayer?> = mutablePlayer.asStateFlow()

    private val mutableTalk = MutableStateFlow(HubTalkUiState())
    val talk: StateFlow<HubTalkUiState> = mutableTalk.asStateFlow()

    /** What the server has, and what this screen sent since. */
    private val read = MutableStateFlow<List<HubComment>?>(emptyList())
    private val sent = MutableStateFlow<List<HubComment>>(emptyList())

    init {
        addCloseable(AutoCloseable { stopVideo() })
        browse.viewed()
        load()
        viewModelScope.launch {
            combine(read, sent, browse.observeLeftOut()) { all, own, hidden -> rowsOf(all, own, hidden) }
                .collect { rows -> mutableTalk.update { it.copy(comments = rows) } }
        }
        viewModelScope.launch {
            val name = comments.name()
            mutableTalk.update { it.copy(name = name) }
        }
        viewModelScope.launch { comments.observePerson().collect { person -> mutableTalk.update { it.copy(person = person) } } }
    }

    override fun onIntent(intent: HubPostIntent) {
        when (intent) {
            HubPostIntent.TryAgain -> load()
            is HubPostIntent.Do -> actions.on(intent.action)
            HubPostIntent.TogglePlay -> togglePlay()
            HubPostIntent.StopVideo -> stopVideo()
            is HubPostIntent.Comment -> comment(intent.text, intent.language)
            HubPostIntent.CommentEdited -> mutableTalk.update { it.copy(hasContact = false) }
        }
    }

    private fun load() {
        loading?.cancel()
        updateState { HubPostUiState() }
        loading = viewModelScope.launch {
            val madeRead = async { browse.madeFrom(postId) }
            launch { readComments() }
            val post = when (val answer = browse.post(postId)) {
                is Outcome.Success -> answer.value
                is Outcome.Failure -> {
                    madeRead.cancel()
                    return@launch updateState { it.copy(status = if (answer.error == AppError.NotFound) HubPostScreenStatus.GONE else HubPostScreenStatus.FAILED) }
                }
            }
            val made = (madeRead.await() as? Outcome.Success)?.value
            val authorId = browse.authorId()
            val reactedBefore = browse.observeReactions().first()
            combine(browse.observeLeftOut(), browse.observeReactions()) { hidden, reacted ->
                val shown = made?.let { all -> cards.of(all.filterNot { it.isLeftOut(hidden) }, reactedBefore, reacted, authorId) }
                HubPostUiState(
                    // Hidden, reported or blocked just now: out of sight here too. Undo brings it back.
                    status = if (post.isLeftOut(hidden)) HubPostScreenStatus.GONE else HubPostScreenStatus.READY,
                    card = cards.of(listOf(post), reactedBefore, reacted, authorId).single(),
                    versions = shown?.filterNot { it.post.isAnswer }?.toImmutableList(),
                    answers = shown.orEmpty().filter { it.post.isAnswer }.toImmutableList(),
                )
            }.collect { shown -> updateState { shown } }
        }
    }

    // ---- What people say ----

    private suspend fun readComments() {
        read.value = (comments.on(postId) as? Outcome.Success)?.value
    }

    private suspend fun rowsOf(all: List<HubComment>?, own: List<HubComment>, hidden: Set<String>): ImmutableList<HubCommentUi>? {
        if (all == null && own.isEmpty()) return null
        val authorId = browse.authorId()
        val ownIds = own.mapTo(HashSet()) { it.id }
        return (own + all.orEmpty().filterNot { it.id in ownIds })
            // One of the ready-made replies of a newer app has no words here.
            .filter { !it.isLeftOut(hidden) && (it.words != null || (it.ready ?: -1) in 0 until HUB_READY_REPLIES) }
            .map { HubCommentUi(it, isMine = it.id in ownIds || it.authorId == authorId, isWaiting = it.id in ownIds && it.words != null, cards.timeOf(it.postedAtMs)) }
            .toImmutableList()
    }

    private fun comment(text: HubCommentText, language: String) {
        if (talk.value.sending) return
        val clean = if (text is HubCommentText.Words) HubCommentText.Words(text.text.trim()) else text
        if (clean is HubCommentText.Words) {
            if (clean.text.isEmpty()) return
            if (hubCommentHasContact(clean.text)) return mutableTalk.update { it.copy(hasContact = true) }
        }
        mutableTalk.update { it.copy(sending = true, hasContact = false) }
        viewModelScope.launch {
            try {
                actions.ifOldEnough { send(clean, language) }
            } finally {
                mutableTalk.update { it.copy(sending = false) }
            }
        }
    }

    private suspend fun send(text: HubCommentText, language: String) {
        // Also when it waited for the age question.
        mutableTalk.update { it.copy(sending = true) }
        val result = comments.send(postId, text, language)
        mutableTalk.update { it.copy(sending = false) }
        when (result) {
            is HubCommentResult.Sent -> sent(result.id, text)
            HubCommentResult.Offline -> actions.say(HubToast.OFFLINE)
            HubCommentResult.Limit -> actions.say(HubToast.COMMENT_LIMIT)
            HubCommentResult.Failed -> actions.say(HubToast.FAILED)
        }
    }

    private suspend fun sent(id: String?, text: HubCommentText) {
        val words = (text as? HubCommentText.Words)?.text
        if (words != null) mutableTalk.update { it.copy(sentCount = it.sentCount + 1) }
        if (id == null) {
            readComments()
        } else {
            val comment = HubComment(id, postId, browse.authorId().orEmpty(), comments.name(), (text as? HubCommentText.Ready)?.number, words, cards.nowMs(), talk.value.person)
            sent.update { listOf(comment) + it }
        }
        if (words != null) actions.say(HubToast.COMMENT_WAITING)
    }

    // ---- The video ----

    private fun togglePlay() {
        val open = player.value
        if (open != null && !open.state.value.failed) return open.togglePlayback()
        stopVideo()
        val url = state.value.card?.post?.video?.url ?: return
        browse.played()
        // The tap asked for it, so it may be heard.
        mutablePlayer.value = openVideo(url, startPlaying = true).also { it.toggleMuted() }
    }

    private fun stopVideo() {
        mutablePlayer.value?.close()
        mutablePlayer.value = null
    }
}
