package app.memix.core.domain.camera

/** The words to read while filming (L-64), how fast they go by, and how large they are. Kept on the phone between visits. */
data class Teleprompter(val words: String = "", val wordsPerMinute: Int = DEFAULT_SPEED, val size: TeleprompterSize = TeleprompterSize.MEDIUM) {
    /** How long reading all of it aloud takes, µs. */
    val durationUs: Long get() = wordCount() * MICROS_PER_MINUTE / wordsPerMinute

    // Thai, Chinese and Japanese are written without spaces between words: letters count there, or a whole page would pass by in a second.
    private fun wordCount(): Int = maxOf(words.split(SPACES).count { it.isNotEmpty() }, words.count { !it.isWhitespace() } / LETTERS_PER_WORD)

    companion object {
        /** Calm speech to camera is about 130 words a minute; a hurried reader is close to 200. */
        const val DEFAULT_SPEED = 130
        val SPEEDS = 80..220

        /** About ten minutes of speech. */
        const val MAX_CHARACTERS = 10_000

        private val SPACES = Regex("\\s+")
        private const val LETTERS_PER_WORD = 8
        private const val MICROS_PER_MINUTE = 60_000_000L
    }
}

enum class TeleprompterSize { SMALL, MEDIUM, LARGE }

/** Where the teleprompter's words are kept between visits. */
interface TeleprompterStore {
    suspend fun load(): Teleprompter

    suspend fun save(teleprompter: Teleprompter)
}

class LoadTeleprompterUseCase(private val store: TeleprompterStore) {
    suspend operator fun invoke(): Teleprompter = store.load()
}

class SaveTeleprompterUseCase(private val store: TeleprompterStore) {
    suspend operator fun invoke(teleprompter: Teleprompter) = store.save(teleprompter)
}
