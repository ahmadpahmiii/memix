package app.memix.engine.video

import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVAssetWriter
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAssetWriterInputPixelBufferAdaptor
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVKeyValueStatusLoaded
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.AVVideoCodecKey
import platform.AVFoundation.AVVideoCodecTypeH264
import platform.AVFoundation.AVVideoHeightKey
import platform.AVFoundation.AVVideoWidthKey
import platform.AVFoundation.loadValuesAsynchronouslyForKeys
import platform.AVFoundation.statusOfValueForKey
import platform.AVFoundation.tracksWithMediaType
import platform.CoreMedia.CMTimeMake
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferPoolCreatePixelBuffer
import platform.CoreVideo.CVPixelBufferRefVar
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferHeightKey
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelBufferWidthKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.posix.memset

/**
 * A tiny black H.264 clip, the real media under the time of photos and gaps on the main video track. A composition whose main track holds only empty time has no
 * video for the export's reader to run the compositor on; with this clip stretched (`scaleTimeRange`) over those ranges every composition has real media. The
 * compositor never lists the track for such a range, so nothing is decoded there and the picture is drawn by the compositor.
 *
 * Made once with `AVAssetWriter` under Caches (a few frames of 32 x 32, a few KB) and reused; made again if the system cleared the folder.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal object BlackFiller {
    /** The clip's video track and its length, µs. */
    class Source(val track: AVAssetTrack, val durationUs: Long)

    private val mutex = Mutex()

    /** The filler's track, or null when it can't be made (the caller then leaves the time empty, as before). */
    suspend fun open(): Source? = try {
        mutex.withLock { withContext(Dispatchers.Default) { fileOrMake()?.let { load(it) } } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend fun load(url: NSURL): Source? {
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val keys = listOf("tracks", "duration")
        suspendCancellableCoroutine { continuation -> asset.loadValuesAsynchronouslyForKeys(keys) { continuation.resume(Unit) } }
        if (!keys.all { asset.statusOfValueForKey(it, error = null) == AVKeyValueStatusLoaded }) return null
        val track = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack ?: return null
        return Source(track, cmTimeToMicros(asset.duration))
    }

    private suspend fun fileOrMake(): NSURL? {
        val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
        val files = NSFileManager.defaultManager
        val final = NSURL.fileURLWithPath("$caches/$FILE_NAME")
        val size = (files.attributesOfItemAtPath(final.path.orEmpty(), null)?.get(NSFileSize) as? Number)?.toLong() ?: 0L
        if (size > 0L) return final
        val part = NSURL.fileURLWithPath("$caches/$FILE_NAME.part")
        files.removeItemAtURL(part, null)
        if (!write(part)) {
            files.removeItemAtURL(part, null)
            return null
        }
        files.removeItemAtURL(final, null)
        return if (files.moveItemAtURL(part, final, null)) final else null
    }

    private suspend fun write(destination: NSURL): Boolean {
        val writer = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            AVAssetWriter(destination, AVFileTypeMPEG4, error.ptr)
        } ?: return false
        val settings = mapOf<Any?, Any?>(AVVideoCodecKey to AVVideoCodecTypeH264, AVVideoWidthKey to SIZE_PX, AVVideoHeightKey to SIZE_PX)
        val input = AVAssetWriterInput.assetWriterInputWithMediaType(AVMediaTypeVideo, settings)
        input.setExpectsMediaDataInRealTime(false)
        val attributes = mapOf<Any?, Any?>(
            cfKey(kCVPixelBufferPixelFormatTypeKey) to kCVPixelFormatType_32BGRA,
            cfKey(kCVPixelBufferWidthKey) to SIZE_PX,
            cfKey(kCVPixelBufferHeightKey) to SIZE_PX,
        )
        val adaptor = AVAssetWriterInputPixelBufferAdaptor.assetWriterInputPixelBufferAdaptorWithAssetWriterInput(input, attributes)
        writer.addInput(input)
        if (!writer.startWriting()) return false
        writer.startSessionAtSourceTime(microsToCMTime(0L))
        for (frame in 0 until FRAMES) {
            while (!input.readyForMoreMediaData) delay(WAIT_MS)
            if (!appendBlackFrame(adaptor, frame)) {
                writer.cancelWriting()
                return false
            }
        }
        input.markAsFinished()
        finish(writer)
        return writer.error == null
    }

    private fun appendBlackFrame(adaptor: AVAssetWriterInputPixelBufferAdaptor, index: Int): Boolean = memScoped {
        val pool = adaptor.pixelBufferPool ?: return@memScoped false
        val out = alloc<CVPixelBufferRefVar>()
        if (CVPixelBufferPoolCreatePixelBuffer(null, pool, out.ptr) != 0) return@memScoped false
        val buffer = out.value ?: return@memScoped false
        try {
            CVPixelBufferLockBaseAddress(buffer, 0u)
            memset(CVPixelBufferGetBaseAddress(buffer), 0, CVPixelBufferGetBytesPerRow(buffer) * CVPixelBufferGetHeight(buffer))
            CVPixelBufferUnlockBaseAddress(buffer, 0u)
            adaptor.appendPixelBuffer(buffer, withPresentationTime = CMTimeMake(index.toLong(), FRAME_RATE))
        } finally {
            CVPixelBufferRelease(buffer)
        }
    }

    private const val FILE_NAME = "black-filler-v1.mp4"
    private const val SIZE_PX = 32
    private const val FRAMES = 6
    private const val FRAME_RATE = 30
    private const val WAIT_MS = 2L
}
