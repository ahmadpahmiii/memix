package app.memix.engine.video.compositor

import app.memix.core.domain.video.ExportSettings
import app.memix.core.model.project.PixelSize
import app.memix.engine.video.ComposedVideo
import app.memix.engine.video.OverlayPlacement
import app.memix.engine.video.PlacedMain
import app.memix.engine.video.VideoCompositionFactory
import app.memix.engine.video.VideoFraming
import app.memix.engine.video.microsToCMTime
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMutableVideoComposition
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.setColorPrimaries
import platform.AVFoundation.setColorTransferFunction
import platform.AVFoundation.setColorYCbCrMatrix
import platform.Foundation.setValue
import platform.CoreGraphics.CGSizeMake
import platform.CoreImage.CIImage
import platform.CoreMedia.CMTimeMake

/**
 * Turns the placed tracks into the video composition of the custom compositor (P7-04a1a, the seam of `AvCompositionBuilder`): a list of [MemixInstruction]s that
 * cover the composition without a gap, one per stretch in which the same pictures are on screen, drawn by [MemixCompositor]. The preview draws at the canvas size
 * with its [live] edits; an export draws at [frameSize] and [frameRate], and a free one has its [mark].
 */
@OptIn(ExperimentalForeignApi::class)
internal class CompositorFraming private constructor(
    private val live: LiveFrameState?,
    private val frameSize: PixelSize?,
    private val frameRate: Int,
    private val mark: CIImage?,
) : VideoCompositionFactory {
    override fun create(video: ComposedVideo): VideoFraming? {
        val plan = video.plan
        val frame = frameSize ?: PixelSize(plan.canvasWidthPx, plan.canvasHeightPx)
        val recipe = CompositorRecipe(plan, frame, live, mark)
        val segments = segmentsOf(video, frame)
        val composition = AVMutableVideoComposition()
        composition.setRenderSize(CGSizeMake(frame.widthPx.toDouble(), frame.heightPx.toDouble()))
        composition.setFrameDuration(CMTimeMake(1, frameRate))
        composition.setInstructions(segments.map { MemixInstruction(it, recipe) })
        // The class AVFoundation makes the compositor from: the property is typed as the instance protocol in the Kotlin bindings, so it is set by key.
        composition.setValue(compositorClass(), forKey = "customVideoCompositorClass")
        // The pictures are BT.709 (the writer says so too); AVFoundation converts wide-colour and HDR sources to it before handing them over.
        composition.setColorPrimaries(platform.AVFoundation.AVVideoColorPrimaries_ITU_R_709_2)
        composition.setColorTransferFunction(platform.AVFoundation.AVVideoTransferFunction_ITU_R_709_2)
        composition.setColorYCbCrMatrix(platform.AVFoundation.AVVideoYCbCrMatrix_ITU_R_709_2)
        return VideoFraming(composition, recipe::close)
    }

    // Boundaries are where a main piece or an overlay clip starts or ends: between two of them nothing changes in what has to be decoded.
    private fun segmentsOf(video: ComposedVideo, frame: PixelSize): List<FrameSegment> {
        val overlays = overlayDraws(video, frame)
        val cuts = mutableSetOf(0L, video.lengthUs)
        video.main.filter { it.durationUs > 0 }.forEach { piece ->
            cuts += piece.startUs
            cuts += piece.startUs + piece.durationUs
        }
        overlays.forEach { layered ->
            cuts += layered.draw.startUs
            cuts += layered.draw.startUs + layered.draw.clip.durationUs
        }
        val bounds = cuts.filter { it in 0L..video.lengthUs }.sorted()
        return bounds.zipWithNext().filter { (start, end) -> end > start }.map { (start, end) ->
            FrameSegment(start, end, mainFillAt(video, start), overlays.filter { start >= it.draw.startUs && start < it.draw.startUs + it.draw.clip.durationUs }.sortedBy { it.layer }.map { it.draw })
        }
    }

    private class LayeredDraw(val layer: Int, val draw: OverlayDraw)

    private fun overlayDraws(video: ComposedVideo, frame: PixelSize): List<LayeredDraw> {
        val layers = video.plan.overlays
        val videos = video.overlays.map { placed ->
            LayeredDraw(layers.indexOf(placed.layer), OverlayDraw(placed.clip, placed.startUs, placed.track.trackID, turnOf(placed.sourceTrack), OverlayPlacement.of(placed.clip, frame)))
        }
        val stills = video.overlayStills.map { placed ->
            LayeredDraw(layers.indexOf(placed.layer), OverlayDraw(placed.clip, placed.startUs, null, Affine.IDENTITY, OverlayPlacement.of(placed.clip, frame)))
        }
        return videos + stills
    }

    private fun mainFillAt(video: ComposedVideo, timeUs: Long): MainFill {
        val piece: PlacedMain = video.main.lastOrNull { it.startUs <= timeUs && it.durationUs > 0 } ?: return MainFill.Empty
        val clip = piece.clip ?: return MainFill.Empty
        if (clip.isStill) return MainFill.Still(clip)
        val source = piece.sourceTrack ?: return MainFill.Empty
        return MainFill.Video(clip, video.mainTrack.trackID, turnOf(source))
    }

    /** The linear part of the file's preferred transform (top-left space); the translation is worked out per frame from the buffer's size. */
    private fun turnOf(track: AVAssetTrack): Affine = track.preferredTransform.useContents { Affine(a, b, c, d, 0.0, 0.0) }

    companion object {
        /** The preview: the canvas's own size at the default frame rate, with the editor's live edits. No mark, ever. */
        fun forPreview(live: LiveFrameState): VideoCompositionFactory = CompositorFraming(live, null, ExportSettings.DEFAULT_FRAME_RATE, null)

        /** An export: the picture drawn at [size] (the export resolution, the canvas's shape) and read at [frameRate]; [mark] is the free export's watermark. */
        fun forExport(size: PixelSize, frameRate: Int, mark: CIImage?): VideoCompositionFactory = CompositorFraming(null, size, frameRate, mark)
    }
}
