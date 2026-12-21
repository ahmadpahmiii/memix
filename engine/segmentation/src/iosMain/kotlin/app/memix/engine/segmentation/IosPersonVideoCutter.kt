package app.memix.engine.segmentation

import app.memix.core.domain.Logger
import app.memix.core.domain.cutout.CutOutCacheLayout
import app.memix.core.domain.segmentation.VideoCutOutCoverage
import app.memix.core.domain.segmentation.VideoCutOutEvent
import app.memix.core.domain.segmentation.VideoCutOutFailure
import app.memix.core.domain.segmentation.VideoCutOutRequest
import app.memix.core.model.project.CutOutVideoCatalog
import kotlin.coroutines.cancellation.CancellationException
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSProcessInfoThermalState
import platform.Foundation.thermalState
import platform.Foundation.NSURL

/** The cut stops with [failure]; thrown from the gate between frames and mapped back to an event. */
private class CutStopped(val failure: VideoCutOutFailure) : RuntimeException()

/**
 * The video half of the iOS segmenter (P7-07a), the twin of Android's `PersonVideoCutter`: reads the range of a source file frame by frame ([IosVideoFrameReader]) on the 30 fps
 * grid, cuts each frame with Vision's person model ([IosPersonMaskModel]) and keeps the answers in the cache ([MaskTrackWriter], [IosCutOutFiles]). Frames already in the cache are
 * not cut again, so a run after a cancel, a trim outward or a process death continues where the first stopped. One clip at a time; the same events, the same cache.
 *
 * Between frames it waits while the app is in the background (Vision has no GPU then) and while the phone is hot: serious pauses (the editor says so), critical fails the cut.
 * Everything per frame runs inside the reader's autorelease pool; a collection is asked for every second of footage, because Kotlin can't release the Vision objects by hand.
 */
@OptIn(ExperimentalForeignApi::class, NativeRuntimeApi::class)
internal class IosPersonVideoCutter(
    private val filesDirectory: String,
    private val cacheRoot: String,
    private val cpuDispatcher: CoroutineDispatcher,
    /** The cut's own thread: it blocks for minutes on a decoder and on Vision, so it must not take one of the shared Default threads; one clip is cut at a time. */
    private val cutDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) {
    fun cut(request: VideoCutOutRequest): Flow<VideoCutOutEvent> = channelFlow {
        val event = withContext(cutDispatcher) { runCatchingFailures { this@channelFlow.cutRange(request) } }
        send(event)
    }

    private suspend fun ProducerScope<VideoCutOutEvent>.cutRange(request: VideoCutOutRequest): VideoCutOutEvent {
        val source = NSURL.fileURLWithPath("$filesDirectory/${request.sourcePath}")
        if (!NSFileManager.defaultManager.fileExistsAtPath("$filesDirectory/${request.sourcePath}")) return VideoCutOutEvent.Failed(VideoCutOutFailure.UNREADABLE)
        val range = CutOutCacheLayout.frameRange(request.fromUs, request.toUs)
        val files = IosCutOutFiles(cacheRoot, request.sourcePath)
        files.touch()
        if (files.coverage(range).isComplete) return VideoCutOutEvent.Finished(files.personShare(range))
        if (!IosCutOutFiles.hasRoom(cacheRoot, MIN_FREE_BYTES)) return VideoCutOutEvent.Failed(VideoCutOutFailure.STORAGE)
        send(VideoCutOutEvent.Progress(files.coverage(range).fraction))
        IosPersonMaskModel().use { model -> IosVideoFrameReader(source, CutOutVideoCatalog.MASK_LONG_SIDE_PX).use { reader -> decodeAndCut(reader, model, files, range) } }
        GC.schedule()
        return if (files.coverage(range).isComplete) VideoCutOutEvent.Finished(files.personShare(range)) else VideoCutOutEvent.Failed(VideoCutOutFailure.UNREADABLE)
    }

    private suspend fun ProducerScope<VideoCutOutEvent>.decodeAndCut(reader: IosVideoFrameReader, model: IosPersonMaskModel, files: IosCutOutFiles, range: IntRange) {
        val writer = MaskTrackWriter(files)
        var lastReported = -1
        reader.forEachFrame(range, beforeFrame = { waitUntilFit() }) { index, frame ->
            if (files.has(index)) {
                writer.skipCached(index)
            } else {
                val mask = model.maskOf(frame)
                if (mask != null) writer.put(index, mask, mask.holdsPerson(CutOutVideoCatalog.PERSON_FRAME_SHARE))
            }
            val percent = (index - range.first + 1) * PERCENT / range.count()
            if (percent != lastReported) {
                lastReported = percent
                trySend(VideoCutOutEvent.Progress(percent / PERCENT.toFloat()))
            }
            if ((index - range.first) % FRAMES_PER_COLLECTION == 0) GC.schedule()
            index < range.last
        }
        // On a failure the frames still waiting are left unwritten (the exception skips this), so a resume cuts them again.
        writer.finish()
    }

    // Waits out a background app and a hot phone (telling the editor once about the heat); a critical phone stops the cut. In short slices, so a cancel lands within one.
    private suspend fun ProducerScope<VideoCutOutEvent>.waitUntilFit() {
        var told = false
        while (true) {
            ensureActive()
            val thermal = NSProcessInfo.processInfo.thermalState.value
            if (thermal >= NSProcessInfoThermalState.NSProcessInfoThermalStateCritical.value) throw CutStopped(VideoCutOutFailure.THERMAL)
            val hot = thermal >= NSProcessInfoThermalState.NSProcessInfoThermalStateSerious.value
            if (!hot && AppForeground.isActive) return
            if (hot && !told) {
                told = true
                send(VideoCutOutEvent.CoolingDown)
            }
            delay(WAIT_SLICE_MS)
        }
    }

    private inline fun runCatchingFailures(block: () -> VideoCutOutEvent): VideoCutOutEvent = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: CutStopped) {
        VideoCutOutEvent.Failed(e.failure)
    } catch (e: CutOutFileException) {
        logger.error(TAG, "cache write failed", e)
        VideoCutOutEvent.Failed(if (e.noSpace) VideoCutOutFailure.STORAGE else VideoCutOutFailure.UNREADABLE)
    } catch (e: FrameReadException) {
        logger.error(TAG, "frames couldn't be read", e)
        VideoCutOutEvent.Failed(VideoCutOutFailure.UNREADABLE)
    } catch (e: VisionException) {
        logger.error(TAG, "Vision failed (code ${e.code})", e)
        VideoCutOutEvent.Failed(VideoCutOutFailure.UNAVAILABLE)
    } catch (e: OutOfMemoryError) {
        logger.error(TAG, "out of memory", e)
        VideoCutOutEvent.Failed(VideoCutOutFailure.MEMORY)
    } catch (e: RuntimeException) {
        logger.error(TAG, "cut failed", e)
        VideoCutOutEvent.Failed(VideoCutOutFailure.UNAVAILABLE)
    }

    /** How much of [request]'s range is cached; one stat per frame. */
    suspend fun coverage(request: VideoCutOutRequest): VideoCutOutCoverage = withContext(cpuDispatcher) {
        IosCutOutFiles(cacheRoot, request.sourcePath).coverage(CutOutCacheLayout.frameRange(request.fromUs, request.toUs))
    }

    /** Cuts the cache back to its limit; the clips of [keepSourcePaths] stay. */
    suspend fun trim(keepSourcePaths: Set<String>) = withContext(cpuDispatcher) {
        IosCutOutFiles.trim(cacheRoot, keepSourcePaths.map { CutOutCacheLayout.folderName(it) }.toSet(), CutOutVideoCatalog.CACHE_MAX_BYTES)
    }

    private companion object {
        const val TAG = "IosPersonVideoCutter"
        const val MIN_FREE_BYTES = 64L * 1024 * 1024
        const val PERCENT = 100
        const val WAIT_SLICE_MS = 250L
        const val FRAMES_PER_COLLECTION = CutOutVideoCatalog.FRAME_RATE
    }
}
