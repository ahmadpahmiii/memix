package app.memix.engine.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.domain.template.TemplatePreviewPlayer

/** The Template screen's preview picture: the preview player's `AVPlayer` drawn by [AvPlayerSurface]. */
@Composable
actual fun TemplatePreviewSurface(player: TemplatePreviewPlayer, modifier: Modifier) {
    // Every preview player this engine opens is an IosTemplatePreviewPlayer.
    val iosPlayer = player as? IosTemplatePreviewPlayer ?: return
    AvPlayerSurface(iosPlayer.player, modifier)
}
