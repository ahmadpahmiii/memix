package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.domain.translate.TranslationLanguage
import kotlinx.collections.immutable.ImmutableList

/**
 * The Translate sheet (L-63). [languages]: what this phone can translate, null while that is being found out and empty when it can't at all. [isUnder]: the translation goes under each caption, else in its
 * place. [hasTranslations]: some are there already, so they can be taken out. [isGoogle]: Google translates and is named. [work]: what is going on now, null while choosing.
 */
@Immutable
data class TranslateUi(
    val languages: ImmutableList<TranslationLanguage>?,
    val from: TranslationLanguage?,
    val to: TranslationLanguage?,
    val isUnder: Boolean,
    val hasTranslations: Boolean,
    val isGoogle: Boolean,
    val work: CaptionWork? = null,
    val problem: TranslateProblem? = null,
)

/** Why nothing was translated: a language didn't arrive, there is no room for it, or the translator failed. */
enum class TranslateProblem { NO_DOWNLOAD, NO_ROOM, FAILED }
