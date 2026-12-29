package app.memix.core.model.project

import app.memix.core.model.text.graphemeCount

/** One message of a chat story (L-39): its words, and whether they are mine (right) or theirs (left). */
data class ChatMessage(val text: String, val isMine: Boolean)

/**
 * How a chat story looks and how fast it goes (spec docs/ux/specs/L-39-chat-story.md). Every message lands as an ordinary caption with a box, so nothing here is saved
 * in a draft. The bubbles are our own: white and orange, never the colors of a real messenger.
 */
object ChatStoryCatalog {
    /** Our own pop, in the starter pack. */
    const val POP_SOUND_ID = "09f6fe7a-c6cb-5f1f-8104-c4f2f2804329"

    const val MAX_MESSAGES = 20

    val theirs: CaptionStyle = bubble(ArgbColor(0xFFFFFFFF))
    val mine: CaptionStyle = bubble(ArgbColor(0xFFFF9500))

    /** A bubble's caption scale: its words wrap at two thirds of the canvas. */
    const val SCALE = 0.75f

    /** More would be too small to read, and each needs its own lane on the timeline. */
    const val MAX_ON_SCREEN = 6

    /** The part of the canvas's height the bubbles fill, clear of what the apps draw at the top and the bottom. */
    const val TOP = 0.10f
    const val BOTTOM = 0.75f

    /** Between two bubbles and at the sides, as fractions of the canvas's shorter side. */
    const val GAP = 0.02f
    const val MARGIN = 0.05f

    const val POP_IN_US = 250_000L

    /** How long the last message stays once it has been read. */
    const val HOLD_US = 1_500_000L

    /** Messages that come faster than this can't be read or tapped on the timeline. */
    const val FASTEST_US = 300_000L

    /** How long a message is alone as the newest: long enough to read it. */
    fun readingUs(text: String): Long = (700_000L + 50_000L * text.graphemeCount()).coerceIn(1_100_000L, 3_500_000L)

    private fun bubble(color: ArgbColor) = CaptionStyle("poppins", color = ArgbColor(0xFF000000), outlineColor = null, box = CaptionBox(color, BoxCorners.PILL))
}
