package app.memix.engine.segmentation

import app.memix.core.model.project.CutOutVideoCatalog
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderStatusFailed
import platform.AVFoundation.AVAssetReaderVideoCompositionOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVMutableVideoComposition
import platform.AVFoundation.AVMutableVideoCompositionInstruction
import platform.AVFoundation.AVMutableVideoCompositionLayerInstruction
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.duration
import platform.AVFoundation.naturalSize
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.tracksWithMediaType
import platform.AVFoundation.addMutableTrackWithMediaType
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreGraphics.CGAffineTransformConcat
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGAffineTransformMakeTranslation
import platform.CoreGraphics.CGRectApplyAffineTransform
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMSampleBufferGetImageBuffer
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSError
import platform.Foundation.NSURL

/** The file couldn't be opened or read to the end. */
internal class FrameReadException(message: String) : RuntimeException(message)

/**
 * Plays the video track of a file forward, as fast as AVFoundation decodes, and hands each frame of a range of the 30 fps cut grid ([CutOutVideoCatalog.indexAt]) to a callback
 * as a small upright BGRA picture (P7-07a): the iOS twin of Android's `VideoFrameDecoder`. The track is put in a composition whose frame duration is one grid slot and whose layer
 * instruction applies the file's turn and the shrink to [longSidePx], and an `AVAssetReaderVideoCompositionOutput` reads it. So a 60 fps file gives every second frame, a 24 fps one
 * repeats frames, and every slot of the range has a picture, numbered from the first slot of the range by rounding the sample's time on that exact 1/30 s grid. One instance per run; [close] stops the reader.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosVideoFrameReader(private val file: NSURL, private val longSidePx: Int) : AutoCloseable {
    private var reader: AVAssetReader? = null

    /**
     * Calls [onFrame] with the grid index and the picture of every slot in [range], in order; stops when it returns false or at the end of the range or of the file. The picture
     * is the reader's: valid only during the call. [beforeFrame] runs between frames outside any autorelease pool, so it may wait (the heat, the app in the background) or throw.
     * Throws [FrameReadException] for a file that can't be opened or a reader that fails.
     */
    suspend fun forEachFrame(range: IntRange, beforeFrame: suspend () -> Unit, onFrame: (Int, CVPixelBufferRef) -> Boolean) {
        val output = open(range)
        while (true) {
            coroutineContext.ensureActive()
            beforeFrame()
            var keepGoing = false
            autoreleasepool {
                val sample = output.copyNextSampleBuffer() ?: return@autoreleasepool
                try {
                    val picture = CMSampleBufferGetImageBuffer(sample) ?: return@autoreleasepool
                    val seconds = CMTimeGetSeconds(CMSampleBufferGetPresentationTimeStamp(sample))
                    val index = range.first + (seconds * CutOutVideoCatalog.FRAME_RATE).roundToInt()
                    keepGoing = index in range && onFrame(index, picture)
                } finally {
                    CFRelease(sample)
                }
            }
            if (!keepGoing) break
        }
        if (reader?.status == AVAssetReaderStatusFailed) throw FrameReadException("The reader failed: ${reader?.error?.code}")
    }

    override fun close() {
        reader?.cancelReading()
        reader = null
    }

    private fun open(range: IntRange): AVAssetReaderVideoCompositionOutput {
        val asset = AVURLAsset(file, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val sourceTrack = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack ?: throw FrameReadException("No picture in the file")
        val startUs = CutOutVideoCatalog.timeOf(range.first)
        val fileUs = (CMTimeGetSeconds(asset.duration) * MICROS_PER_SECOND).toLong()
        val lengthUs = min(range.count() * MICROS_PER_SECOND / CutOutVideoCatalog.FRAME_RATE, fileUs - startUs)
        if (lengthUs <= 0) throw FrameReadException("The range starts past the end of the file")

        val composition = AVMutableComposition()
        val track = composition.addMutableTrackWithMediaType(AVMediaTypeVideo, 0) ?: throw FrameReadException("AVFoundation gave no video track")
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            if (!track.insertTimeRange(CMTimeRangeMake(micros(startUs), micros(lengthUs)), sourceTrack, micros(0), error.ptr)) {
                throw FrameReadException("The range couldn't be read: ${error.value?.code}")
            }
        }
        val videoComposition = videoCompositionOf(track, sourceTrack, lengthUs)
        val output = AVAssetReaderVideoCompositionOutput(listOf(track), mapOf<Any?, Any?>(cfKeyOf(kCVPixelBufferPixelFormatTypeKey) to kCVPixelFormatType_32BGRA))
        output.setVideoComposition(videoComposition)
        val made = memScoped<AVAssetReader> {
            val error = alloc<ObjCObjectVar<NSError?>>()
            AVAssetReader(composition, error.ptr)
        }
        // An output the reader refuses raises an Objective-C exception, which Kotlin can't catch: ask first.
        if (!made.canAddOutput(output)) throw FrameReadException("The reader takes no picture output")
        made.addOutput(output)
        reader = made
        if (!made.startReading()) throw FrameReadException("The reader didn't start: ${made.error?.code}")
        return output
    }

    // One instruction over the whole range: the file's turn, then the shrink; the render size is the shrunk, turned picture.
    private fun videoCompositionOf(track: platform.AVFoundation.AVMutableCompositionTrack, source: AVAssetTrack, lengthUs: Long): AVMutableVideoComposition {
        val natural = source.naturalSize.useContents { width to height }
        val turned = CGRectApplyAffineTransform(CGRectMake(0.0, 0.0, natural.first, natural.second), source.preferredTransform)
        val shown = turned.useContents { listOf(origin.x, origin.y, size.width, size.height) }
        val scale = min(1.0, longSidePx / max(shown[2], shown[3]))
        val upright = CGAffineTransformConcat(source.preferredTransform, CGAffineTransformMakeTranslation(-shown[0], -shown[1]))
        val layer = AVMutableVideoCompositionLayerInstruction.videoCompositionLayerInstructionWithAssetTrack(track)
        layer.setTransform(CGAffineTransformConcat(upright, CGAffineTransformMakeScale(scale, scale)), micros(0))
        val instruction = AVMutableVideoCompositionInstruction()
        instruction.setTimeRange(CMTimeRangeMake(micros(0), micros(lengthUs)))
        instruction.setLayerInstructions(listOf(layer))
        return AVMutableVideoComposition().apply {
            setRenderSize(CGSizeMake(max(1.0, (shown[2] * scale).roundToInt().toDouble()), max(1.0, (shown[3] * scale).roundToInt().toDouble())))
            setFrameDuration(CMTimeMake(1, CutOutVideoCatalog.FRAME_RATE))
            setInstructions(listOf(instruction))
        }
    }

    private fun micros(value: Long) = CMTimeMake(value, MICROS_TIMESCALE)

    private companion object {
        const val MICROS_PER_SECOND = 1_000_000L
        const val MICROS_TIMESCALE = 1_000_000
    }
}

// A CoreVideo string constant as the NSString key a Kotlin map needs (the constants come as CFStringRef pointers, which Kotlin would box as a pointer value).
@OptIn(ExperimentalForeignApi::class)
private fun cfKeyOf(constant: kotlinx.cinterop.CPointer<out kotlinx.cinterop.CPointed>?): Any? = platform.Foundation.CFBridgingRelease(CFRetain(constant))
