package app.memix.feature.photoeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.component.IconButton
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.anim_pause
import memix.feature.photo_editor.generated.resources.anim_play
import org.jetbrains.compose.resources.stringResource

/**
 * The Pause / Play animation control (WCAG 2.2.2, spec docs/ux/specs/P4-12-stickers-in-video.md → Photo editor changes): a 48 dp button on a `scrim` disc at the stage's
 * bottom-end corner, `space-2` inside it. It shows only while a visible sticker moves, toggles every moving sticker at once, and says "Pause animation" or "Play animation".
 * It is over the content: the corner is not a layer's hit area.
 */
@Composable
internal fun AnimationControl(animations: StickerAnimations, modifier: Modifier = Modifier) {
    val playing = animations.playing
    val label = stringResource(if (playing) Res.string.anim_pause else Res.string.anim_play)
    IconButton(
        icon = if (playing) MemixIcons.Pause else MemixIcons.Play,
        contentDescription = label,
        onClick = animations::toggle,
        modifier = modifier.padding(MemixSpacing.space2).clip(MemixShapes.radiusFull).background(MemixColors.scrim),
    )
}
