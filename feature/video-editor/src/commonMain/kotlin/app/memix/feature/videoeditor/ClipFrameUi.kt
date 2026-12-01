package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.domain.project.interpolatedLook
import app.memix.core.domain.project.mainClipBox
import app.memix.core.model.project.ClipFrameCatalog
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.ui.layers.GestureTarget
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/**
 * A main clip as the stage knows it (P4-16, spec D4): where it is drawn (its framing, over its Fit or Fill) and the size of its own box at scale 1 in canvas
 * pixels, which sizes its selection frame and its touch area. The stage's gestures treat the selected one like an overlay, and snap its sides to the canvas
 * edges too. Only the selected clip takes touches, and only while the playhead is inside it.
 */
@Immutable
data class MainClipUi(
    val itemId: String,
    val startUs: Long,
    val endUs: Long,
    override val transform: Transform,
    override val boxWidthPx: Float,
    override val boxHeightPx: Float,
    /** How the clip fills the canvas: the Fill or Fit tool names the other one (spec P4-16 → Tool bars). */
    val fit: FrameFit = FrameFit.FIT,
    /** The clip's keyframes (counted from its start); empty when it has none. The stage follows them under the playhead. */
    val keyframes: ImmutableList<Keyframe> = persistentListOf(),
) : GestureTarget {
    override val id: String get() = itemId
    override val scaleRange: ClosedFloatingPointRange<Float> get() = ClipFrameCatalog.SCALE_RANGE

    // The video editor has no locked layers.
    override val locked: Boolean get() = false
    override val centerRange: ClosedFloatingPointRange<Float> get() = if (keyframes.isEmpty()) 0f..1f else KeyframeCatalog.CENTER_RANGE
    override val snapsToEdges: Boolean get() = true
    override val keepsHandleOnStage: Boolean get() = true

    /** This clip as it looks at [timeUs]: its framing from the keyframes when it has them. */
    fun atTime(timeUs: Long): MainClipUi {
        if (keyframes.isEmpty()) return this
        val look = interpolatedLook(keyframes, timeUs - startUs) ?: return this
        return copy(transform = look.transform)
    }

    /** Whether the playhead at [timeUs] is inside the clip, so its frame and handle show. */
    fun isShownAt(timeUs: Long): Boolean = timeUs >= startUs && timeUs < endUs
}

/** Every main clip of [this] project for the stage, in time order. */
internal fun Project.mainClipUis(): ImmutableList<MainClipUi> {
    val canvasSize = PixelSize(canvas.widthPx, canvas.heightPx)
    return video?.tracks.orEmpty()
        .filter { it.kind == TrackKind.MAIN_VIDEO }
        .flatMap { track -> track.items.filterIsInstance<MediaClip>() }
        .sortedBy { it.startUs }
        .map { clip ->
            val box = mainClipBox(clip, canvasSize)
            MainClipUi(clip.id, clip.startUs, clip.startUs + clip.durationUs, clip.transform, box.first, box.second, clip.fit, clip.keyframes.toImmutableList())
        }
        .toImmutableList()
}

/**
 * The Crop screen over the editor (P4-16): clip [itemId]'s [picture] (null while the frame decodes), the size the file shows at, the [initial] crop, turns and
 * mirrors (the clip's color look passes through untouched), and the canvas's shape for the Canvas tile.
 */
@Immutable
class ClipCropUi(
    val itemId: String,
    val picture: ImageBitmap?,
    val pictureSize: PixelSize,
    val initial: ImageEdit,
    val canvasAspect: Float,
)

/** The Position panel of main clip [itemId] (P4-16): [keyed] when the clip has keyframes, so the panel says so and its ranges widen. */
@Immutable
data class ClipPositionUi(val itemId: String, val keyed: Boolean = false)
