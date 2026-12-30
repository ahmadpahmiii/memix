package app.memix.feature.videoeditor.textanim

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.OptionTile
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.Tabs
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimKind
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.ui.panels.ChoiceRow
import app.memix.core.ui.panels.bleedPastPanelPadding
import app.memix.feature.videoeditor.AnimatePanelUi
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.textAnimationNameOf
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.panel_done
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.a11y_anim_tile
import memix.feature.video_editor.generated.resources.anim_clear
import memix.feature.video_editor.generated.resources.anim_duration
import memix.feature.video_editor.generated.resources.anim_hint_in
import memix.feature.video_editor.generated.resources.anim_hint_loop
import memix.feature.video_editor.generated.resources.anim_hint_out
import memix.feature.video_editor.generated.resources.anim_hint_transition
import memix.feature.video_editor.generated.resources.anim_none
import memix.feature.video_editor.generated.resources.anim_shake_fixed
import memix.feature.video_editor.generated.resources.anim_speed
import memix.feature.video_editor.generated.resources.anim_speed_fast
import memix.feature.video_editor.generated.resources.anim_speed_normal
import memix.feature.video_editor.generated.resources.anim_speed_slow
import memix.feature.video_editor.generated.resources.anim_tab_in
import memix.feature.video_editor.generated.resources.anim_tab_loop
import memix.feature.video_editor.generated.resources.anim_tab_out
import memix.feature.video_editor.generated.resources.tool_animate
import memix.feature.video_editor.generated.resources.transition_dur_value
import org.jetbrains.compose.resources.stringResource

/**
 * The Animate panel of a caption, a clip, an overlay or a sticker (spec docs/ux/specs/P4-11-text-animations-and-looks.md → The Animate panel): Tabs In · Out · Loop, under the open one a row of tiles (None
 * first), then Duration (In, Out) or Speed (Loop) and the tab's hint, with Clear in the header. A tile and a release are one undo step each; the slider only moves its readout
 * until it is let go. It takes the place of the timeline and the tool bar ([modifier] sizes it to them) and is shown while [panel] isn't null.
 */
@Composable
internal fun AnimatePanel(panel: AnimatePanelUi?, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    // The last values stay on screen while the panel slides away.
    val held = remember { arrayOfNulls<AnimatePanelUi>(1) }
    if (panel != null) held[0] = panel
    val shown = panel ?: held[0]
    ToolPanel(
        visible = panel != null,
        title = stringResource(Res.string.tool_animate),
        doneLabel = stringResource(UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseAnimatePanel) },
        modifier = modifier,
        headerActions = { Button(stringResource(Res.string.anim_clear), { onIntent(VideoEditorIntent.ClearAnimations) }, variant = ButtonVariant.Quiet) },
        pinned = { if (shown != null) AnimateTabs(shown, onIntent) },
    ) {
        if (shown == null) return@ToolPanel
        AnimationTiles(shown, onIntent)
        when (shown.tab) {
            TextAnimKind.LOOP -> shown.animLoop?.let { SpeedChoice(it, onIntent) }
            else -> shown.current?.let { DurationSlider(shown, it, onIntent) }
        }
        Hint(shown)
    }
}

@Composable
private fun AnimateTabs(panel: AnimatePanelUi, onIntent: (VideoEditorIntent) -> Unit) {
    val kinds = TextAnimKind.entries
    val labels = listOf(stringResource(Res.string.anim_tab_in), stringResource(Res.string.anim_tab_out), stringResource(Res.string.anim_tab_loop))
    val marked = kinds.indices.filter { panel.animationOf(kinds[it]) != null }.toSet()
    // "In, Pop": a tab with an animation says which (spec → Accessibility); the tab's own selected state is spoken by the Tabs.
    val animationNames = kinds.map { kind -> panel.animationOf(kind)?.let { textAnimationNameOf(it.id) }?.let { stringResource(it) } }
    val spoken = labels.indices.associate { labels[it] to (animationNames[it]?.let { name -> "${labels[it]}, $name" } ?: labels[it]) }
    Tabs(
        labels,
        kinds.indexOf(panel.tab),
        { onIntent(VideoEditorIntent.AnimateTabSelected(kinds[it])) },
        Modifier.fillMaxWidth().bleedPastPanelPadding(),
        contentPadding = MemixSpacing.space4,
        markedTabs = marked,
        markedName = { spoken[it] ?: it },
    )
}

// None first, then the tab's animations; the chosen one is white. A tap on it replays the animation without a step.
@Composable
private fun AnimationTiles(panel: AnimatePanelUi, onIntent: (VideoEditorIntent) -> Unit) {
    val kind = panel.tab
    val ids = remember(kind, panel.hasLetters) { panel.choices }
    val groupName = stringResource(tabNameOf(kind))
    val none = stringResource(Res.string.anim_none)
    val currentId = panel.current?.id
    ChoiceRow(groupName, showHeading = false) {
        val count = ids.size + 1
        OptionTile(
            label = none,
            selected = currentId == null,
            onClick = { onIntent(VideoEditorIntent.AnimationPicked(kind, null)) },
            modifier = Modifier.height(MemixSize.touchTarget),
            spokenName = stringResource(Res.string.a11y_anim_tile, none, 1, count),
        )
        ids.forEachIndexed { index, id ->
            val name = textAnimationNameOf(id)?.let { stringResource(it) }.orEmpty()
            OptionTile(
                label = name,
                selected = id == currentId,
                onClick = { onIntent(VideoEditorIntent.AnimationPicked(kind, id)) },
                modifier = Modifier.height(MemixSize.touchTarget),
                spokenName = stringResource(Res.string.a11y_anim_tile, name, index + 2, count),
            )
        }
    }
}

// 0.1 s to 2 s in 0.1 s steps, up to what the caption leaves next to the other animation; hidden while the tab's choice is None.
@Composable
private fun DurationSlider(panel: AnimatePanelUi, anim: TextAnim, onIntent: (VideoEditorIntent) -> Unit) {
    val kind = panel.tab
    val min = TextAnimationCatalog.MIN_DURATION_US / MICROS_PER_SECOND
    val max = panel.maxUsOf(kind).coerceAtLeast(TextAnimationCatalog.MIN_DURATION_US) / MICROS_PER_SECOND
    // Nothing to choose between when only 0.1 s fits.
    if (max <= min) return
    Slider(
        label = stringResource(Res.string.anim_duration),
        value = (anim.durationUs / MICROS_PER_SECOND).coerceIn(min, max),
        onValueChange = { onIntent(VideoEditorIntent.AnimationLengthChanged(kind, (it * MICROS_PER_SECOND).toLong())) },
        valueText = stringResource(Res.string.transition_dur_value, secondsText(anim.durationUs)),
        valueRange = min..max,
        defaultValue = (TextAnimationCatalog.DEFAULT_DURATION_US / MICROS_PER_SECOND).coerceIn(min, max),
        step = TextAnimationCatalog.DURATION_STEP_US / MICROS_PER_SECOND,
        onValueChangeFinished = { onIntent(VideoEditorIntent.AnimationLengthReleased(kind)) },
    )
}

// Slow, Normal, Fast: one cycle takes 2 s, 1 s, 0.5 s. Shake runs at its own fixed rate, so it has no choice (spec → The list).
@Composable
private fun SpeedChoice(loop: TextAnim, onIntent: (VideoEditorIntent) -> Unit) {
    if (loop.id == TextAnimationCatalog.LOOP_SHAKE) return
    val groupName = stringResource(Res.string.anim_speed)
    val slow = stringResource(Res.string.anim_speed_slow)
    val normal = stringResource(Res.string.anim_speed_normal)
    val fast = stringResource(Res.string.anim_speed_fast)
    val segments = remember(slow, normal, fast) { listOf(Segment(slow), Segment(normal), Segment(fast)) }
    val selected = TextAnimationCatalog.cycles.indexOf(loop.durationUs).takeIf { it >= 0 } ?: NORMAL_INDEX
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(groupName, MemixTheme.type.bodyStrong, color = MemixColors.text)
        SegmentedChoice(segments, selected, { onIntent(VideoEditorIntent.AnimationSpeedPicked(TextAnimationCatalog.cycles[it])) }, groupName, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Hint(panel: AnimatePanelUi) {
    val shake = panel.tab == TextAnimKind.LOOP && panel.animLoop?.id == TextAnimationCatalog.LOOP_SHAKE
    val hint = when {
        shake -> stringResource(Res.string.anim_shake_fixed)
        panel.waitsForTransition -> stringResource(Res.string.anim_hint_transition)
        panel.tab == TextAnimKind.IN -> stringResource(Res.string.anim_hint_in)
        panel.tab == TextAnimKind.OUT -> stringResource(Res.string.anim_hint_out)
        else -> stringResource(Res.string.anim_hint_loop)
    }
    Text(hint, MemixTheme.type.label, Modifier.fillMaxWidth(), color = MemixColors.textSecondary)
}

private fun tabNameOf(kind: TextAnimKind) = when (kind) {
    TextAnimKind.IN -> Res.string.anim_tab_in
    TextAnimKind.OUT -> Res.string.anim_tab_out
    TextAnimKind.LOOP -> Res.string.anim_tab_loop
}

// "0.5": whole tenths of a second, with a point whatever the language (as the Transition panel's readout).
private fun secondsText(durationUs: Long): String {
    val step = TextAnimationCatalog.DURATION_STEP_US
    val tenths = (durationUs + step / 2) / step
    return "${tenths / TENTHS}.${tenths % TENTHS}"
}

private const val TENTHS = 10L
private const val MICROS_PER_SECOND = 1_000_000f
private const val NORMAL_INDEX = 1
