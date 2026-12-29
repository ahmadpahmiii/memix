package app.memix.feature.videoeditor.overlays

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.OptionTile
import app.memix.core.designsystem.component.OptionTileLayout
import app.memix.core.designsystem.component.Toggle
import app.memix.core.model.project.ReactLayout
import app.memix.core.ui.panels.keptInViewWhen
import app.memix.feature.videoeditor.VideoEditorIntent
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.react_bottom
import memix.feature.video_editor.generated.resources.react_circle
import memix.feature.video_editor.generated.resources.react_corner
import memix.feature.video_editor.generated.resources.react_hint
import memix.feature.video_editor.generated.resources.react_left
import memix.feature.video_editor.generated.resources.react_right
import memix.feature.video_editor.generated.resources.react_top
import memix.feature.video_editor.generated.resources.react_whole
import memix.feature.video_editor.generated.resources.tool_layout
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Layout panel (L-36, spec docs/ux/specs/L-36-react.md): where the reaction sits next to the video. [layout] is the one it has now, null after a drag; every tap applies at once. */
@Composable
internal fun ReactLayoutContent(layout: ReactLayout?, isWhole: Boolean, onIntent: (VideoEditorIntent) -> Unit) {
    val name = stringResource(Res.string.tool_layout)
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).selectableGroup().semantics { contentDescription = name },
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        ) {
            for (option in ReactLayout.entries) {
                OptionTile(
                    stringResource(option.label()),
                    selected = option == layout,
                    onClick = { onIntent(VideoEditorIntent.ReactLayoutPicked(option, isWhole)) },
                    layout = OptionTileLayout.STACKED,
                    modifier = Modifier.keptInViewWhen(option == layout, margin = MemixSpacing.space4),
                ) { tint -> LayoutPicture(option, tint) }
            }
        }
        if (layout?.isHalf == true) Toggle(stringResource(Res.string.react_whole), isWhole, { onIntent(VideoEditorIntent.ReactLayoutPicked(layout, it)) })
        Text(stringResource(Res.string.react_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

private fun ReactLayout.label(): StringResource = when (this) {
    ReactLayout.TOP -> Res.string.react_top
    ReactLayout.BOTTOM -> Res.string.react_bottom
    ReactLayout.LEFT -> Res.string.react_left
    ReactLayout.RIGHT -> Res.string.react_right
    ReactLayout.CORNER -> Res.string.react_corner
    ReactLayout.CIRCLE -> Res.string.react_circle
}

// A small tall canvas: the reaction's place solid, the video's place faint.
@Composable
private fun LayoutPicture(layout: ReactLayout, tint: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val height = size.minDimension * PICTURE_SHARE
        val frame = Size(height * FRAME_ASPECT, height)
        val origin = Offset((size.width - frame.width) / 2f, (size.height - frame.height) / 2f)
        val corner = CornerRadius(1.dp.toPx())
        fun block(left: Float, top: Float, right: Float, bottom: Float, alpha: Float) = drawRoundRect(
            tint, origin + Offset(frame.width * left, frame.height * top), Size(frame.width * (right - left), frame.height * (bottom - top)), corner, alpha = alpha,
        )
        when (layout) {
            ReactLayout.TOP -> { block(0f, 0f, 1f, UPPER, 1f); block(0f, LOWER, 1f, 1f, VIDEO_ALPHA) }
            ReactLayout.BOTTOM -> { block(0f, 0f, 1f, UPPER, VIDEO_ALPHA); block(0f, LOWER, 1f, 1f, 1f) }
            ReactLayout.LEFT -> { block(0f, 0f, UPPER, 1f, 1f); block(LOWER, 0f, 1f, 1f, VIDEO_ALPHA) }
            ReactLayout.RIGHT -> { block(0f, 0f, UPPER, 1f, VIDEO_ALPHA); block(LOWER, 0f, 1f, 1f, 1f) }
            ReactLayout.CORNER -> { block(0f, 0f, 1f, 1f, VIDEO_ALPHA); block(0.1f, 0.5f, 0.6f, 0.9f, 1f) }
            ReactLayout.CIRCLE -> {
                block(0f, 0f, 1f, 1f, VIDEO_ALPHA)
                drawCircle(tint, frame.width * 0.3f, origin + Offset(frame.width * 0.4f, frame.height * 0.7f))
            }
        }
    }
}

/** The icon grammar: 20 dp in the 24 dp box, 1 dp corners. */
private const val PICTURE_SHARE = 20f / 24f
private const val FRAME_ASPECT = 0.7f
private const val VIDEO_ALPHA = 0.4f

/** A half ends and the other begins here, with a gap between them. */
private const val UPPER = 0.46f
private const val LOWER = 0.54f
