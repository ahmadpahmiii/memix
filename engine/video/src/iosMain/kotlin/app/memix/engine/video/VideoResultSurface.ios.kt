package app.memix.engine.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.domain.video.ResultPlayer

/** The Exported screen's picture: the result player's `AVPlayer` drawn by [AvPlayerSurface]. */
@Composable
actual fun VideoResultSurface(player: ResultPlayer, modifier: Modifier) {
    // Every player this engine opens is an IosResultPlayer.
    val iosPlayer = player as? IosResultPlayer ?: return
    AvPlayerSurface(iosPlayer.player, modifier)
}
