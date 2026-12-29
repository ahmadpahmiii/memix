package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.AVFAudio.AVAudioApplication
import platform.AVFAudio.AVAudioApplicationRecordPermissionGranted
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * The microphone permission on iOS (P7-06a): `AVAudioApplication` (iOS 17, the app's floor) answers it, and its first request shows the system dialog with the
 * purpose string of `InfoPlist.strings`. The screen asks once, at the first Record tap (spec P7-ios-adaptations → Microphone); after a refusal iOS never shows the dialog
 * again, so [request] answers `false` at once and the screen offers [openSettings] instead.
 */
@Composable
actual fun rememberMicrophoneAccess(): PermissionAccess = remember { IosMicrophoneAccess }

/** The camera permission on iOS (L-64), with the same rules: one dialog, ever. */
@Composable
actual fun rememberCameraAccess(): PermissionAccess = remember { IosCameraAccess }

private object IosCameraAccess : PermissionAccess {
    override fun isGranted(): Boolean = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusAuthorized

    override fun request(onAnswer: (granted: Boolean) -> Unit) {
        if (isGranted()) return onAnswer(true)
        AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
            dispatch_async(dispatch_get_main_queue()) { onAnswer(granted) }
        }
    }

    override fun openSettings() = openAppSettings()
}

private object IosMicrophoneAccess : PermissionAccess {
    override fun isGranted(): Boolean = AVAudioApplication.sharedInstance.recordPermission == AVAudioApplicationRecordPermissionGranted

    override fun request(onAnswer: (granted: Boolean) -> Unit) {
        if (isGranted()) return onAnswer(true)
        // The answer arrives on a queue of the system's; the screen is told on the main thread.
        AVAudioApplication.requestRecordPermissionWithCompletionHandler { granted ->
            dispatch_async(dispatch_get_main_queue()) { onAnswer(granted) }
        }
    }

    override fun openSettings() = openAppSettings()
}

@Composable
actual fun KeepScreenOn(keepOn: Boolean) = HoldIdleTimer(keepOn)
