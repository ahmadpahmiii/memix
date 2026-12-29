package app.memix.feature.videoeditor.shortclips

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.domain.shorts.PartLength
import app.memix.core.ui.soundPositionText
import app.memix.feature.videoeditor.ShortClipUi
import app.memix.feature.videoeditor.ShortClipsUi
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.words.Working
import memix.core.ui.generated.resources.panel_done
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.a11y_short_clip_play
import memix.feature.video_editor.generated.resources.a11y_short_clip_stop
import memix.feature.video_editor.generated.resources.a11y_short_clip_tick
import memix.feature.video_editor.generated.resources.beat_finding
import memix.feature.video_editor.generated.resources.short_clips_hint
import memix.feature.video_editor.generated.resources.short_clips_length
import memix.feature.video_editor.generated.resources.short_clips_make
import memix.feature.video_editor.generated.resources.short_clips_making
import memix.feature.video_editor.generated.resources.short_clips_none
import memix.feature.video_editor.generated.resources.tool_short_clips
import memix.feature.video_editor.generated.resources.transition_dur_value
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/** The Short clips panel (L-65, spec docs/ux/specs/L-65-short-clips.md): how long they should be, the parts that were found to watch and tick, and the button that makes a draft of each. */
@Composable
internal fun ShortClipsPanel(panel: ShortClipsUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    // The last panel stays on screen while it slides away.
    val held = remember { arrayOfNulls<ShortClipsUi>(1) }
    if (panel != null) held[0] = panel
    val shown = panel ?: held[0]
    ToolPanel(
        visible = panel != null,
        title = stringResource(Res.string.tool_short_clips),
        doneLabel = stringResource(UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseShortClips) },
        modifier = modifier,
    ) {
        if (shown != null) Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) { Content(shown, onIntent) }
    }
}

@Composable
private fun Content(panel: ShortClipsUi, onIntent: (VideoEditorIntent) -> Unit) {
    val making = panel.making
    if (making != null) {
        val doing = stringResource(Res.string.short_clips_making, (making.done + 1).coerceAtMost(making.of), making.of)
        return Working(doing, making.done.toFloat() / making.of) { onIntent(VideoEditorIntent.CloseShortClips) }
    }
    if (panel.lengths.size > 1) {
        val choice: List<PartLength> = panel.lengths
        val names = choice.map { stringResource(Res.string.transition_dur_value, (it.aboutUs / MICROS_PER_SECOND).toString()) }
        SegmentedChoice(names.map { Segment(it) }, choice.indexOf(panel.length), { onIntent(VideoEditorIntent.SetShortClipLength(choice[it])) }, stringResource(Res.string.short_clips_length), Modifier.fillMaxWidth())
    }
    val parts = panel.parts
    when {
        parts == null -> Text(stringResource(Res.string.beat_finding), MemixTheme.type.body, color = MemixColors.textSecondary)
        parts.isEmpty() -> Text(stringResource(Res.string.short_clips_none), MemixTheme.type.body, color = MemixColors.textSecondary)
        else -> {
            // The ticks bring their own room under them.
            Column {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
                    itemsIndexed(parts) { index, part ->
                        PartCard(part, index + 1, isPlaying = panel.playing == index, { onIntent(VideoEditorIntent.PlayShortClip(index)) }, { onIntent(VideoEditorIntent.TickShortClip(index)) })
                    }
                }
                val ticked = parts.count { it.isTicked }
                if (ticked > 0) Button(pluralStringResource(Res.plurals.short_clips_make, ticked, ticked), { onIntent(VideoEditorIntent.MakeShortClips) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
            }
            Text(stringResource(Res.string.short_clips_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        }
    }
}

// The picture plays the part, the line under it ticks it.
@Composable
private fun PartCard(clip: ShortClipUi, number: Int, isPlaying: Boolean, onPlay: () -> Unit, onTick: () -> Unit) {
    val starts = soundPositionText(clip.part.startUs)
    val long = stringResource(Res.string.transition_dur_value, (clip.part.lengthUs / MICROS_PER_SECOND).toString())
    val playLabel = stringResource(if (isPlaying) Res.string.a11y_short_clip_stop else Res.string.a11y_short_clip_play, number, starts, long)
    val tickLabel = stringResource(Res.string.a11y_short_clip_tick, number)
    Column(Modifier.width(MemixSize.gridTileMin)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(PICTURE_ASPECT).clip(MemixShapes.radiusMd).background(MemixColors.surfaceRaised)
                .clickable(role = Role.Button, onClick = onPlay).semantics { contentDescription = playLabel },
        ) {
            if (clip.picture != null) Image(clip.picture, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.align(Alignment.Center).size(MemixSize.soundDiscSize).clip(MemixShapes.radiusFull).background(MemixColors.scrim), contentAlignment = Alignment.Center) {
                Icon(if (isPlaying) MemixIcons.Pause else MemixIcons.Play, contentDescription = null, tint = MemixColors.text, size = MemixSize.iconMedium)
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = MemixSize.touchTarget).clip(MemixShapes.radiusSm).toggleable(clip.isTicked, role = Role.Checkbox, onValueChange = { onTick() }).semantics { contentDescription = tickLabel },
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TickDisc(clip.isTicked)
            Column(Modifier.clearAndSetSemantics { }) {
                Text(starts, MemixTheme.type.label)
                Text(long, MemixTheme.type.caption, color = MemixColors.textSecondary)
            }
        }
    }
}

@Composable
private fun TickDisc(isTicked: Boolean) {
    Box(
        Modifier.size(MemixSpacing.space6).clip(MemixShapes.radiusFull)
            .then(if (isTicked) Modifier.background(MemixColors.selection) else Modifier.border(MemixStroke.strokeSelection, MemixColors.textSecondary, MemixShapes.radiusFull)),
        contentAlignment = Alignment.Center,
    ) {
        if (isTicked) Icon(MemixIcons.Check, contentDescription = null, tint = MemixColors.onPrimary, size = MemixSize.iconSmall)
    }
}

private const val MICROS_PER_SECOND = 1_000_000L

/** Lower than a square, so the button under the parts shows without scrolling. */
private const val PICTURE_ASPECT = 4f / 3f
