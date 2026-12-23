package app.memix.engine.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.domain.template.TemplatePreviewPlayer

/**
 * Shows the picture of a [TemplatePreviewPlayer] this engine opened, fitted inside [modifier]'s size (the Template screen's preview).
 * The composition root hands it to the screen, which can't depend on the engine (CLAUDE.md rule 2). Android: Media3's ContentFrame on
 * a TextureView, which fades with the screen. iOS: nothing until P7-05.
 */
@Composable
expect fun TemplatePreviewSurface(player: TemplatePreviewPlayer, modifier: Modifier)
