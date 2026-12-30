package app.memix.engine.video

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import app.memix.core.domain.video.ResultPlayer

// PlayerSurface is unstable API. Every player this engine opens is a Media3ResultPlayer.
@OptIn(UnstableApi::class)
@Composable
actual fun VideoResultSurface(player: ResultPlayer, modifier: Modifier) {
    val media3Player = player as? Media3ResultPlayer ?: return
    // A clip from the camera can be wide in a tall screen (L-64); an export already has the shape of its box.
    val video = rememberPresentationState(media3Player.player)
    PlayerSurface(media3Player.player, modifier.resizeWithContentScale(ContentScale.Fit, video.videoSizeDp), SURFACE_TYPE_TEXTURE_VIEW)
}
