package app.memix.engine.video

import app.memix.core.domain.video.EXPORT_FRAME_RATES
import app.memix.core.domain.video.ExportCapabilities
import app.memix.core.domain.video.ExportChoice
import app.memix.core.domain.video.ExportOption
import app.memix.core.domain.video.ExportResolution
import app.memix.core.domain.video.VideoCodec
import app.memix.core.domain.video.requestedVideoBitrateBps
import app.memix.core.model.project.PixelSize

/**
 * What an iPhone can export for a canvas: the same table as Android's scanner, answered from Apple's hardware encoder limits instead of a codec list (every
 * iPhone iOS 17 runs on has hardware H.264 and HEVC). H.264 first, because it plays everywhere; HEVC only for a frame whose long side is past H.264's 4096
 * pixels (an extreme canvas shape at 4K). Both sides are even, the shape moves under 1%; the bitrate is the shared request. A frame past HEVC's 8192 is
 * refused, and a resolution no canvas shape can reach reads as "the phone can't". No scan: the answer is a pure function of the canvas, so it never waits.
 */
internal object IosExportCapabilities {
    /** The shape every phone's encoder is built for, to tell "the phone can't" from "this shape can't" as Android's scanner does. */
    private val STANDARD_SHAPE = PixelSize(1920, 1080)

    private const val H264_MAX_LONG_SIDE_PX = 4096
    private const val HEVC_MAX_LONG_SIDE_PX = 8192

    fun forCanvas(canvas: PixelSize): ExportCapabilities {
        val standard = ExportResolution.entries.filterTo(HashSet()) { optionFor(scaledToShortSide(STANDARD_SHAPE, it.shortSidePx), it, EXPORT_FRAME_RATES.first()) != null }
        val options = buildMap {
            for (resolution in ExportResolution.entries) {
                val frame = scaledToShortSide(canvas, resolution.shortSidePx)
                for (frameRate in EXPORT_FRAME_RATES) optionFor(frame, resolution, frameRate)?.let { put(ExportChoice(resolution, frameRate), it) }
            }
        }
        // A copy into Photos follows the file Memix keeps, so a save needs room for both (the sheet doubles its space check).
        return ExportCapabilities(options, standard, writesStraightToGallery = false)
    }

    private fun optionFor(frame: PixelSize, resolution: ExportResolution, frameRate: Int): ExportOption? {
        val longSide = maxOf(frame.widthPx, frame.heightPx)
        val codec = when {
            longSide <= H264_MAX_LONG_SIDE_PX -> VideoCodec.H264
            longSide <= HEVC_MAX_LONG_SIDE_PX -> VideoCodec.HEVC
            else -> return null
        }
        return ExportOption(codec, frame, requestedVideoBitrateBps(resolution, frameRate))
    }
}
