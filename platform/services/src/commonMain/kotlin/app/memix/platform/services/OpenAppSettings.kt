package app.memix.platform.services

import androidx.compose.runtime.Composable

/**
 * Opens Memix's page in the phone's settings, where a refused permission can be turned on again (iOS: Photos for the Exported screen). Does nothing when
 * the phone can't open it. Call from the main thread.
 */
@Composable
expect fun rememberOpenAppSettings(): () -> Unit
