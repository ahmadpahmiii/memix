package app.memix.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor

/** The shape of a video template's poster. A photo template's is [PHOTO_POSTER_RATIO]. */
const val VIDEO_POSTER_RATIO = 9f / 16f
const val PHOTO_POSTER_RATIO = 4f / 5f

/**
 * A template card (design/system/components/TemplateCard/README.md): the poster at [posterRatio] on `surface-raised`, the type
 * badge at its bottom-left and, for a video, the [durationLabel] at its bottom-right, both on `scrim`; the name under it. The whole
 * card is the target and steps from `surface` to `surface-raised` while pressed. Without a [thumbnail] the poster stays a plain
 * `surface-raised` block. [description] is what a screen reader says for the whole card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplateCard(
    name: String,
    typeLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    posterRatio: Float = VIDEO_POSTER_RATIO,
    durationLabel: String? = null,
    description: String? = null,
    showType: Boolean = true,
    thumbnail: (@Composable BoxScope.() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val container = pressedColor(interactionSource, MemixColors.surface, MemixColors.surfaceRaised)
    Column(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusLg)
            .clip(MemixShapes.radiusLg)
            .drawBehind { drawRect(container.value) }
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            // One spoken label for the whole card: without it TalkBack reads the name and the badge words once more.
            .clearAndSetSemantics { contentDescription = description ?: "$name, $typeLabel" },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(posterRatio).background(MemixColors.surfaceRaised)) {
            thumbnail?.invoke(this)
            // The type word comes first and is never cut: at large text the length drops under it (README: Badges).
            FlowRow(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(MemixSpacing.space2),
                horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
                verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
            ) {
                if (showType) PosterChip(typeLabel, maxLines = 2)
                if (durationLabel != null) PosterChip(durationLabel, timecode = true)
            }
        }
        Text(name, MemixTheme.type.label, Modifier.padding(MemixSpacing.space2), maxLines = 3)
    }
}

@Composable
private fun PosterChip(text: String, timecode: Boolean = false, maxLines: Int = 1) {
    Text(
        text,
        if (timecode) MemixTheme.type.timecode else MemixTheme.type.caption,
        Modifier
            .clip(MemixShapes.radiusSm)
            .background(MemixColors.scrim)
            .padding(horizontal = MemixSpacing.space2, vertical = MemixSpacing.space1),
        maxLines = maxLines,
    )
}
