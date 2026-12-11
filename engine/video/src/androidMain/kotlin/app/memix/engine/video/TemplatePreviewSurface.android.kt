package app.memix.engine.video

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import app.memix.core.domain.template.TemplatePreviewPlayer

// ContentFrame is unstable API. Every preview player this engine opens is a Media3TemplatePreviewPlayer.
@OptIn(UnstableApi::class)
@Composable
actual fun TemplatePreviewSurface(player: TemplatePreviewPlayer, modifier: Modifier) {
    val media3Player = player as? Media3TemplatePreviewPlayer ?: return
    ContentFrame(media3Player.player, modifier, SURFACE_TYPE_TEXTURE_VIEW, ContentScale.Fit)
}
