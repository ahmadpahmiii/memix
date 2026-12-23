package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.domain.project.interpolatedLook
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PhotoCatalog
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.model.project.stickerSizeAtScaleOne
import app.memix.core.ui.layers.GestureTarget
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/**
 * A sticker as the stage knows it (spec P4-12 → The stage): where it is, when it shows, and its box at scale 1 in canvas pixels, the picture's own shape sized by the photo
 * editor's sticker rule. The frame, handle and touch area are that un-animated box, so a transparent edge is part of it. The stage's gestures treat it like an overlay: its
 * sides snap to the canvas edges and its handle is kept whole on the stage.
 */
@Immutable
data class StickerUi(
    val itemId: String,
    val startUs: Long,
    val endUs: Long,
    override val transform: Transform,
    val opacity: Float,
    override val boxWidthPx: Float,
    override val boxHeightPx: Float,
    val media: MediaRef,
    /** The sticker's keyframes (counted from its start); empty when it has none. The stage follows them under the playhead (P4-02b). */
    val keyframes: ImmutableList<Keyframe> = persistentListOf(),
    val animated: Boolean = false,
) : GestureTarget {
    override val id: String get() = itemId
    override val scaleRange: ClosedFloatingPointRange<Float> get() = PhotoCatalog.STICKER_SCALE_RANGE

    // The video editor has no locked layers.
    override val locked: Boolean get() = false
    override val centerRange: ClosedFloatingPointRange<Float> get() = if (keyframes.isEmpty()) 0f..1f else KeyframeCatalog.CENTER_RANGE
    override val snapsToEdges: Boolean get() = true
    override val keepsHandleOnStage: Boolean get() = true

    /** This sticker as it looks at [timeUs]: its place and opacity from the keyframes when it has them. */
    fun atTime(timeUs: Long): StickerUi {
        if (keyframes.isEmpty()) return this
        val look = interpolatedLook(keyframes, timeUs - startUs) ?: return this
        return copy(transform = look.transform, opacity = look.opacity)
    }

    /** Whether it shows at [timeUs]. */
    fun isShownAt(timeUs: Long): Boolean = timeUs >= startUs && timeUs < endUs
}

/** What a finger or a held Position arrow has put a sticker at, drawn by the editor's stand-in until the preview shows the commit. */
@Immutable
data class StickerStandInUi(val itemId: String, val transform: Transform, val opacity: Float)

/** Every sticker of [this] project, back to front (lane order, then start), for the canvas; one whose picture has no known size is a square. */
internal fun Project.stickerUis(): ImmutableList<StickerUi> {
    val canvasSize = PixelSize(canvas.widthPx, canvas.heightPx)
    return video?.tracks.orEmpty()
        .filter { it.kind == TrackKind.STICKER }
        .flatMap { track -> track.items.filterIsInstance<StickerItem>().sortedBy { it.startUs } }
        .map { item ->
            val box = stickerSizeAtScaleOne(item.source.pixelSize, canvasSize)
            StickerUi(item.id, item.startUs, item.startUs + item.durationUs, item.transform, item.opacity, box.width, box.height, item.source, item.keyframes.toImmutableList(), item.isAnimated)
        }
        .toImmutableList()
}
