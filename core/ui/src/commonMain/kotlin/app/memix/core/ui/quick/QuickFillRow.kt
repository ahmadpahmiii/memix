package app.memix.core.ui.quick

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.focusRing
import app.memix.core.ui.scene.SceneThumbnails
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.a11y_quick_cast
import memix.core.ui.generated.resources.a11y_quick_picture
import memix.core.ui.generated.resources.a11y_quick_words
import memix.core.ui.generated.resources.quick_back
import memix.core.ui.generated.resources.quick_close
import memix.core.ui.generated.resources.quick_your_photo
import org.jetbrains.compose.resources.stringResource

/** What to change first in a meme made from a template or from another meme (L-25, L-26). */
@Immutable
data class QuickFillUi(
    val chips: ImmutableList<QuickChipUi>,
    /** Our characters' files, offered next to the user's own photo; empty: a picture chip opens the picker at once. */
    val cast: ImmutableList<String> = persistentListOf(),
    /** The picture whose replacement is being chosen; null: the chips show. */
    val choosingFor: String? = null,
)

/** One thing to change: [words], or the picture or clip in [picturePath] (null while its kind has no small picture). */
@Immutable
data class QuickChipUi(val itemId: String, val words: String? = null, val picturePath: String? = null)

sealed interface QuickFillIntent {
    data class Words(val itemId: String) : QuickFillIntent

    data class Picture(val itemId: String) : QuickFillIntent

    data object OwnPhoto : QuickFillIntent

    /** Character [index] of [QuickFillUi.cast]. */
    data class Cast(val index: Int) : QuickFillIntent

    data object BackToChips : QuickFillIntent

    data object Close : QuickFillIntent
}

/**
 * One line above the tools: a chip for every picture and every line of words, so a meme is made new by a tap on what should change (spec
 * docs/ux/specs/L-23-fast-memes.md → L-25). A picture chip turns the line into the choices for it: a photo of the user's, or one of our characters.
 */
@Composable
fun QuickFillRow(ui: QuickFillUi, thumbnails: SceneThumbnails, onIntent: (QuickFillIntent) -> Unit, modifier: Modifier = Modifier) {
    val choosing = ui.choosingFor != null
    Row(modifier.fillMaxWidth().background(MemixColors.canvas).padding(vertical = MemixSpacing.space1), verticalAlignment = Alignment.CenterVertically) {
        if (choosing) IconButton(MemixIcons.ArrowBack, stringResource(Res.string.quick_back), { onIntent(QuickFillIntent.BackToChips) })
        // Another list, another scroll position.
        key(choosing) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = if (choosing) MemixSpacing.space1 else MemixSpacing.space4),
                horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (choosing) Choices(ui, thumbnails, onIntent) else Chips(ui, thumbnails, onIntent)
            }
        }
        if (!choosing) IconButton(MemixIcons.Close, stringResource(Res.string.quick_close), { onIntent(QuickFillIntent.Close) })
    }
}

@Composable
private fun RowScope.Chips(ui: QuickFillUi, thumbnails: SceneThumbnails, onIntent: (QuickFillIntent) -> Unit) {
    val pictures = ui.chips.count { it.words == null }
    var picture = 0
    ui.chips.forEach { chip ->
        val words = chip.words
        if (words != null) {
            WordsChip(words) { onIntent(QuickFillIntent.Words(chip.itemId)) }
        } else {
            picture++
            PictureTile(chip.picturePath, thumbnails, stringResource(Res.string.a11y_quick_picture, picture, pictures)) { onIntent(QuickFillIntent.Picture(chip.itemId)) }
        }
    }
}

@Composable
private fun RowScope.Choices(ui: QuickFillUi, thumbnails: SceneThumbnails, onIntent: (QuickFillIntent) -> Unit) {
    Button(stringResource(Res.string.quick_your_photo), { onIntent(QuickFillIntent.OwnPhoto) }, leadingIcon = MemixIcons.Photo, singleLineLabel = true)
    ui.cast.forEachIndexed { index, path ->
        PictureTile(path, thumbnails, stringResource(Res.string.a11y_quick_cast, index + 1, ui.cast.size)) { onIntent(QuickFillIntent.Cast(index)) }
    }
}

@Composable
private fun WordsChip(words: String, onClick: () -> Unit) {
    val spoken = stringResource(Res.string.a11y_quick_words, words)
    Row(
        Modifier.tile(onClick).heightIn(min = MemixSize.touchTarget).widthIn(max = MemixSize.quickWordsMaxWidth).padding(horizontal = MemixSpacing.space3).semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MemixIcons.EditText, null, MemixColors.textMuted)
        Text(words.replace('\n', ' '), MemixTheme.type.bodyStrong, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PictureTile(path: String?, thumbnails: SceneThumbnails, description: String, onClick: () -> Unit) {
    if (path != null) LaunchedEffect(path) { thumbnails.request(path) }
    val picture = path?.let(thumbnails::pictureOf)
    Box(Modifier.tile(onClick).size(MemixSize.touchTarget).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        if (picture == null) {
            Icon(if (path == null) MemixIcons.Video else MemixIcons.Photo, null, MemixColors.textMuted)
        } else {
            Image(BitmapPainter(picture), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun Modifier.tile(onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return focusRing(interactionSource, MemixShapes.radiusMd)
        .clip(MemixShapes.radiusMd)
        .background(MemixColors.surfaceRaised)
        .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
}
