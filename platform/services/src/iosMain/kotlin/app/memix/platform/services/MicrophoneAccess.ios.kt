package app.memix.platform.services

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

// TODO(P7-06a): AVAudioApplication.requestRecordPermission and the Settings URL; until then recording is never allowed.
@Composable
actual fun rememberMicrophoneAccess(): MicrophoneAccess = remember {
    object : MicrophoneAccess {
        override fun isGranted() = false

        override fun request(onAnswer: (Boolean) -> Unit) = onAnswer(false)

        override fun openSettings() = Unit
    }
}

@Composable
actual fun KeepScreenOn(keepOn: Boolean) = HoldIdleTimer(keepOn)
