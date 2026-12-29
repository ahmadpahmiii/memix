package app.memix.platform.services

import androidx.compose.runtime.Composable

/**
 * One permission of the phone, as a screen uses it (spec P3-08 → Permission). Remember it in the composition root and hand it to the screen; the screen decides
 * when to ask.
 */
interface PermissionAccess {
    /** Whether Memix may use it right now; read again whenever the app comes back to the screen. */
    fun isGranted(): Boolean

    /** Shows the system's own dialog; [onAnswer] gets the answer once it closes, or at once when there is nothing left to ask. */
    fun request(onAnswer: (granted: Boolean) -> Unit)

    /** Opens Memix's page in the phone's settings, where it can be turned on. */
    fun openSettings()
}

/** For the voiceover (P3-08) and the sound of a clip from the camera (L-64). */
@Composable
expect fun rememberMicrophoneAccess(): PermissionAccess

/** For the camera inside Memix (L-64). */
@Composable
expect fun rememberCameraAccess(): PermissionAccess

/** Keeps the screen on while [keepOn] is true and this is in the composition (a take records without touches). */
@Composable
expect fun KeepScreenOn(keepOn: Boolean)
