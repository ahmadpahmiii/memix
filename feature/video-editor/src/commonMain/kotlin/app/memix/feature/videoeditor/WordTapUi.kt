package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable

/** The Tap the words sheet (L-41) with the [text] of this visit; [hasTapped]: the video has tapped words, so they can be taken out. */
@Immutable
data class WordsSheetUi(val text: String, val hasTapped: Boolean)

/** The bar the words are tapped on: [next] is the word to tap, [after] the ones behind it, and [tapped] of [total] are done. */
@Immutable
data class WordTapUi(val next: String, val after: String, val tapped: Int, val total: Int, val isPlaying: Boolean)
