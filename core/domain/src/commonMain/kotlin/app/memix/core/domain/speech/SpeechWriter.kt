package app.memix.core.domain.speech

import app.memix.core.domain.Outcome
import app.memix.core.model.project.MediaRef

/**
 * Writes down what is said in a sound (L-56), with the phone's own recognizer and on the phone itself: the sound never leaves it. Not every phone can, and each knows its own languages.
 */
interface SpeechWriter {
    /** The languages this phone can write down, the user's own first; empty when it can't at all. */
    suspend fun languages(): List<SpeechLanguage>

    /** Gets [language] onto the phone; [onProgress] is 0 to 1, or never called where the phone doesn't tell. A failure also when the phone will only do it later. */
    suspend fun download(language: SpeechLanguage, onProgress: (Float) -> Unit): Outcome<Unit>

    /** What is said in [piece] of [source]; no words when nothing is. */
    suspend fun write(source: MediaRef, piece: SoundPiece, language: SpeechLanguage): Outcome<Heard>
}

/**
 * A language the phone can write down. [tag] is BCP 47, [name] in the language itself. Not [isReady]: it has to be downloaded first. [asksMicrophone]: the phone wants the microphone permission
 * for it, though only the file is read.
 */
data class SpeechLanguage(val tag: String, val name: String, val isReady: Boolean, val asksMicrophone: Boolean = false)

/** The stretch from [fromUs] to [untilUs] of a sound file. */
data class SoundPiece(val fromUs: Long, val untilUs: Long)

/** The [words] of a piece, in order. [startsUs]: when each begins, from the start of the piece; empty where the phone doesn't tell. */
data class Heard(val words: List<String>, val startsUs: List<Long> = emptyList())

/** The languages of the user's phone ([phoneTags], the first is the main one) first, then the same languages of other countries, then those already on the phone, then by name. */
fun List<SpeechLanguage>.sortedForUser(phoneTags: List<String>): List<SpeechLanguage> {
    fun place(tag: String, sameAs: (String, String) -> Boolean) = phoneTags.indexOfFirst { sameAs(it, tag) }.let { if (it < 0) phoneTags.size else it }
    return sortedWith(
        compareBy<SpeechLanguage> { place(it.tag) { a, b -> a.mainLanguage() == b.mainLanguage() } }
            .thenBy { place(it.tag) { a, b -> a.equals(b, ignoreCase = true) } }
            .thenBy { !it.isReady }
            .thenBy { it.name },
    )
}

// Android still says "in" for Indonesian here and there, and Mandarin is "zh" on a phone and "cmn" to the recognizers.
internal fun String.mainLanguage(): String = when (val language = substringBefore('-').lowercase()) {
    "in" -> "id"
    "cmn" -> "zh"
    else -> language
}
