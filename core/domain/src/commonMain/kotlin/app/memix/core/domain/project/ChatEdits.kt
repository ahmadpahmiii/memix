package app.memix.core.domain.project

import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.ChatMessage
import app.memix.core.model.project.ChatStoryCatalog
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import kotlin.math.min

/*
 * A chat story (L-39, spec docs/ux/specs/L-39-chat-story.md): messages that pop up one under the other. Each is an ordinary caption with an ordinary sound clip, so
 * everything about them can be changed afterwards with the tools that already exist.
 */

/**
 * What [addChat] made: [itemIds] (bubbles and pops) from [startUs] to [endUs]. [isHurried]: the video is so short that the messages go by faster than people read.
 * [lengthBeforeUs] is the video's length before it, for a photo that was made longer.
 */
class ChatLanding(val project: Project, val itemIds: List<String>, val startUs: Long, val endUs: Long, val isHurried: Boolean, val lengthBeforeUs: Long)

/**
 * Adds [messages] at the playhead [atUs], the newest under the one before, each with a [pop] when there is one. A full screen empties and goes on at the top. A photo at
 * the end of the video is made long enough. Where the video has only its own length the chat starts earlier, and in a video shorter than the chat it goes faster.
 * Null when there is nothing to say, or so little video that a message would only flash.
 */
fun Project.addChat(messages: List<ChatMessage>, pop: MediaRef?, atUs: Long, measure: CaptionBlockMeasure, newId: () -> String): ChatLanding? {
    val said = messages.filter { it.text.isNotBlank() }.map { it.copy(text = it.text.trim()) }
    val lengthBeforeUs = videoLengthUs()
    if (said.isEmpty() || lengthBeforeUs <= 0) return null
    val reading = said.map { ChatStoryCatalog.readingUs(it.text) }
    val wantedUs = reading.sum() + ChatStoryCatalog.HOLD_US
    val roomy = endPhotoAt(maxOf(lengthBeforeUs, atUs + wantedUs))
    val lengthUs = roomy.videoLengthUs()
    val startUs = min(atUs, lengthUs - wantedUs).coerceAtLeast(0L)
    val pace = min(1.0, (lengthUs - startUs).toDouble() / wantedUs)
    if (pace * reading.min() < ChatStoryCatalog.FASTEST_US) return null
    val endUs = startUs + (wantedUs * pace).toLong()
    val starts = reading.runningFold(0L, Long::plus).map { startUs + (it * pace).toLong() }
    val ids = mutableListOf<String>()
    var edited = roomy
    val screens = chatScreens(said, measure)
    screens.forEachIndexed { index, places ->
        val first = screens.take(index).sumOf { it.size }
        val screenEndUs = if (index == screens.lastIndex) endUs else starts[first + places.size]
        places.forEachIndexed { row, place ->
            val message = said[first + row]
            val at = starts[first + row]
            val bubble = TextItem(
                newId(), at, screenEndUs - at, message.text, styleOf(message), place,
                animIn = TextAnim(TextAnimationCatalog.IN_POP, ChatStoryCatalog.POP_IN_US),
            )
            ids += bubble.id
            edited = edited.withItemOnFreeLane(bubble, TrackKind.TEXT, edited.tracks().filter { it.kind == TrackKind.TEXT }, newId())
            if (pop != null) newId().let { popId ->
                edited = edited.addSound(pop, popId, at, newId())
                ids += popId
            }
        }
    }
    return ChatLanding(edited, ids, startUs, endUs, isHurried = pace < HURRIED_UNDER, lengthBeforeUs)
}

/** Whether any of [itemIds] is still in the project (an undo or the user may have taken them out). */
fun Project.hasAnyOf(itemIds: List<String>): Boolean = itemIds.any { findItem(it) != null }

/** Without what is left of [chat], and with a photo it had made longer back at its length: the chat is about to be made again. */
fun Project.withoutChat(chat: ChatLanding): Project {
    val rest = chat.itemIds.fold(this) { project, id -> project.deleteItem(id) }
    return if (rest.videoLengthUs() == chat.endUs) rest.endPhotoAt(chat.lengthBeforeUs) else rest
}

private fun styleOf(message: ChatMessage) = if (message.isMine) ChatStoryCatalog.mine else ChatStoryCatalog.theirs

// Where each message goes, screen by screen: under the one before while there is room for its whole bubble.
private fun Project.chatScreens(messages: List<ChatMessage>, measure: CaptionBlockMeasure): List<List<Transform>> {
    val width = canvas.widthPx.toFloat()
    val height = canvas.heightPx.toFloat()
    val shortSide = min(width, height)
    val em = shortSide * CaptionCatalog.FONT_SIZE_OF_SHORT_SIDE
    val top = height * ChatStoryCatalog.TOP
    val bottom = height * ChatStoryCatalog.BOTTOM
    val screens = mutableListOf(mutableListOf<Transform>())
    var nextY = top
    for (message in messages) {
        val block = measure.measure(message.text, styleOf(message), canvas.widthPx, canvas.heightPx, CaptionLook.Text)
        val boxWidth = block.widthPx + 2 * CaptionCatalog.BOX_PADDING_X_EM * em
        val boxHeight = block.heightPx + 2 * CaptionCatalog.BOX_PADDING_Y_EM * em
        // A very long message on a wide canvas is made smaller, so it is never cut.
        val scale = min(ChatStoryCatalog.SCALE, (bottom - top) / boxHeight).coerceAtLeast(CaptionCatalog.MIN_SCALE)
        if (screens.last().isNotEmpty() && (screens.last().size == ChatStoryCatalog.MAX_ON_SCREEN || nextY + boxHeight * scale > bottom)) {
            screens += mutableListOf<Transform>()
            nextY = top
        }
        val fromSide = shortSide * ChatStoryCatalog.MARGIN + boxWidth * scale / 2
        screens.last() += Transform((if (message.isMine) width - fromSide else fromSide) / width, (nextY + boxHeight * scale / 2) / height, scale)
        nextY += boxHeight * scale + shortSide * ChatStoryCatalog.GAP
    }
    return screens
}

/** Under this share of the reading time most people can't follow. */
private const val HURRIED_UNDER = 0.7
