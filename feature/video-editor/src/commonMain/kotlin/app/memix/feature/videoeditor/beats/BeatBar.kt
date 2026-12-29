package app.memix.feature.videoeditor.beats

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.ToolBar
import app.memix.core.designsystem.component.ToolBarClose
import app.memix.core.designsystem.component.ToolBarItem
import app.memix.core.designsystem.component.ToolTone
import app.memix.core.designsystem.focusRing
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlinx.collections.immutable.persistentListOf
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.beat_clear
import memix.feature.video_editor.generated.resources.beat_close_a11y
import memix.feature.video_editor.generated.resources.beat_fewer
import memix.feature.video_editor.generated.resources.beat_fewer_click
import memix.feature.video_editor.generated.resources.beat_find
import memix.feature.video_editor.generated.resources.beat_find_click
import memix.feature.video_editor.generated.resources.beat_finding
import memix.feature.video_editor.generated.resources.beat_next
import memix.feature.video_editor.generated.resources.beat_previous
import memix.feature.video_editor.generated.resources.beat_remove
import memix.feature.video_editor.generated.resources.beat_tap
import org.jetbrains.compose.resources.stringResource

/**
 * The beat bar (spec P4-14 → The Beats tool and the beat bar): it replaces the tool bar like the keyframe bar, so the timeline, stage and transport stay live.
 * Close, the wide Tap beat pad, Find beat (L-45; it says so while it [finds]), Previous, Next, Fewer, Remove and Clear all; the row scrolls sideways when it overflows.
 */
@Composable
internal fun BeatBar(finds: Boolean, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    val find = stringResource(if (finds) Res.string.beat_finding else Res.string.beat_find)
    val findClick = stringResource(Res.string.beat_find_click)
    val fewer = stringResource(Res.string.beat_fewer)
    val fewerClick = stringResource(Res.string.beat_fewer_click)
    val previous = stringResource(Res.string.beat_previous)
    val next = stringResource(Res.string.beat_next)
    val remove = stringResource(Res.string.beat_remove)
    val clear = stringResource(Res.string.beat_clear)
    val closeLabel = stringResource(Res.string.beat_close_a11y)
    val tools = remember(finds, find, findClick, fewer, fewerClick, previous, next, remove, clear, onIntent) {
        persistentListOf(
            ToolBarItem(find, MemixIcons.FindBeat, { onIntent(VideoEditorIntent.BeatFind) }, if (finds) ToolTone.Active else ToolTone.Default, clickLabel = findClick),
            ToolBarItem(previous, MemixIcons.ArrowLeft, { onIntent(VideoEditorIntent.BeatPrevious) }),
            ToolBarItem(next, MemixIcons.Arrow, { onIntent(VideoEditorIntent.BeatNext) }),
            ToolBarItem(fewer, MemixIcons.FewerBeats, { onIntent(VideoEditorIntent.BeatFewer) }, clickLabel = fewerClick),
            ToolBarItem(remove, MemixIcons.Minus, { onIntent(VideoEditorIntent.BeatRemove) }),
            ToolBarItem(clear, MemixIcons.Delete, { onIntent(VideoEditorIntent.BeatClear) }),
        )
    }
    ToolBar(tools, modifier, close = ToolBarClose(closeLabel) { onIntent(VideoEditorIntent.CloseBeatBar) }, leading = { TapBeatPad(onIntent) })
}

/** The Tap beat pad: 120 dp wide at least and 56 dp tall. */
@Composable
private fun TapBeatPad(onIntent: (VideoEditorIntent) -> Unit) {
    val label = stringResource(Res.string.beat_tap)
    TapPad(label, { onIntent(VideoEditorIntent.BeatTap) }, Modifier.padding(horizontal = MemixSpacing.space1).widthIn(min = MemixSize.beatPadWidth)) {
        Icon(MemixIcons.Beats, contentDescription = null, tint = MemixColors.text)
        Text(label, MemixTheme.type.caption, Modifier.fillMaxWidth(), color = MemixColors.text, textAlign = TextAlign.Center)
    }
}

/**
 * A pad to tap along on, for beats and for words (L-41): it acts on touch-down (a rhythm tap must not drift by the finger's hold), with a light tick and a 120 ms
 * brightening. A screen reader's double-tap and the Enter key act too (the routes that need no rhythm). [label] is its spoken name.
 */
@Composable
internal fun TapPad(label: String, onTap: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val currentOnTap by rememberUpdatedState(onTap)
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    var flashing by remember { mutableStateOf(false) }
    val fill by animateColorAsState(if (flashing) MemixColors.hairline else MemixColors.surfaceRaised, tween(MemixMotion.durationPress), label = "tap pad")
    Column(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .defaultMinSize(minHeight = MemixSize.beatPadHeight)
            .clip(MemixShapes.radiusMd)
            .drawBehind { drawRect(fill) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    flashing = true
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    currentOnTap()
                    waitForUpOrCancellation()
                    flashing = false
                }
            }
            .onKeyEvent { event ->
                val enter = event.key == Key.Enter && event.type == KeyEventType.KeyDown
                if (enter) currentOnTap()
                enter
            }
            .focusable(interactionSource = interactionSource)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick { currentOnTap(); true }
            }
            .padding(horizontal = MemixSpacing.space3, vertical = MemixSpacing.space2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1, Alignment.CenterVertically),
        content = content,
    )
}
