package app.memix.engine.video.steady

import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.steady.FilmPicture
import app.memix.core.domain.steady.FilmPictures
import app.memix.engine.video.IosAppFiles
import app.memix.engine.video.awaitForeground
import app.memix.engine.video.cfKey
import app.memix.engine.video.cmTimeToMicros
import app.memix.engine.video.microsToCMTime
import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.plus
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderStatusFailed
import platform.AVFoundation.AVAssetReaderTrackOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.tracksWithMediaType
import platform.CoreFoundation.CFRelease
import platform.CoreMedia.CMSampleBufferGetImageBuffer
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreVideo.CVPixelBufferGetBaseAddressOfPlane
import platform.CoreVideo.CVPixelBufferGetBytesPerRowOfPlane
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferGetWidth
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange
import platform.Foundation.NSError
import platform.posix.memcpy

/**
 * Goes through a video file with `AVAssetReader` and reads the brightness of every picture (L-58), the iOS twin of Android's `AndroidFilmPictures`: the track itself, not a composition of it, so
 * that every picture comes with the time the file gives it. Waits while the app is not in front, where the decoder is taken away. Runs on the caller's dispatcher and blocks it.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosFilmPictures(private val logger: Logger) : FilmPictures {
    override suspend fun read(path: String, fromUs: Long, toUs: Long, longSidePx: Int, onPicture: (FilmPicture) -> Unit): Outcome<Unit> {
        val url = IosAppFiles.existingFile(path) ?: return Outcome.Failure(AppError.NotFound)
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val track = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack ?: return failed("no picture in the file")
        val reader = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            AVAssetReader(asset, error.ptr)
        } ?: return failed("no reader")
        val output = AVAssetReaderTrackOutput(track, mapOf<Any?, Any?>(cfKey(kCVPixelBufferPixelFormatTypeKey) to kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange))
        output.setAlwaysCopiesSampleData(false)
        // An output the reader refuses raises an Objective-C exception, which Kotlin can't catch: ask first.
        if (!reader.canAddOutput(output)) return failed("the reader takes no picture output")
        reader.addOutput(output)
        reader.setTimeRange(CMTimeRangeMake(microsToCMTime(fromUs), microsToCMTime(toUs - fromUs)))
        val turn = track.preferredTransform.useContents { listOf(a, b, c, d).map { it.roundToInt() } }
        var hasFailed = false
        try {
            awaitForeground()
            if (!reader.startReading()) return failed("it didn't start (${reader.error?.code})")
            while (true) {
                currentCoroutineContext().ensureActive()
                awaitForeground()
                val isMore = autoreleasepool {
                    val sample = output.copyNextSampleBuffer() ?: return@autoreleasepool false
                    try {
                        CMSampleBufferGetImageBuffer(sample)?.let { onPicture(DecodedPicture(cmTimeToMicros(CMSampleBufferGetPresentationTimeStamp(sample)), it, turn, longSidePx)) }
                        true
                    } finally {
                        CFRelease(sample)
                    }
                }
                if (!isMore) break
            }
            hasFailed = reader.status == AVAssetReaderStatusFailed
        } finally {
            reader.cancelReading()
        }
        return if (hasFailed) failed("it broke off (${reader.error?.code})") else Outcome.Success(Unit)
    }

    private fun failed(why: String): Outcome<Unit> {
        logger.debug(TAG, "The pictures can't be read: $why")
        return Outcome.Failure(AppError.Unexpected(IllegalStateException(why)))
    }

    private class DecodedPicture(override val timeUs: Long, private val buffer: CVPixelBufferRef, turn: List<Int>, longSidePx: Int) : FilmPicture {
        private val codedWidth = CVPixelBufferGetWidth(buffer).toInt()
        private val shrinker = GrayShrinker(codedWidth, CVPixelBufferGetHeight(buffer).toInt(), turn[0], turn[1], turn[2], turn[3], longSidePx)
        override val width = shrinker.width
        override val height = shrinker.height

        override fun levels(): FloatArray {
            CVPixelBufferLockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
            try {
                val rowBytes = CVPixelBufferGetBytesPerRowOfPlane(buffer, 0u).toLong()
                val bytes = CVPixelBufferGetBaseAddressOfPlane(buffer, 0u)?.reinterpret<ByteVar>() ?: return FloatArray(width * height)
                return shrinker.shrink(codedWidth, pixelBytes = 1) { row, into -> into.usePinned { memcpy(it.addressOf(0), bytes + row * rowBytes, codedWidth.convert()) } }
            } finally {
                CVPixelBufferUnlockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
            }
        }
    }

    private companion object {
        const val TAG = "FilmPictures"
    }
}
