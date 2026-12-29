package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.collections.immutable.ImmutableList

/**
 * The Countdown sheet (L-40): the [clips] in play order, the first with the highest number. [title] is null until there is a countdown, and the sheet then offers
 * "Top 5"; [isMade]: the button updates the one that is there.
 */
@Immutable
data class CountdownSheetUi(val title: String?, val clips: ImmutableList<CountdownClipUi>, val isMade: Boolean)

/** One clip with its [number]; [picture] is its first frame, once it has been read. */
@Immutable
data class CountdownClipUi(val clipId: String, val number: Int, val name: String, val picture: ImageBitmap? = null)
