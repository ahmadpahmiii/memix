package app.memix.core.domain.translate

import app.memix.core.domain.Outcome
import app.memix.core.domain.speech.mainLanguage
import app.memix.core.model.AppLanguage

/**
 * Translates words with a translator that works on the phone itself (L-63): the words never leave it. Google's on Android, Apple's on iPhone.
 */
interface TextTranslator {
    /** Whether Google translates: it asks for its name on the button and beside what it translated. */
    val isGoogle: Boolean

    /** The languages it knows, in [sortedForUser]'s order; empty when this phone can't translate. */
    suspend fun languages(): List<TranslationLanguage>

    /** The language [text] is in (BCP 47); null when the phone can't tell. */
    suspend fun languageOf(text: String): String?

    /** Gets what is missing for [from] and [to] onto the phone. Also a success where the phone asks the user by itself while it translates. */
    suspend fun download(from: String, to: String): Outcome<Unit>

    /** [texts] in the language [to], one for each, in the same order. [onProgress] is 0 to 1, or never called where the phone doesn't tell. */
    suspend fun translate(texts: List<String>, from: String, to: String, onProgress: (Float) -> Unit): Outcome<List<String>>
}

/** A language the phone can translate. [tag] is BCP 47, [name] in the language itself. Not [isReady]: it has to be downloaded first. */
data class TranslationLanguage(val tag: String, val name: String, val isReady: Boolean)

/** The languages of the user's phone ([phoneTags], the first is the main one) first, then the other languages of the app, then by name. */
fun List<TranslationLanguage>.sortedForUser(phoneTags: List<String>): List<TranslationLanguage> {
    val first = (phoneTags + AppLanguage.entries.map { it.code }).map { it.mainLanguage() }
    return sortedWith(compareBy({ language -> first.indexOf(language.tag.mainLanguage()).let { if (it < 0) first.size else it } }, { it.name.lowercase() }))
}
