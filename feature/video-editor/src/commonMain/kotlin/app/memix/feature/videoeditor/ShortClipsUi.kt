package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.domain.shorts.BestPart
import app.memix.core.domain.shorts.PartLength
import kotlinx.collections.immutable.ImmutableList

/** The Short clips panel (L-65). [lengths] are those the video is long enough for. */
@Immutable
data class ShortClipsUi(
    val lengths: ImmutableList<PartLength>,
    val length: PartLength,
    /** The parts that were found, in the order they come in; null while Memix listens. */
    val parts: ImmutableList<ShortClipUi>? = null,
    /** Which part the preview plays, or null. */
    val playing: Int? = null,
    /** While the drafts are made: how many are done, of how many. */
    val making: MakingUi? = null,
) {
    data class MakingUi(val done: Int, val of: Int)
}

/** One part: ticked to become a draft or not, with the picture it starts with once that is read. */
@Immutable
data class ShortClipUi(val part: BestPart, val isTicked: Boolean, val picture: ImageBitmap? = null)
