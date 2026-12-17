package app.memix.platform.services

import androidx.compose.runtime.Composable

/**
 * Turns the iOS edge swipe-back off for the screen this is in (the editors and the Exporting screen, spec iOS adaptations →
 * Back): their drags start anywhere, including the edge, and a stray pop during an export is costly. Call it after the
 * screen's own back handlers; the latest enabled handler takes the gesture, so this one swallows it. Does nothing on Android,
 * whose back key and gesture keep closing the top layer.
 */
@Composable
expect fun SwipeBackLock()
