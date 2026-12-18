package app.memix.engine.video.compositor

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVVideoCompositionInstructionProtocol
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeRange
import platform.CoreMedia.CMTimeRangeFromTimeToTime
import platform.CoreMedia.CMTimeRangeMake
import platform.darwin.NSObject
import app.memix.engine.video.microsToCMTime

/**
 * One instruction of the video composition: the stretch of time [segment] covers and the tracks it needs decoded. AVFoundation hands it back inside every request
 * ([MemixCompositor.startVideoCompositionRequest]), so the compositor itself keeps no state: AVFoundation makes it with a bare `init`, which doesn't run a Kotlin
 * constructor. Everything a frame needs hangs off [recipe].
 */
@OptIn(ExperimentalForeignApi::class)
internal class MemixInstruction(val segment: FrameSegment, val recipe: CompositorRecipe, endTime: CValue<CMTime>? = null) : NSObject(), AVVideoCompositionInstructionProtocol {
    // The last instruction ends exactly at the composition's own duration ([endTime]), which AVFoundation checks and a µs rounding could miss by a tick.
    private val range: CValue<CMTimeRange> =
        if (endTime != null) CMTimeRangeFromTimeToTime(microsToCMTime(segment.startUs), endTime)
        else CMTimeRangeMake(microsToCMTime(segment.startUs), microsToCMTime(segment.endUs - segment.startUs))
    private val trackIds: List<Int> = segment.requiredTrackIds

    override fun timeRange(): CValue<CMTimeRange> = range

    // Post-processing (Core Animation) is never used: the watermark and everything else is drawn by the compositor.
    override fun enablePostProcessing(): Boolean = false

    override fun containsTweening(): Boolean = false

    override fun requiredSourceTrackIDs(): List<*> = trackIds

    // No pass-through: every frame is composed.
    override fun passthroughTrackID(): Int = NO_TRACK
}

// Not a companion constant: a companion of a subclass of an Objective-C class can't hold fields.
private const val NO_TRACK = 0
