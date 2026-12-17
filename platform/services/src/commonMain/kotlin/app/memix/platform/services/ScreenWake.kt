package app.memix.platform.services

import androidx.compose.runtime.Composable

/**
 * Keeps the screen on while [keepOn] is true and this is in the composition, for work that stops when the phone locks: an
 * export, and a preview that is playing. iOS only; on Android the export runs in its foreground service and playback follows
 * the person's own screen timeout. Overlaps with [KeepScreenOn] (a voiceover plays the preview while it records) are fine.
 */
@Composable
expect fun KeepScreenOnWhileWorking(keepOn: Boolean)
