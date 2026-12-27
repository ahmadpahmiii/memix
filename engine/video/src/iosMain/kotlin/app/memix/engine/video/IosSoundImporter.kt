package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.mysound.MySoundFailure
import app.memix.core.domain.mysound.MySoundSource
import app.memix.core.domain.mysound.SoundConversion
import app.memix.core.domain.mysound.SoundImporter
import app.memix.core.domain.mysound.SoundProbe
import app.memix.core.model.project.MediaOrigin
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAssetExportPresetAppleM4A
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVFileTypeAppleM4A
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataItemFilter
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.duration
import platform.AVFoundation.hasProtectedContent
import platform.AVFoundation.isPlayable
import platform.AVFoundation.setMetadata
import platform.AVFoundation.setMetadataItemFilter
import platform.AVFoundation.status
import platform.AVFoundation.tracksWithMediaType
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSURL

/**
 * My sounds' import with AVFoundation (P3-07, P7-06a): [probe] looks at the pick's tracks and length; [convert] runs an `AVAssetExportSession` with Apple's M4A
 * preset, which writes only the audio (a video's picture is dropped) as AAC in an `.m4a`. The bytes go to `<destination>.part`, renamed only once whole, so a
 * cut-short conversion never sits under a real name; cancelling the caller stops the session and deletes the unfinished file. Nothing is loudness-normalized.
 *
 * The pick arrives as the `file:` URL the pickers staged (never a gallery item still in iCloud: the picker's copy waited for it). Logs the class of an error,
 * never a name or a path. Runs off the main thread.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosSoundImporter(private val logger: Logger) : SoundImporter {
    override suspend fun probe(origin: MediaOrigin, source: MySoundSource): SoundProbe = withContext(Dispatchers.Default) {
        val url = urlOf(origin) ?: return@withContext SoundProbe(null, null, null, MySoundFailure.UNREADABLE)
        val sizeBytes = (NSFileManager.defaultManager.attributesOfItemAtPath(url.path.orEmpty(), null)?.get(NSFileSize) as? Number)?.toLong()
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        if (!asset.isPlayable() || asset.hasProtectedContent) return@withContext SoundProbe(null, sizeBytes, null, MySoundFailure.UNSUPPORTED)
        val hasAudio = asset.tracksWithMediaType(AVMediaTypeAudio).isNotEmpty()
        val hasVideo = asset.tracksWithMediaType(AVMediaTypeVideo).isNotEmpty()
        val failure = when {
            !hasAudio -> if (source == MySoundSource.VIDEO && hasVideo) MySoundFailure.NO_AUDIO else MySoundFailure.UNSUPPORTED
            source == MySoundSource.VIDEO && !hasVideo -> MySoundFailure.UNSUPPORTED
            else -> null
        }
        // The staged copy has a made-up name, so the file's own name isn't known here: the caller names the sound.
        SoundProbe(null, sizeBytes, cmTimeToMicros(asset.duration).takeIf { it > 0 }, failure)
    }

    override suspend fun convert(origin: MediaOrigin, destination: String, onProgress: (Float) -> Unit): SoundConversion {
        val url = urlOf(origin) ?: return SoundConversion.Failed(MySoundFailure.UNREADABLE)
        val target = IosAppFiles.newFile(destination) ?: return SoundConversion.Failed(MySoundFailure.STORAGE)
        val unfinished = NSURL.fileURLWithPath(target.path.orEmpty() + MediaPaths.UNFINISHED_SUFFIX)
        NSFileManager.defaultManager.removeItemAtURL(unfinished, null)
        var complete = false
        try {
            val failure = withContext(Dispatchers.Default) { export(url, unfinished, onProgress) }
            if (failure != null) return SoundConversion.Failed(failure)
            complete = NSFileManager.defaultManager.moveItemAtURL(unfinished, target, null)
            return if (complete) SoundConversion.Converted else SoundConversion.Failed(MySoundFailure.UNREADABLE)
        } finally {
            if (!complete) withContext(NonCancellable) { NSFileManager.defaultManager.removeItemAtURL(unfinished, null) }
        }
    }

    // The failure, or null when the file is written. The session is cancelled when the coroutine is.
    private suspend fun export(source: NSURL, output: NSURL, onProgress: (Float) -> Unit): MySoundFailure? {
        val asset = AVURLAsset(source, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val session = AVAssetExportSession(asset, AVAssetExportPresetAppleM4A) ?: return MySoundFailure.UNSUPPORTED
        session.setOutputURL(output)
        session.setOutputFileType(AVFileTypeAppleM4A)
        // Nothing about the source goes into the file (its title, the place it was made, who bought it): they may share the sound (L-22).
        // An empty list writes no tags; the filter alone would keep a buyer's id.
        session.setMetadata(emptyList<Any>())
        session.setMetadataItemFilter(AVMetadataItemFilter.metadataItemFilterForSharing())
        try {
            coroutineScope {
                val reports = launch {
                    while (true) {
                        onProgress(session.progress.coerceIn(0f, 1f))
                        delay(PROGRESS_EVERY_MS)
                    }
                }
                suspendCancellableCoroutine { continuation -> session.exportAsynchronouslyWithCompletionHandler { continuation.resume(Unit) } }
                reports.cancel()
            }
        } catch (e: CancellationException) {
            session.cancelExport()
            throw e
        }
        if (session.status == AVAssetExportSessionStatusCompleted) return null
        val code = session.error?.code
        logger.debug(TAG, "Conversion failed: code $code")
        return if (code == AV_ERROR_DISK_FULL) MySoundFailure.STORAGE else MySoundFailure.UNSUPPORTED
    }

    private fun urlOf(origin: MediaOrigin): NSURL? {
        val uri = (origin as? MediaOrigin.GalleryUri)?.uri ?: return null
        return if (uri.startsWith("file:")) NSURL.URLWithString(uri) else NSURL.fileURLWithPath(uri)
    }

    private companion object {
        const val TAG = "MemixSoundImport"
        const val PROGRESS_EVERY_MS = 100L

        /** `AVErrorDiskFull`. */
        const val AV_ERROR_DISK_FULL = -11807L
    }
}
