package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.model.project.EffectSpot
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Pick a spot (L-30, spec docs/ux/specs/L-30-pick-a-spot.md): the square on the stage for item [itemId], a Motion effect that will happen there, or, when it [follows], a sticker or caption
 * that will move along with what is in it. [heads] are the squares on the faces Memix found in this frame, biggest first. [progress] is how much of the video has been looked at (0 to 1)
 * while it follows, null before that.
 */
@Immutable
data class SpotUi(
    val itemId: String,
    val follows: Boolean,
    val spot: EffectSpot,
    val heads: ImmutableList<EffectSpot> = persistentListOf(),
    val progress: Float? = null,
) {
    /** The square is on a face Memix found, where it put it. */
    val isOnHead: Boolean get() = spot in heads
}
