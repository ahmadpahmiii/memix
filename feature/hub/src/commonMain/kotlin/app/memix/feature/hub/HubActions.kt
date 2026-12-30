package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.hub.HubAgeUseCase
import app.memix.core.domain.hub.HubPost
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

/** What can be done with a post, the same on every screen that shows one. */
sealed interface HubAction {
    data class Laugh(val post: HubPost, val laughs: Boolean) : HubAction
    data class MakeVersion(val post: HubPost) : HubAction
    data class Share(val post: HubPost, val sheetTitle: String) : HubAction
    data class More(val post: HubPost, val isMine: Boolean) : HubAction
    data class AskReport(val post: HubPost) : HubAction
    data class Report(val post: HubPost, val reason: HubReportReason) : HubAction
    data class Hide(val post: HubPost) : HubAction
    data class Block(val post: HubPost) : HubAction
    data class BirthYear(val typed: String) : HubAction
    data object CloseSheet : HubAction
    data object Undo : HubAction
}

@Immutable
sealed interface HubSheet {
    data class Menu(val post: HubPost, val isMine: Boolean) : HubSheet

    data class Report(val post: HubPost, val sending: Boolean = false) : HubSheet

    /** Asked once, before the first laugh. */
    data class Age(val laughAt: HubPost, val wrong: Boolean = false) : HubSheet
}

enum class HubToast { REPORTED, HIDDEN, BLOCKED, OFFLINE, FAILED, NO_SPACE, TOO_YOUNG }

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
}

/** Does [HubAction]s for the ViewModel that owns [scope], and holds the sheet and the message they bring up. */
class HubActions(
    private val scope: CoroutineScope,
    private val reactions: HubReactionsUseCase,
    private val age: HubAgeUseCase,
    private val makeVersion: MakeHubVersionUseCase,
    private val sharePost: ShareHubPostUseCase,
) {
    private val mutableState = MutableStateFlow(HubActionsUiState())
    val state: StateFlow<HubActionsUiState> = mutableState.asStateFlow()

    private val mutableEvents = Channel<HubEvent>(Channel.BUFFERED)
    val events: Flow<HubEvent> = mutableEvents.receiveAsFlow()

    private val laughing = HashMap<String, Job>()
    private var toastJob: Job? = null
    private var working: Job? = null
    private var undo: (suspend () -> Unit)? = null

    fun on(action: HubAction) {
        when (action) {
            is HubAction.Laugh -> laugh(action.post, action.laughs)
            is HubAction.MakeVersion -> makeVersion(action.post)
            is HubAction.Share -> work { sayIfFailed(sharePost(action.post, action.sheetTitle)) }
            is HubAction.More -> show(HubSheet.Menu(action.post, action.isMine))
            is HubAction.AskReport -> show(HubSheet.Report(action.post))
            is HubAction.Report -> report(action.post, action.reason)
            is HubAction.Hide -> takeAway(HubToast.HIDDEN) { reactions.hide(action.post.id, it) }
            is HubAction.Block -> takeAway(HubToast.BLOCKED) { reactions.block(action.post.authorId, it) }
            is HubAction.BirthYear -> birthYear(action.typed)
            HubAction.CloseSheet -> show(null)
            HubAction.Undo -> undoLast()
        }
    }

    private fun laugh(post: HubPost, laughs: Boolean) {
        val before = laughing[post.id]
        laughing[post.id] = scope.launch {
            // One after the other: a quick second tap must not overtake the first on its way.
            before?.join()
            when (age.mayTakePart()) {
                null -> show(HubSheet.Age(post))
                false -> say(HubToast.TOO_YOUNG)
                true -> sayIfFailed(reactions.laugh(post.id, laughs))
            }
        }
    }

    private fun birthYear(typed: String) {
        val sheet = state.value.sheet as? HubSheet.Age ?: return
        scope.launch {
            val may = typed.trim().toIntOrNull()?.let { age.answer(it) } ?: return@launch show(sheet.copy(wrong = true))
            show(null)
            if (may) laugh(sheet.laughAt, laughs = true) else say(HubToast.TOO_YOUNG)
        }
    }

    private fun makeVersion(post: HubPost) = work {
        mutableState.update { it.copy(makingVersionOf = post.id) }
        try {
            when (val made = makeVersion.invoke(post.id)) {
                is HubVersion.Opened -> mutableEvents.send(HubEvent.OpenEditor(made.projectId))
                HubVersion.Offline -> say(HubToast.OFFLINE)
                HubVersion.NoSpace -> say(HubToast.NO_SPACE)
                HubVersion.Failed -> say(HubToast.FAILED)
            }
        } finally {
            mutableState.update { it.copy(makingVersionOf = null) }
        }
    }

    private fun report(post: HubPost, reason: HubReportReason) = work {
        show(HubSheet.Report(post, sending = true))
        when (val result = reactions.report(post.id, reason)) {
            is Outcome.Success -> {
                show(null)
                undo = null
                say(HubToast.REPORTED)
            }
            is Outcome.Failure -> {
                // The sheet stays, so the reason can be tapped again; unless the user closed it meanwhile.
                if (state.value.sheet is HubSheet.Report) show(HubSheet.Report(post))
                sayIfFailed(result)
            }
        }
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

    private fun sayIfFailed(result: Outcome<Unit>) {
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

    private fun show(sheet: HubSheet?) = mutableState.update { it.copy(sheet = sheet) }

    private fun say(toast: HubToast) {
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
