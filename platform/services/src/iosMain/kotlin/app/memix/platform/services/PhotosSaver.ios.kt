@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSURL
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetChangeRequest
import platform.Photos.PHAuthorizationStatus
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusDenied
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHAuthorizationStatusRestricted
import platform.Photos.PHPhotoLibrary

/**
 * Saving to Photos with add-only access (`PHAccessLevel.addOnly`): Memix can add the file but never read the library, which is what the
 * `NSPhotoLibraryAddUsageDescription` string promises. The system asks the first time [save] needs it; after a refusal it never asks again, so [isRefused]
 * is how the screens know to show "Open settings". No album is made: putting an asset in a named album needs a read (spec P7 adaptations, 4).
 */
internal object PhotosSaver {
    /** True after the user said no, or when a parent or profile blocks Photos for Memix. False while still undecided. */
    fun isRefused(): Boolean = when (PHPhotoLibrary.authorizationStatusForAccessLevel(PHAccessLevelAddOnly)) {
        PHAuthorizationStatusDenied, PHAuthorizationStatusRestricted -> true
        else -> false
    }

    /** Saves the video or photo at [file] to Photos, asking for access first if undecided. False when access is refused or the system can't save it. */
    suspend fun save(file: NSURL, isVideo: Boolean): Boolean {
        if (!isAllowed(requestIfUndecided())) return false
        return suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges({
                if (isVideo) PHAssetChangeRequest.creationRequestForAssetFromVideoAtFileURL(file)
                else PHAssetChangeRequest.creationRequestForAssetFromImageAtFileURL(file)
            }) { success, _ -> continuation.resume(success) }
        }
    }

    private suspend fun requestIfUndecided(): PHAuthorizationStatus = suspendCancellableCoroutine { continuation ->
        PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status -> continuation.resume(status) }
    }

    // Limited is a read-access answer; for add-only access it means the same as full.
    private fun isAllowed(status: PHAuthorizationStatus) = status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited
}
