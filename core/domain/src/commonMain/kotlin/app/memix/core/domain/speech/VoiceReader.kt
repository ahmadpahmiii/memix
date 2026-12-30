package app.memix.core.domain.speech

/**
 * Reads words aloud into sound files (L-57), only with voices that work on the phone itself: the words never leave it. Which voices there are is up to the phone and its user.
 */
interface VoiceReader {
    /** The voices of each language, the user's own language first and the best voice first; empty when the phone has none. */
    suspend fun voices(): Map<SpeechLanguage, List<ReadingVoice>>

    /** Reads each of [lines] with [voice], one after the other. A line that couldn't be read leaves no file. [onProgress] is 0 to 1. */
    suspend fun read(lines: List<ReadingLine>, voice: ReadingVoice, onProgress: (Float) -> Unit)
}

/** A voice of the phone. [name] is null where the phone gives it no name for people. */
data class ReadingVoice(val id: String, val name: String?)

/** [text] to be read into the file [destination], relative to the app's files directory. */
class ReadingLine(val text: String, val destination: String)
