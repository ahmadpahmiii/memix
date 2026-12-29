package app.memix.core.domain.translate

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.captionStretches
import app.memix.core.domain.speech.mainLanguage
import app.memix.core.model.project.Project
import app.memix.core.model.project.SpeechCatalog
import app.memix.core.model.project.TextItem

/** What [captions], said one after the other, say in the other language. */
class CaptionTranslation(val captions: List<TextItem>, val text: String)

/** Translates the captions of a video (L-63), on the phone. Nothing is changed in the project. Main-safe. */
class TranslateCaptionsUseCase(private val translator: TextTranslator) {
    val isGoogle: Boolean get() = translator.isGoogle

    suspend fun languages(): List<TranslationLanguage> = translator.languages()

    /** Which of [languages] the captions are in, as far as the phone can tell. */
    suspend fun languageOf(project: Project, languages: List<TranslationLanguage>): TranslationLanguage? {
        val sample = project.captionStretches().joinToString("\n") { it.said(" ").calm() }.take(SAMPLE_CHARACTERS)
        val tag = translator.languageOf(sample) ?: return null
        return languages.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: languages.firstOrNull { it.tag.mainLanguage() == tag.mainLanguage() }
    }

    suspend fun download(from: TranslationLanguage, to: TranslationLanguage): Outcome<Unit> = translator.download(from.tag, to.tag)

    suspend operator fun invoke(project: Project, from: TranslationLanguage, to: TranslationLanguage, onProgress: (Float) -> Unit): Outcome<List<CaptionTranslation>> {
        val stretches = project.captionStretches()
        val said = stretches.map { it.said(SpeechCatalog.joinerOf(from.tag)) }
        val translated = when (val answer = translator.translate(said.map { it.calm() }, from.tag, to.tag, onProgress)) {
            is Outcome.Success -> answer.value
            is Outcome.Failure -> return answer
        }
        return Outcome.Success(
            stretches.indices.mapNotNull { index ->
                val text = translated.getOrNull(index)?.trim().orEmpty()
                CaptionTranslation(stretches[index], if (said[index].isShouted()) text.uppercase() else text).takeIf { text.isNotEmpty() }
            },
        )
    }

    private companion object {
        /** Plenty to tell a language by. */
        const val SAMPLE_CHARACTERS = 1_000
    }
}

/** What these captions say, one after the other. */
internal fun List<TextItem>.said(joiner: String): String = joinToString(joiner) { it.text.trim().replace(LINES, " ") }

// Memes shout. A translator takes capitals for names and a voice spells them, so both get them small; a translation is shouted again.
internal fun String.calm(): String = if (isShouted()) lowercase().replaceFirstChar { it.uppercase() } else this

private fun String.isShouted(): Boolean = count { it.isUpperCase() } > 1 && none { it.isLowerCase() }

private val LINES = Regex("\\s*\\n\\s*")
