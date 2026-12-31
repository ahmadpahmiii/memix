package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.hub.HubAgeUseCase
import app.memix.core.domain.hub.HubAnswering
import app.memix.core.domain.hub.HubComment
import app.memix.core.domain.hub.HubCommentsUseCase
import app.memix.core.domain.hub.HubPerson
import app.memix.core.domain.hub.HubPost
import app.memix.core.domain.hub.HubReaction
import app.memix.core.domain.hub.HubReactionsUseCase
import app.memix.core.domain.hub.HubReportReason
import app.memix.core.domain.hub.HubVersion
import app.memix.core.domain.hub.MakeHubVersionUseCase
import app.memix.core.domain.hub.ShareHubPostUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a report, a hide and a block are about. */
@Immutable
sealed interface HubSubject {
    val authorId: String

    /** Null: they only have a made-up name. */
    val person: HubPerson?

    data class Meme(val post: HubPost) : HubSubject {
        override val authorId get() = post.authorId
        override val person get() = post.person
    }

    data class Said(val comment: HubComment) : HubSubject {
        override val authorId get() = comment.authorId
        override val person get() = comment.person
    }
}

/** What can be done with a post and what is said under it, the same on every screen that shows one. */
sealed interface HubAction {
    /** Null takes the reaction back. */
    data class React(val post: HubPost, val reaction: HubReaction?) : HubAction
    data class ChooseReaction(val post: HubPost) : HubAction
    data class MakeVersion(val post: HubPost) : HubAction
    data class Answer(val post: HubPost) : HubAction
    data class Share(val post: HubPost, val sheetTitle: String) : HubAction

    /** [canDelete]: a comment of the user's own, or one under a meme of theirs. */
    data class More(val subject: HubSubject, val isMine: Boolean, val canDelete: Boolean = false) : HubAction
    data class AskReport(val subject: HubSubject) : HubAction
    data class Report(val subject: HubSubject, val reason: HubReportReason) : HubAction

    /** Their username or photo is wrong, not what they made. */
    data class ReportPerson(val subject: HubSubject) : HubAction
    data class Hide(val subject: HubSubject) : HubAction
    data class Block(val subject: HubSubject) : HubAction
    data class DeleteComment(val comment: HubComment) : HubAction
    data class BirthYear(val typed: String) : HubAction
    data object CloseSheet : HubAction
    data object Undo : HubAction
}

@Immutable
sealed interface HubSheet {
    /** The four ways to react. */
    data class React(val post: HubPost) : HubSheet

    data class Menu(val subject: HubSubject, val isMine: Boolean, val canDelete: Boolean) : HubSheet

    data class Report(val subject: HubSubject, val sending: Boolean = false) : HubSheet

    /** Asked once, before the first reaction or comment. */
    data class Age(val wrong: Boolean = false) : HubSheet
}

enum class HubToast { REPORTED, HIDDEN, BLOCKED, OFFLINE, FAILED, NO_SPACE, TOO_YOUNG, COMMENT_WAITING, COMMENT_LIMIT, COMMENT_DELETED, COMMENT_REPORTED, COMMENT_HIDDEN, PERSON_REPORTED }

@Immutable
data class HubActionsUiState(
    val sheet: HubSheet? = null,
    val toast: HubToast? = null,
    /** The post whose version is being made. */
    val makingVersionOf: String? = null,
)

sealed interface HubEvent {
    /** The draft of the user's own version is ready. */
    data class OpenEditor(val projectId: String) : HubEvent

    /** The user answers a meme with one of their own, which starts like any other. */
    data object MakeMeme : HubEvent
}

/** The use cases behind [HubActions]. */
class HubActionCases(
    val reactions: HubReactionsUseCase,
    val comments: HubCommentsUseCase,
    val age: HubAgeUseCase,
    val makeVersion: MakeHubVersionUseCase,
    val answering: HubAnswering,
    val sharePost: ShareHubPostUseCase,
)

/** Does [HubAction]s for the ViewModel that owns [scope], and holds the sheet and the message they bring up. */
class HubActions(private val scope: CoroutineScope, private val cases: HubActionCases) {
    private val mutableState = MutableStateFlow(HubActionsUiState())
    val state: StateFlow<HubActionsUiState> = mutableState.asStateFlow()

    private val mutableEvents = Channel<HubEvent>(Channel.BUFFERED)
    val events: Flow<HubEvent> = mutableEvents.receiveAsFlow()

    private val reacting = HashMap<String, Job>()
    private var toastJob: Job? = null
    private var working: Job? = null
    private var undo: (suspend () -> Unit)? = null

    /** What waits for the answer to the age question. */
    private var whenOldEnough: (suspend () -> Unit)? = null

    fun on(action: HubAction) {
        when (action) {
            is HubAction.React -> react(action.post, action.reaction)
            is HubAction.ChooseReaction -> show(HubSheet.React(action.post))
            is HubAction.MakeVersion -> makeVersion(action.post)
            is HubAction.Answer -> {
                cases.answering.start(action.post)
                scope.launch { mutableEvents.send(HubEvent.MakeMeme) }
            }
            is HubAction.Share -> work { sayIfFailed(cases.sharePost(action.post, action.sheetTitle)) }
            is HubAction.More -> show(HubSheet.Menu(action.subject, action.isMine, action.canDelete))
            is HubAction.AskReport -> show(HubSheet.Report(action.subject))
            is HubAction.Report -> report(action.subject, action.reason)
            is HubAction.ReportPerson -> reportPerson(action.subject)
            is HubAction.Hide -> hide(action.subject)
            is HubAction.Block -> takeAway(HubToast.BLOCKED) { cases.reactions.block(action.subject.authorId, action.subject.person, it) }
            is HubAction.DeleteComment -> deleteComment(action.comment)
            is HubAction.BirthYear -> birthYear(action.typed)
            HubAction.CloseSheet -> show(null)
            HubAction.Undo -> undoLast()
        }
    }

    /** Runs [block] when the user is old enough to take part; asks the year first when nobody did. */
    suspend fun ifOldEnough(block: suspend () -> Unit) = when (cases.age.mayTakePart()) {
        null -> {
            whenOldEnough = block
            show(HubSheet.Age())
        }
        false -> say(HubToast.TOO_YOUNG)
        true -> block()
    }

    private fun react(post: HubPost, reaction: HubReaction?) {
        if (state.value.sheet is HubSheet.React) show(null)
        val before = reacting[post.id]
        reacting[post.id] = scope.launch {
            // One after the other: a quick second tap must not overtake the first on its way.
            before?.join()
            ifOldEnough { sayIfFailed(cases.reactions.react(post.id, reaction)) }
        }
    }

    private fun birthYear(typed: String) {
        if (state.value.sheet !is HubSheet.Age) return
        scope.launch {
            val may = typed.trim().toIntOrNull()?.let { cases.age.answer(it) } ?: return@launch show(HubSheet.Age(wrong = true))
            val waiting = whenOldEnough
            show(null)
            if (may) waiting?.invoke() else say(HubToast.TOO_YOUNG)
        }
    }

    private fun makeVersion(post: HubPost) = work {
        mutableState.update { it.copy(makingVersionOf = post.id) }
        try {
            when (val made = cases.makeVersion(post.id)) {
                is HubVersion.Opened -> mutableEvents.send(HubEvent.OpenEditor(made.projectId))
                HubVersion.Offline -> say(HubToast.OFFLINE)
                HubVersion.NoSpace -> say(HubToast.NO_SPACE)
                HubVersion.Failed -> say(HubToast.FAILED)
            }
        } finally {
            mutableState.update { it.copy(makingVersionOf = null) }
        }
    }

    private fun report(subject: HubSubject, reason: HubReportReason) = work {
        show(HubSheet.Report(subject, sending = true))
        when (subject) {
            is HubSubject.Meme -> reported(subject, cases.reactions.report(subject.post.id, reason), HubToast.REPORTED)
            is HubSubject.Said -> reported(subject, cases.comments.report(subject.comment.id, reason), HubToast.COMMENT_REPORTED)
        }
    }

    private fun reportPerson(subject: HubSubject) = work {
        val person = subject.person ?: return@work
        show(HubSheet.Report(subject, sending = true))
        reported(subject, cases.reactions.reportPerson(person), HubToast.PERSON_REPORTED)
    }

    private fun reported(subject: HubSubject, result: Outcome<Unit>, toast: HubToast) {
        when (result) {
            is Outcome.Success -> {
                show(null)
                undo = null
                say(toast)
            }
            is Outcome.Failure -> {
                // The sheet stays, so the reason can be tapped again; unless the user closed it meanwhile.
                if (state.value.sheet is HubSheet.Report) show(HubSheet.Report(subject))
                sayIfFailed(result)
            }
        }
    }

    private fun hide(subject: HubSubject) = when (subject) {
        is HubSubject.Meme -> takeAway(HubToast.HIDDEN) { cases.reactions.hide(subject.post.id, it) }
        is HubSubject.Said -> takeAway(HubToast.COMMENT_HIDDEN) { cases.comments.hide(subject.comment.id, it) }
    }

    private fun deleteComment(comment: HubComment) = work {
        show(null)
        val result = cases.comments.delete(comment.id)
        if (result is Outcome.Failure) return@work sayIfFailed(result)
        // Out of the list that is on the screen, too.
        cases.comments.hide(comment.id, hide = true)
        undo = null
        say(HubToast.COMMENT_DELETED)
    }

    private fun takeAway(toast: HubToast, set: suspend (Boolean) -> Unit) {
        show(null)
        scope.launch {
            set(true)
            undo = { set(false) }
            say(toast)
        }
    }

    private fun undoLast() {
        val last = undo ?: return
        undo = null
        mutableState.update { it.copy(toast = null) }
        scope.launch { last() }
    }

    fun sayIfFailed(result: Outcome<Unit>) {
        if (result !is Outcome.Failure) return
        say(
            when (result.error) {
                AppError.Offline -> HubToast.OFFLINE
                AppError.StorageFull -> HubToast.NO_SPACE
                else -> HubToast.FAILED
            },
        )
    }

    // Things that take a moment, one at a time: a second tap while one runs does nothing.
    private fun work(block: suspend () -> Unit) {
        if (working?.isActive == true) return
        working = scope.launch { block() }
    }

    private fun show(sheet: HubSheet?) {
        if (sheet == null) whenOldEnough = null
        mutableState.update { it.copy(sheet = sheet) }
    }

    fun say(toast: HubToast) {
        mutableState.update { it.copy(toast = toast) }
        toastJob?.cancel()
        toastJob = scope.launch {
            delay(TOAST_MILLIS)
            mutableState.update { it.copy(toast = null) }
        }
    }

    private companion object {
        const val TOAST_MILLIS = 6_000L
    }
}
