package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.domain.speech.SpokenIn
import kotlinx.collections.immutable.ImmutableList

/**
 * The Words sheet (L-41, L-67) with the [text] of this visit; [hasTapped]: the video has words from it, so they can be taken out. [places]: where the video has sound the words can be put on;
 * [place] is null when there is none, and then they are only tapped. [progress]: the voice is being found, 0 to 1; null while choosing.
 */
@Immutable
data class WordsSheetUi(
    val text: String,
    val hasTapped: Boolean,
    val places: ImmutableList<SpokenIn>,
    val place: SpokenIn?,
    val inLines: Boolean,
    val progress: Float? = null,
    val problem: WordsProblem? = null,
)

/** Why the words aren't on the voice: the sound can't be read, nobody is heard, or they are more than anyone can say in that time. */
enum class WordsProblem { FAILED, NO_VOICE, TOO_MANY }

/** The bar the words are tapped on: [next] is the word to tap, [after] the ones behind it, and [tapped] of [total] are done. */
@Immutable
data class WordTapUi(val next: String, val after: String, val tapped: Int, val total: Int, val isPlaying: Boolean)
