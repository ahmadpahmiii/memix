package app.memix.engine.video

import app.memix.core.model.project.FrameFit
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.preferredTransform
import platform.CoreGraphics.CGAffineTransform
import platform.CoreGraphics.CGAffineTransformConcat
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGAffineTransformMakeTranslation

/**
 * The built-in fit of a video track into a canvas, for the one place that still draws with AVFoundation's own instructions: the reversed copy's all-intra
 * re-encode (`IosReverseCopyMaker`). The project's preview and export are drawn by the custom compositor (`CompositorFraming`, P7-04a1a), which replaced this
 * object's video composition.
 */
@OptIn(ExperimentalForeignApi::class)
internal object FitFillFraming {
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
