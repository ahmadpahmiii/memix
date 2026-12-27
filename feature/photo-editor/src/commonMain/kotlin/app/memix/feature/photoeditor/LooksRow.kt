package app.memix.feature.photoeditor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.focusRing
import app.memix.core.model.project.BubbleLayer
import app.memix.core.model.project.TextLayer
import app.memix.core.ui.scene.SceneCaptions
import app.memix.core.ui.scene.SceneImages
import app.memix.core.ui.scene.drawPhotoScene
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.looks_close
import memix.feature.photo_editor.generated.resources.looks_sample
import memix.feature.photo_editor.generated.resources.looks_title
import org.jetbrains.compose.resources.stringResource

/** One tile of the looks row: the draft as it would be in [choice], with a text where the words go. */
@Immutable
data class LookUi(val choice: FormatChoice, val scene: SceneUi)

/**
 * "Start with a look" (spec docs/ux/specs/L-23-fast-memes.md → L-23): under a photo nothing was done to yet, the same photo in each
 * format. A tap puts it in that format and opens typing. It has the Make it a video meme row's place and motion, and gives way to it.
 */
@Composable
internal fun LooksRow(state: PhotoEditorUiState, images: SceneImages, captions: SceneCaptions, onIntent: (PhotoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val reduceMotion = MemixTheme.reduceMotion
    AnimatedVisibility(
        visible = state.showsLooksRow,
        modifier = modifier,
        enter = expandVertically(if (reduceMotion) snap<IntSize>() else tween(MemixMotion.durationSheet)),
        exit = shrinkVertically(if (reduceMotion) snap<IntSize>() else tween(MemixMotion.durationSheet)),
    ) {
        Column(Modifier.fillMaxWidth().background(MemixColors.canvas).padding(bottom = MemixSpacing.space2)) {
            Row(Modifier.fillMaxWidth().padding(start = MemixSpacing.space4), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.looks_title), MemixTheme.type.bodyStrong, Modifier.weight(1f).semantics { heading() })
                IconButton(MemixIcons.Close, stringResource(Res.string.looks_close), { onIntent(PhotoEditorIntent.CloseLooks) })
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4),
                horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
            ) {
                state.looks.forEach { look -> LookTile(look, images, captions) { onIntent(PhotoEditorIntent.StartLook(look.choice)) } }
            }
        }
    }
}

@Composable
private fun LookTile(look: LookUi, images: SceneImages, captions: SceneCaptions, onClick: () -> Unit) {
    val sample = stringResource(Res.string.looks_sample)
    val scene = look.scene
    val layers = remember(scene, sample) {
        scene.layers.map { layer ->
            when (layer) {
                is TextLayer -> layer.copy(text = sample)
                is BubbleLayer -> layer.copy(text = sample)
                else -> layer
            }
        }
    }
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        Modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .clip(MemixShapes.radiusMd)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Very wide and very tall photos keep a tile that can be tapped and scrolled past; the scene is cropped at the tile's sides then.
        Box(
            Modifier
                .height(MemixSize.filterTileSize)
                .aspectRatio(scene.aspectRatio.coerceIn(LOOK_TILE_RATIO), matchHeightConstraintsFirst = true)
                .clip(MemixShapes.radiusMd)
                .drawBehind { drawPhotoScene(scene.canvas, layers, images, captions = captions, format = scene.format) },
        )
        Text(formatName(look.choice), MemixTheme.type.label, maxLines = 1)
    }
}

private val LOOK_TILE_RATIO = 0.75f..1.5f
