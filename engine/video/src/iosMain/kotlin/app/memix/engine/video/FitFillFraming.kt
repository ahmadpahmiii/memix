package app.memix.engine.video

import app.memix.core.domain.video.ExportSettings
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.PixelSize
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMutableVideoComposition
import platform.AVFoundation.AVMutableVideoCompositionInstruction
import platform.AVFoundation.AVMutableVideoCompositionLayerInstruction
import platform.AVFoundation.AVVideoComposition
import platform.AVFoundation.preferredTransform
import platform.CoreGraphics.CGAffineTransform
import platform.CoreGraphics.CGAffineTransformConcat
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGAffineTransformMakeTranslation
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeRangeMake

/**
 * The stand-in for the compositor of P7-04a1: one built-in instruction per piece of the main video sequence, each main clip upright and fitted or filled
 * into the canvas, centered. Draws no overlay, photo, caption, mask, key, look, effect or background (black shows around a Fit clip), which is what P7-04a1
 * adds by replacing this factory. Its job until then is that a project with videos of any shape and turn looks right on the canvas's own ratio.
 */
@OptIn(ExperimentalForeignApi::class)
internal object FitFillFraming : VideoCompositionFactory {
    /** The preview's framing: the canvas's own size at the default frame rate. */
    override fun create(video: ComposedVideo): AVVideoComposition? =
        frame(video, video.plan.canvasWidthPx, video.plan.canvasHeightPx, ExportSettings.DEFAULT_FRAME_RATE)

    /** The export's framing: the same picture drawn at [size] (the export resolution, same shape as the canvas) and read at [frameRate] frames a second. */
    fun forExport(size: PixelSize, frameRate: Int): VideoCompositionFactory =
        VideoCompositionFactory { video -> frame(video, size.widthPx, size.heightPx, frameRate) }

    private fun frame(video: ComposedVideo, widthPx: Int, heightPx: Int, frameRate: Int): AVVideoComposition? {
        val pieces = video.main.filter { it.durationUs > 0 }
        if (pieces.isEmpty()) return null
        val instructions = pieces.mapIndexed { index, piece ->
            // The last instruction reaches the end of the composition: AVFoundation refuses instructions that stop short of it.
            val endUs = if (index == pieces.lastIndex) max(video.lengthUs, piece.startUs + piece.durationUs) else piece.startUs + piece.durationUs
            val instruction = AVMutableVideoCompositionInstruction()
            instruction.setTimeRange(CMTimeRangeMake(microsToCMTime(piece.startUs), microsToCMTime(endUs - piece.startUs)))
            val sourceTrack = piece.sourceTrack
            val clip = piece.clip
            if (sourceTrack != null && clip != null) {
                val layer = AVMutableVideoCompositionLayerInstruction.videoCompositionLayerInstructionWithAssetTrack(video.mainTrack)
                layer.setTransform(fittedTransform(sourceTrack, widthPx.toDouble(), heightPx.toDouble(), clip.fit), microsToCMTime(piece.startUs))
                instruction.setLayerInstructions(listOf(layer))
            }
            instruction
        }
        val composition = AVMutableVideoComposition()
        composition.setRenderSize(CGSizeMake(widthPx.toDouble(), heightPx.toDouble()))
        composition.setFrameDuration(CMTimeMake(1, frameRate))
        composition.setInstructions(instructions)
        return composition
    }

    /** The file's own turn (its preferred transform), then a scale that fits or fills the canvas, then a move that centers it. */
    internal fun fittedTransform(track: AVAssetTrack, canvasWidth: Double, canvasHeight: Double, fit: FrameFit): CValue<CGAffineTransform> {
        val shown = track.shownSize()
        val shownWidth = shown.width
        val shownHeight = shown.height
        if (shownWidth <= 0.0 || shownHeight <= 0.0) return track.preferredTransform
        val scale = when (fit) {
            FrameFit.FIT -> min(canvasWidth / shownWidth, canvasHeight / shownHeight)
            FrameFit.FILL -> max(canvasWidth / shownWidth, canvasHeight / shownHeight)
        }
        val moveX = (canvasWidth - shownWidth * scale) / 2.0
        val moveY = (canvasHeight - shownHeight * scale) / 2.0
        return CGAffineTransformConcat(
            track.preferredTransform,
            CGAffineTransformConcat(CGAffineTransformMakeScale(scale, scale), CGAffineTransformMakeTranslation(moveX, moveY)),
        )
    }
}
