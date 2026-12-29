package app.memix.core.model.project

/** Tap the words (L-41, spec docs/ux/specs/L-41-tap-the-words.md): each word is an ordinary caption that shows from its tap to the next one. */
object WordTapCatalog {
    /** About 40 seconds of talking; each word is a caption on the timeline. */
    const val MAX_WORDS = 100

    /** A finger comes a little after the ear, so a word shows this much before its tap. */
    const val EARLY_US = 80_000L

    /** Two taps closer than this are one. */
    const val FASTEST_US = 100_000L

    /** Before a long pause a word goes away by itself, and the last word after [LAST_US]. */
    const val LONGEST_US = 2_500_000L
    const val LAST_US = 1_000_000L

    /** A word at the very end of a sentence still shows this long, when nothing follows at once. */
    const val SHORTEST_US = 300_000L

    const val SCALE = 1.4f
    const val CENTER_Y = 0.68f

    /** The widest a word may be, as a fraction of the canvas's width; a longer one is made smaller. */
    const val MAX_WIDTH = 0.9f
    const val POP_IN_US = 120_000L

    /** The words of [text], one per tap. A lone sign or emoji belongs to the word before it. */
    fun wordsOf(text: String): List<String> {
        val words = mutableListOf<String>()
        for (part in text.split(BLANK).filter { it.isNotEmpty() }) {
            if (words.isNotEmpty() && part.none { it.isLetterOrDigit() }) words[words.lastIndex] = "${words.last()} $part" else words += part
        }
        return words
    }

    private val BLANK = Regex("\\s+")
}
