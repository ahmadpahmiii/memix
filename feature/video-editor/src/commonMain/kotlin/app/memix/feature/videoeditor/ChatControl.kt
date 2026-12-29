package app.memix.feature.videoeditor

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.ChatLanding
import app.memix.core.domain.project.addChat
import app.memix.core.domain.project.hasAnyOf
import app.memix.core.domain.project.withoutChat
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.ChatMessage
import app.memix.core.model.project.ChatStoryCatalog
import app.memix.core.model.project.MediaRef
import app.memix.core.model.text.takeGraphemes
import kotlin.time.Duration.Companion.microseconds
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Chat story (L-39, spec docs/ux/specs/L-39-chat-story.md): the messages typed in the sheet become bubbles that pop up one by one, as one undo step. The words stay in the
 * sheet for the visit, so opening it again and changing them makes the same chat again in its place.
 */
internal class ChatControl(
    private val host: EditorHost,
    private val sounds: EditorSounds,
    private val measure: CaptionBlockMeasure,
) {
    private var nextId = 0L
    private var messages: List<ChatMessageUi> = listOf(newMessage(isMine = false))
    private var focusId = messages.first().id
    private var focusSerial = 0L
    private var pops = true
    private var made: ChatLanding? = null
    private var working: Job? = null
    private var playing: Job? = null

    fun open() {
        if (host.uiState.timeline.isEmpty) return
        host.preview?.pause()
        focusOn(messages.last().id)
        show()
    }

    /** Close, the scrim, back or Escape: the words stay for the next time. */
    fun close() {
        working?.cancel()
        dismiss()
    }

    private fun dismiss() {
        host.updateUiState { it.copy(chatSheet = null) }
        host.returnFocusTo(FocusTarget.CHAT_TOOL)
    }

    /** The words of message [id]; every line after the first is a message of its own, each from the other side. */
    fun typed(id: Long, lines: List<String>) {
        val index = messages.indexOfFirst { it.id == id }
        if (index < 0) return
        val cut = lines.map { it.takeGraphemes(CaptionCatalog.MAX_CHARACTERS) }
        messages = messages.map { if (it.id == id) it.copy(text = cut.first()) else it }
        if (cut.size == 1) return
        val next = messages.getOrNull(index + 1)
        // Enter with an empty message waiting below: go there instead of adding one more.
        if (cut.drop(1).all { it.isBlank() } && (next?.text?.isBlank() == true || cut.first().isBlank())) {
            focusOn(next?.id ?: id)
            return show()
        }
        var side = messages[index].isMine
        val added = cut.drop(1).filterIndexed { place, line -> line.isNotBlank() || place == cut.size - 2 }
            .take(ChatStoryCatalog.MAX_MESSAGES - messages.size)
            .map { side = !side; newMessage(side, it) }
        messages = messages.take(index + 1) + added + messages.drop(index + 1)
        focusOn(added.lastOrNull()?.id ?: id)
        show()
    }

    fun addMessage() {
        val last = messages.last()
        if (last.text.isNotBlank() && messages.size < ChatStoryCatalog.MAX_MESSAGES) messages = messages + newMessage(!last.isMine)
        focusOn(messages.last().id)
        show()
    }

    fun swapSide(id: Long) {
        messages = messages.map { if (it.id == id) it.copy(isMine = !it.isMine) else it }
        show()
    }

    fun setPops(on: Boolean) {
        pops = on
        show()
    }

    /** Add chat, or Update chat once it is there. Nothing typed: the field asks for it. */
    fun make() {
        val blank = messages.firstOrNull { it.text.isBlank() }
        if (messages.all { it.text.isBlank() } && blank != null) {
            focusOn(blank.id)
            return show()
        }
        if (working?.isActive == true) return
        working = host.scope.launch {
            val pop = if (pops) popSound() ?: return@launch else null
            land(pop)
        }
    }

    // Null when the phone is too full to write it; the sheet stays open with the words.
    private suspend fun popSound(): MediaRef? {
        val prepared = sounds.loadStarterSounds().firstOrNull { it.id == ChatStoryCatalog.POP_SOUND_ID }?.let { sounds.prepareSound(it) }
        if (prepared is Outcome.Success) return prepared.value.media
        val isFull = (prepared as? Outcome.Failure)?.error == AppError.StorageFull
        host.showToast(ToastMessage.Explain(if (isFull) Explanation.SOUND_NO_SPACE else Explanation.SOUND_UNREADABLE))
        return null
    }

    private fun land(pop: MediaRef?) {
        val project = host.currentProject() ?: return
        val old = made?.takeIf { project.hasAnyOf(it.itemIds) }
        val said = messages.map { ChatMessage(it.text, it.isMine) }
        val landing = (old?.let(project::withoutChat) ?: project).addChat(said, pop, old?.startUs ?: host.currentPositionUs(), measure, host::newId)
            ?: return host.showToast(ToastMessage.Explain(Explanation.CHAT_NO_ROOM))
        dismiss()
        val count = said.count { it.text.isNotBlank() }
        if (!host.commit(VideoEdit.CHAT, value = count.toString()) { landing.project }) return
        made = landing
        val landed = host.newLanding(landing.itemIds.toPersistentSet())
        host.updateUiState { it.copy(landed = landed) }
        host.showToast(ToastMessage.ChatAdded(count, landing.startUs), spokenOnly = true)
        if (landing.isHurried) host.showToast(ToastMessage.Explain(Explanation.CHAT_HURRIED))
        val session = host.preview ?: return
        playing?.cancel()
        playing = host.scope.launch { if (session.playOnce(landing.startUs, landing.endUs, limit = (landing.endUs - landing.startUs).microseconds * 2)) session.seekTo(landing.startUs) }
    }

    private fun newMessage(isMine: Boolean, text: String = "") = ChatMessageUi(nextId++, text, isMine)

    private fun focusOn(id: Long) {
        focusId = id
        focusSerial++
    }

    private fun show() {
        val isMade = made?.let { host.currentProject()?.hasAnyOf(it.itemIds) } == true
        val sheet = ChatSheetUi(messages.toImmutableList(), focusId, focusSerial, pops, isMade, canAdd = messages.size < ChatStoryCatalog.MAX_MESSAGES)
        host.updateUiState { it.copy(chatSheet = sheet) }
    }
}
