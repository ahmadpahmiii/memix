package app.memix.feature.videoeditor.words

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.IconButton
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.WordTapUi
import app.memix.feature.videoeditor.beats.TapPad
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.words_back
import memix.feature.video_editor.generated.resources.words_cancel
import memix.feature.video_editor.generated.resources.words_done
import memix.feature.video_editor.generated.resources.words_now
import memix.feature.video_editor.generated.resources.words_play
import org.jetbrains.compose.resources.stringResource

/**
 * The bar the words are tapped on (L-41, spec docs/ux/specs/L-41-tap-the-words.md). It takes the place of the tools, so the video, its play button and the timeline stay in reach.
 * The pad is as wide as it can be: it shows the word to tap now, and the ones after it to read ahead.
 */
@Composable
internal fun WordTapBar(bar: WordTapUi, onIntent: (VideoEditorIntent) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MemixSize.toolbarHeight)
            .background(MemixColors.surface)
            .drawBehind { drawRect(MemixColors.hairline, Offset.Zero, Size(size.width, MemixStroke.strokeHairline.toPx())) }
            .padding(horizontal = MemixSpacing.space1, vertical = MemixSpacing.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(MemixIcons.Close, stringResource(Res.string.words_cancel), { onIntent(VideoEditorIntent.CancelWordTap) })
        val now = if (bar.isPlaying) stringResource(Res.string.words_now, bar.tapped + 1, bar.total) else stringResource(Res.string.words_play)
        TapPad("$now, ${bar.next}", { onIntent(VideoEditorIntent.WordTap) }, Modifier.weight(1f)) {
            Text(now, MemixTheme.type.caption, color = MemixColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(bar.next, MemixTheme.type.title, color = MemixColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Always there, so the pad keeps its height on the last word.
            Text(bar.after, MemixTheme.type.caption, color = MemixColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(MemixIcons.Undo, stringResource(Res.string.words_back), { onIntent(VideoEditorIntent.WordTapBack) }, enabled = bar.tapped > 0)
        IconButton(MemixIcons.Check, stringResource(Res.string.words_done), { onIntent(VideoEditorIntent.FinishWordTap) }, enabled = bar.tapped > 0)
    }
}
