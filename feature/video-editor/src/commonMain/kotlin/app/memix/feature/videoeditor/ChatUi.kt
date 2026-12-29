package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

/**
 * The Chat story sheet (L-39). [focusId] is the message to type in now, asked for again with each new [focusSerial]; [pops] is the sound with every message;
 * [isMade]: the chat is on the timeline already, so the button changes it.
 */
@Immutable
data class ChatSheetUi(val messages: ImmutableList<ChatMessageUi>, val focusId: Long, val focusSerial: Long, val pops: Boolean, val isMade: Boolean, val canAdd: Boolean)

/** One message in the sheet. [text] is what the field starts with; while it is typed in, the field itself keeps the words. */
@Immutable
data class ChatMessageUi(val id: Long, val text: String, val isMine: Boolean)
