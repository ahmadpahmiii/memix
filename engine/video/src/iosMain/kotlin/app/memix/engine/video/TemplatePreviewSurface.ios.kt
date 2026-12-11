package app.memix.engine.video

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.domain.template.TemplatePreviewPlayer

// TODO(P7-05): an AVPlayerLayer hosted through UIKitView.
@Composable
actual fun TemplatePreviewSurface(player: TemplatePreviewPlayer, modifier: Modifier) {
    Box(modifier)
}
