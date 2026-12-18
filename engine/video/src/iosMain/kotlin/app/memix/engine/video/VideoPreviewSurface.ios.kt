package app.memix.engine.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.domain.video.PreviewSession

/** The preview picture: the session's `AVPlayer` drawn by [AvPlayerSurface]. */
@Composable
actual fun VideoPreviewSurface(session: PreviewSession, modifier: Modifier) {
    // Every session this engine hands out is an IosPreviewSession.
    val iosSession = session as? IosPreviewSession ?: return
    AvPlayerSurface(iosSession.player, modifier)
}
