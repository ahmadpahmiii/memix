package app.memix.engine.segmentation

import android.content.Context
import android.os.PowerManager
import app.memix.core.domain.Logger
import app.memix.core.domain.cutout.CutOutCacheLayout
import app.memix.core.domain.segmentation.VideoCutOutCoverage
import app.memix.core.domain.segmentation.VideoCutOutEvent
import app.memix.core.domain.segmentation.VideoCutOutFailure
import app.memix.core.domain.segmentation.VideoCutOutRequest
import app.memix.core.model.project.CutOutVideoCatalog
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * The video half of the Android segmenter (P4-13): decodes the range of a source file frame by frame ([VideoFrameDecoder]), cuts each frame on the 30 fps grid
 * with the person model ([PersonMaskModel]), and keeps the answers in the cache ([MaskTrackWriter], [CutOutCacheFiles]). Frames already in the cache are not cut
 * again, so a second run after a cancel, a trim outward or a process death continues where the first stopped. One clip at a time.
 *
 * The phone's heat is watched between frames: severe pauses the work (the editor says so), emergency fails it.
 */
internal class PersonVideoCutter(
    private val context: Context,
    private val filesDir: File,
    private val cacheRoot: File,
    private val cpuDispatcher: CoroutineDispatcher,
    /** The cut's own thread: it blocks for minutes on a decoder, so it must not take one of the shared Default threads; one clip is cut at a time. */
    private val cutDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) {
    fun cut(request: VideoCutOutRequest): Flow<VideoCutOutEvent> = channelFlow {
        val event = withContext(cutDispatcher) { runCatchingFailures { this@channelFlow.cutRange(request) } }
        send(event)
    }

    // The cut itself, for the whole range; the last event of the run.
    private suspend fun ProducerScope<VideoCutOutEvent>.cutRange(request: VideoCutOutRequest): VideoCutOutEvent {
        val source = File(filesDir, request.sourcePath)
        if (!source.isFile) return VideoCutOutEvent.Failed(VideoCutOutFailure.UNREADABLE)
        val range = CutOutCacheLayout.frameRange(request.fromUs, request.toUs)
        val files = CutOutCacheFiles(cacheRoot, request.sourcePath)
        files.touch()
        if (files.coverage(range).isComplete) return VideoCutOutEvent.Finished(files.personShare(range))
        if (cacheRoot.apply { mkdirs() }.usableSpace < MIN_FREE_BYTES) return VideoCutOutEvent.Failed(VideoCutOutFailure.STORAGE)
        send(VideoCutOutEvent.Progress(files.coverage(range).fraction))
        val failure = PersonMaskModel(context).use { model -> VideoFrameDecoder(source, CutOutVideoCatalog.MASK_LONG_SIDE_PX).use { decoder -> decodeAndCut(decoder, model, files, request, range) } }
        return failure?.let(VideoCutOutEvent::Failed) ?: VideoCutOutEvent.Finished(files.personShare(range))
    }

    // Null when every frame of the range was cut; otherwise why not.
    private suspend fun ProducerScope<VideoCutOutEvent>.decodeAndCut(
        decoder: VideoFrameDecoder,
        model: PersonMaskModel,
        files: CutOutCacheFiles,
        request: VideoCutOutRequest,
        range: IntRange,
    ): VideoCutOutFailure? {
        val writer = MaskTrackWriter(files)
        var lastIndex = range.first - 1
        var lastReported = -1
        var failure: VideoCutOutFailure? = null
        val checkActive = { ensureActive() }
        decoder.forEachFrame(request.fromUs, request.toUs, checkActive) { timeUs, frame ->
            val index = CutOutVideoCatalog.indexAt(timeUs)
            // Several decoded frames can share one grid slot (a 60 fps file): the first one is the one cut.
            if (index <= lastIndex || index !in range) {
                frame.recycle()
                return@forEachFrame index <= range.last
            }
            failure = heatFailure()
            if (failure != null) {
                frame.recycle()
                return@forEachFrame false
            }
            if (files.has(index)) {
                writer.skipCached(index)
            } else {
                val mask = model.maskOf(frame, index * MS_PER_FRAME_NUMERATOR / CutOutVideoCatalog.FRAME_RATE)
                if (mask != null) writer.put(index, mask, mask.holdsPerson(CutOutVideoCatalog.PERSON_FRAME_SHARE))
            }
            frame.recycle()
            lastIndex = index
            val percent = ((index - range.first + 1) * PERCENT / range.count())
            if (percent != lastReported) {
                lastReported = percent
                trySend(VideoCutOutEvent.Progress(percent / PERCENT.toFloat()))
            }
            index < range.last
        }
        // On a failure the frames still waiting are left unwritten, so a resume cuts them again.
        if (failure == null) writer.finish()
        return failure ?: if (files.coverage(range).isComplete) null else VideoCutOutFailure.UNREADABLE
    }

    // Waits out a hot phone (telling the editor once), and returns a failure only for a critical one.
    private fun ProducerScope<VideoCutOutEvent>.heatFailure(): VideoCutOutFailure? {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
        var told = false
        while (power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
            if (power.currentThermalStatus >= PowerManager.THERMAL_STATUS_EMERGENCY) return VideoCutOutFailure.THERMAL
            if (!told) {
                told = true
                // send, not trySend: the editor must hear it (the channel is buffered, so this doesn't wait).
                runBlocking { send(VideoCutOutEvent.CoolingDown) }
            }
            // Waits in short slices on the worker thread, so a cancel lands within a slice.
            repeat(COOL_SLICES) {
                Thread.sleep(COOL_SLICE_MS)
                ensureActive()
            }
        }
        return null
    }

    private inline fun runCatchingFailures(block: () -> VideoCutOutEvent): VideoCutOutEvent = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: OutOfMemoryError) {
        logger.error(TAG, "out of memory", e)
        VideoCutOutEvent.Failed(VideoCutOutFailure.MEMORY)
    } catch (e: IOException) {
        logger.error(TAG, "io failure", e)
        VideoCutOutEvent.Failed(if (e.isNoSpace()) VideoCutOutFailure.STORAGE else VideoCutOutFailure.UNREADABLE)
    } catch (e: LinkageError) {
        logger.error(TAG, "native library or class linkage", e)
        VideoCutOutEvent.Failed(VideoCutOutFailure.UNAVAILABLE)
    } catch (e: RuntimeException) {
        // MediaPipe and MediaCodec report their failures as runtime exceptions of their own.
        logger.error(TAG, "cut failed", e)
        VideoCutOutEvent.Failed(VideoCutOutFailure.UNAVAILABLE)
    }

    private fun IOException.isNoSpace(): Boolean = message?.contains("ENOSPC", ignoreCase = true) == true || message?.contains("No space left", ignoreCase = true) == true

    /** How much of [request]'s range is cached; one stat per frame. */
    suspend fun coverage(request: VideoCutOutRequest): VideoCutOutCoverage = withContext(cpuDispatcher) {
        CutOutCacheFiles(cacheRoot, request.sourcePath).coverage(CutOutCacheLayout.frameRange(request.fromUs, request.toUs))
    }

    /** Cuts the cache back to its limit; the clips of [keepSourcePaths] stay. */
    suspend fun trim(keepSourcePaths: Set<String>) = withContext(cpuDispatcher) {
        CutOutCacheFiles.trim(cacheRoot, keepSourcePaths.map { CutOutCacheLayout.folderName(it) }.toSet(), CutOutVideoCatalog.CACHE_MAX_BYTES)
    }

    private companion object {
        const val TAG = "PersonVideoCutter"
        const val MIN_FREE_BYTES = 64L * 1024 * 1024
        const val PERCENT = 100
        const val MS_PER_FRAME_NUMERATOR = 1000L
        const val COOL_SLICE_MS = 100L
        const val COOL_SLICES = 20
    }
}
