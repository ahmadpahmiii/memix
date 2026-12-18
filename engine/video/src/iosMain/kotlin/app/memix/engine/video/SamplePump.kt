package app.memix.engine.video

import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderOutput
import platform.AVFoundation.AVAssetReaderStatusFailed
import platform.AVFoundation.AVAssetWriter
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAssetWriterStatusFailed
import platform.CoreFoundation.CFRelease
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.CoreMedia.CMSampleBufferRef
import platform.Foundation.NSError

/** What went wrong while reading or writing media, in the terms the callers turn into an `ExportError` or a reverse failure. */
internal enum class MediaProblem { STORAGE_FULL, INTERRUPTED, MISSING_MEDIA, DECODER, ENCODER }

internal class MediaException(val problem: MediaProblem, message: String, cause: Throwable? = null) : Exception(message, cause)

private const val AV_ERROR_DISK_FULL = -11807L
private const val AV_ERROR_OPERATION_INTERRUPTED = -11847L
private const val AV_ERROR_SESSION_WAS_INTERRUPTED = -11858L
private const val AV_ERROR_MEDIA_SERVICES_WERE_RESET = -11819L
private const val AV_ERROR_DECODE_FAILED = -11821L
private const val AV_ERROR_FILE_FORMAT_NOT_RECOGNIZED = -11828L
private const val AV_ERROR_FILE_FAILED_TO_PARSE = -11829L
private const val COCOA_NO_SUCH_FILE = 260L
private const val COCOA_READ_NO_PERMISSION = 257L
private const val COCOA_WRITE_OUT_OF_SPACE = 640L
private const val POSIX_NO_SPACE = 28L

/**
 * Reads [error] (and the error under it) into a [MediaProblem]. [leftWhileHolding] is true when the app was left during the export: any failure after that
 * is iOS having taken the media services or the GPU away, so it reads as an interruption, which the user answers with Try again.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun problemOf(error: NSError?, reading: Boolean, leftWhileHolding: Boolean): MediaProblem {
    val codes = generateSequence(error) { it.userInfo["NSUnderlyingError"] as? NSError }.map { it.code }.toList()
    return when {
        codes.any { it == AV_ERROR_DISK_FULL || it == COCOA_WRITE_OUT_OF_SPACE || it == POSIX_NO_SPACE } -> MediaProblem.STORAGE_FULL
        leftWhileHolding || codes.any { it == AV_ERROR_OPERATION_INTERRUPTED || it == AV_ERROR_SESSION_WAS_INTERRUPTED || it == AV_ERROR_MEDIA_SERVICES_WERE_RESET } -> MediaProblem.INTERRUPTED
        codes.any { it == COCOA_NO_SUCH_FILE || it == COCOA_READ_NO_PERMISSION } -> MediaProblem.MISSING_MEDIA
        codes.any { it == AV_ERROR_DECODE_FAILED || it == AV_ERROR_FILE_FORMAT_NOT_RECOGNIZED || it == AV_ERROR_FILE_FAILED_TO_PARSE } || reading -> MediaProblem.DECODER
        else -> MediaProblem.ENCODER
    }
}

/** Suspends while the app is not in front: an export holds still between samples then (spec P7 adaptations, 5). */
internal suspend fun awaitForeground() {
    if (!AppActivity.isActive.value) AppActivity.isActive.first { it }
}

/** One reader output feeding one writer input. [isVideo] paths report their time to the caller as progress. */
internal class SamplePath(val output: AVAssetReaderOutput, val input: AVAssetWriterInput, val isVideo: Boolean)

private const val IDLE_WAIT_MS = 4L

/**
 * Copies every sample of [paths] from [reader] to [writer] and finishes the file, on whatever thread it is called (it blocks only for the length of one
 * sample; call it off the main thread). Between samples it stops while the app is not in front ([AppActivity]), so a paused export holds still at a frame
 * boundary with the writer open, and it checks for cancellation. [onVideoTimeUs] gets the presentation time of each video sample. A failed reader or
 * writer ends in a [MediaException]; the caller cancels both and deletes the file.
 */
@OptIn(ExperimentalForeignApi::class)
internal suspend fun pumpSamples(
    reader: AVAssetReader,
    writer: AVAssetWriter,
    paths: List<SamplePath>,
    onVideoTimeUs: (Long) -> Unit,
) {
    if (!reader.startReading()) throw MediaException(problemOf(reader.error, reading = true, AppActivity.wasLeftWhileHolding), "The source couldn't be read: ${reader.error?.code}")
    if (!writer.startWriting()) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The file couldn't be started: ${writer.error?.code}")
    writer.startSessionAtSourceTime(microsToCMTime(0L))
    val open = paths.toMutableList()
    while (open.isNotEmpty()) {
        coroutineContext.ensureActive()
        awaitForeground()
        var moved = false
        val iterator = open.iterator()
        while (iterator.hasNext()) {
            val path = iterator.next()
            if (!path.input.readyForMoreMediaData) continue
            val sample = path.output.copyNextSampleBuffer()
            if (sample == null) {
                if (reader.status == AVAssetReaderStatusFailed) throw MediaException(problemOf(reader.error, reading = true, AppActivity.wasLeftWhileHolding), "The source stopped: ${reader.error?.code}")
                path.input.markAsFinished()
                iterator.remove()
            } else {
                val appended = appendAndRelease(path.input, sample, path.isVideo, onVideoTimeUs)
                if (!appended) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The file stopped: ${writer.error?.code}")
            }
            moved = true
        }
        if (writer.status == AVAssetWriterStatusFailed) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The file failed: ${writer.error?.code}")
        if (!moved) delay(IDLE_WAIT_MS)
    }
    finish(writer)
}

@OptIn(ExperimentalForeignApi::class)
private fun appendAndRelease(input: AVAssetWriterInput, sample: CMSampleBufferRef, isVideo: Boolean, onVideoTimeUs: (Long) -> Unit): Boolean {
    if (isVideo) onVideoTimeUs(cmTimeToMicros(CMSampleBufferGetPresentationTimeStamp(sample)))
    val appended = input.appendSampleBuffer(sample)
    CFRelease(sample)
    return appended
}

/** Waits for the writer to close the file; a failure to close is as much a failure as any other. */
internal suspend fun finish(writer: AVAssetWriter) {
    suspendCancellableCoroutine { continuation -> writer.finishWritingWithCompletionHandler { continuation.resume(Unit) } }
    if (writer.status == AVAssetWriterStatusFailed) throw MediaException(problemOf(writer.error, reading = false, AppActivity.wasLeftWhileHolding), "The file couldn't be closed: ${writer.error?.code}")
}
