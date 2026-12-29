package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

/** The Moments sheet (L-31): its [tiles], and [placingId], the moment that was tapped and is on its way to the timeline. */
@Immutable
data class MomentsSheetUi(val tiles: ImmutableList<MomentTileUi>, val placingId: String? = null)

/** One moment's tile; [picturePath] is its sticker, once it is on the phone (Replay has none, L-37). */
@Immutable
data class MomentTileUi(val id: String, val picturePath: String?)
