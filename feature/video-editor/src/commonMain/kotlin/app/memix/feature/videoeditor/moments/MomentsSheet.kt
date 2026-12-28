package app.memix.feature.videoeditor.moments

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Sheet
import app.memix.core.model.project.ReplayCatalog
import app.memix.core.ui.scene.SceneImageSource
import app.memix.feature.stickers.StickerTilePicture
import app.memix.feature.videoeditor.MomentTileUi
import app.memix.feature.videoeditor.MomentsSheetUi
import app.memix.feature.videoeditor.VideoEditorIntent
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.a11y_effect_tile
import memix.feature.video_editor.generated.resources.moment_awkward
import memix.feature.video_editor.generated.resources.moment_boom
import memix.feature.video_editor.generated.resources.moment_fail
import memix.feature.video_editor.generated.resources.moment_funny
import memix.feature.video_editor.generated.resources.moment_replay
import memix.feature.video_editor.generated.resources.moment_so_sad
import memix.feature.video_editor.generated.resources.moment_too_cool
import memix.feature.video_editor.generated.resources.moment_wait_what
import memix.feature.video_editor.generated.resources.moment_wrong
import memix.feature.video_editor.generated.resources.moments_hint
import memix.feature.video_editor.generated.resources.moments_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Moments sheet (L-31, spec docs/ux/specs/L-31-meme-moments.md): one tile for each meme moment, its sticker moving. A tap lands it and closes the sheet. */
@Composable
internal fun MomentsSheet(sheet: MomentsSheetUi?, imageSource: SceneImageSource, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<MomentsSheetUi>(1) }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    Sheet(visible = sheet != null, onDismiss = { onIntent(VideoEditorIntent.CloseMomentsSheet) }, title = stringResource(Res.string.moments_title)) {
        if (shown != null) MomentsContent(shown, imageSource, onIntent)
    }
}

@Composable
private fun MomentsContent(sheet: MomentsSheetUi, imageSource: SceneImageSource, onIntent: (VideoEditorIntent) -> Unit) {
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    Column(Modifier.fillMaxWidth().heightIn(max = windowHeight * MemixSize.sheetMaxHeightFraction), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        Text(stringResource(Res.string.moments_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        LazyVerticalGrid(
            GridCells.Adaptive(MemixSize.gridTileMin),
            contentPadding = PaddingValues(bottom = MemixSpacing.space4),
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
            verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        ) {
            itemsIndexed(sheet.tiles, key = { _, tile -> tile.id }) { index, tile ->
                MomentTile(tile, index + 1, sheet.tiles.size, sheet.placingId == tile.id, imageSource) { onIntent(VideoEditorIntent.MomentPicked(tile.id)) }
            }
        }
    }
}

// Built like an effect's tile: a square picture (here the moment's sticker) with the name under it, the whole tile the touch target.
@Composable
private fun MomentTile(tile: MomentTileUi, position: Int, count: Int, isPlacing: Boolean, imageSource: SceneImageSource, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val name = momentNameOf(tile.id)?.let { stringResource(it) }.orEmpty()
    val spoken = stringResource(Res.string.a11y_effect_tile, name, position, count)
    val label = MemixTheme.type.label
    // Auto hyphens and heading line breaks keep a long name from splitting mid-word at 200% font.
    val nameStyle = remember(label) { label.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Heading) }
    Column(
        Modifier
            .clip(MemixShapes.radiusMd)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(MemixShapes.radiusMd).background(if (pressed || isPlacing) MemixColors.hairline else MemixColors.surfaceRaised)) {
            if (tile.id == ReplayCatalog.ID) Icon(MemixIcons.Reverse, contentDescription = null, tint = MemixColors.text, modifier = Modifier.align(Alignment.Center))
            tile.picturePath?.let { StickerTilePicture(it, imageSource, Modifier.fillMaxSize().padding(MemixSpacing.space3)) }
        }
        Text(name, nameStyle, Modifier.padding(top = MemixSpacing.space1).clearAndSetSemantics { })
    }
}

internal fun momentNameOf(id: String): StringResource? = when (id) {
    ReplayCatalog.ID -> Res.string.moment_replay
    "boom" -> Res.string.moment_boom
    "wait_what" -> Res.string.moment_wait_what
    "so_sad" -> Res.string.moment_so_sad
    "too_cool" -> Res.string.moment_too_cool
    "awkward" -> Res.string.moment_awkward
    "wrong" -> Res.string.moment_wrong
    "fail" -> Res.string.moment_fail
    "funny" -> Res.string.moment_funny
    else -> null
}
