package app.memix.feature.videoeditor.overlays

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.OptionTile
import app.memix.core.model.project.ClipBlend
import app.memix.core.ui.panels.keptInViewWhen
import app.memix.feature.videoeditor.VideoEditorIntent
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.blend_add
import memix.feature.video_editor.generated.resources.blend_add_hint
import memix.feature.video_editor.generated.resources.blend_darken
import memix.feature.video_editor.generated.resources.blend_darken_hint
import memix.feature.video_editor.generated.resources.blend_exclusion
import memix.feature.video_editor.generated.resources.blend_exclusion_hint
import memix.feature.video_editor.generated.resources.blend_lighten
import memix.feature.video_editor.generated.resources.blend_lighten_hint
import memix.feature.video_editor.generated.resources.blend_multiply
import memix.feature.video_editor.generated.resources.blend_multiply_hint
import memix.feature.video_editor.generated.resources.blend_normal
import memix.feature.video_editor.generated.resources.blend_normal_hint
import memix.feature.video_editor.generated.resources.blend_screen
import memix.feature.video_editor.generated.resources.blend_screen_hint
import memix.feature.video_editor.generated.resources.blend_texture
import memix.feature.video_editor.generated.resources.blend_texture_hint
import memix.feature.video_editor.generated.resources.tool_blend
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Blend panel (P4-03a, spec docs/ux/specs/P4-03a-blend.md): how the overlay mixes with what is beneath it, and in one line what the picked one is for. Every tap applies at once. */
@Composable
internal fun BlendContent(blend: ClipBlend, onIntent: (VideoEditorIntent) -> Unit) {
    val name = stringResource(Res.string.tool_blend)
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).selectableGroup().semantics { contentDescription = name },
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        ) {
            for (option in ClipBlend.entries) {
                OptionTile(
                    stringResource(option.label()),
                    selected = option == blend,
                    onClick = { onIntent(VideoEditorIntent.BlendPicked(option)) },
                    modifier = Modifier.keptInViewWhen(option == blend, margin = MemixSpacing.space4),
                )
            }
        }
        Text(stringResource(blend.hint()), MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

internal fun ClipBlend.label(): StringResource = when (this) {
    ClipBlend.NORMAL -> Res.string.blend_normal
    ClipBlend.SCREEN -> Res.string.blend_screen
    ClipBlend.LIGHTEN -> Res.string.blend_lighten
    ClipBlend.ADD -> Res.string.blend_add
    ClipBlend.MULTIPLY -> Res.string.blend_multiply
    ClipBlend.DARKEN -> Res.string.blend_darken
    ClipBlend.TEXTURE -> Res.string.blend_texture
    ClipBlend.EXCLUSION -> Res.string.blend_exclusion
}

private fun ClipBlend.hint(): StringResource = when (this) {
    ClipBlend.NORMAL -> Res.string.blend_normal_hint
    ClipBlend.SCREEN -> Res.string.blend_screen_hint
    ClipBlend.LIGHTEN -> Res.string.blend_lighten_hint
    ClipBlend.ADD -> Res.string.blend_add_hint
    ClipBlend.MULTIPLY -> Res.string.blend_multiply_hint
    ClipBlend.DARKEN -> Res.string.blend_darken_hint
    ClipBlend.TEXTURE -> Res.string.blend_texture_hint
    ClipBlend.EXCLUSION -> Res.string.blend_exclusion_hint
}
