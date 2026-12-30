package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.EffectSpot
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Pick a spot (L-30, spec docs/ux/specs/L-30-pick-a-spot.md): the square on the stage for item [itemId], a Motion effect that will happen there, or, when it [follows], a sticker or caption
 * that will move along with what is in it. [heads] are the squares on the faces Memix found in this frame, biggest first. [progress] is how much of the video has been looked at (0 to 1)
 * while it follows, null before that. When it [reframes], the item is a main clip that will fill the frame and keep what is in the square in sight (L-51); its whole picture shows meanwhile.
 * With a [censor] the item is a clip, and what is in the square will be hidden in it (L-46).
 */
@Immutable
data class SpotUi(
    val itemId: String,
    val follows: Boolean,
    val spot: EffectSpot,
    val heads: ImmutableList<EffectSpot> = persistentListOf(),
    val progress: Float? = null,
    val censor: CensorPick? = null,
    val reframes: Boolean = false,
) {
    /** The square is on a face Memix found, where it put it. */
    val isOnHead: Boolean get() = spot in heads
}

/** What the Censor panel is on (L-46): square [chosenId] of the clip, or a new one that will hide with [mode]. On a clip whose picture [isStill] there is nothing to follow. */
@Immutable
data class CensorPick(val chosenId: String?, val mode: CensorMode, val isStill: Boolean)

/** One square a clip has already (L-46), as the timeline and the panel know it. */
@Immutable
data class CensorUi(val id: String, val mode: CensorMode)
