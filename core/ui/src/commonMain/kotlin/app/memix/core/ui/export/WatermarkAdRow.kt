package app.memix.core.ui.export

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.model.ads.WatermarkAdState
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.export_watermark_title
import memix.core.ui.generated.resources.watermark_ad_body
import memix.core.ui.generated.resources.watermark_ad_body_photo
import memix.core.ui.generated.resources.watermark_done_body
import memix.core.ui.generated.resources.watermark_done_title
import memix.core.ui.generated.resources.watermark_done_title_photo
import memix.core.ui.generated.resources.watermark_early
import memix.core.ui.generated.resources.watermark_loading
import memix.core.ui.generated.resources.watermark_nofill
import memix.core.ui.generated.resources.watermark_offline
import memix.core.ui.generated.resources.watermark_remove
import memix.core.ui.generated.resources.watermark_remove_a11y
import memix.core.ui.generated.resources.watermark_retry
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The watermark row in both editors' Export sheets (spec P5-02 → Layout, States; P1-13 → Export sheet row): "Memix watermark", a line
 * for the state, and the Quiet button the state calls for. The container is information, not a control: no press state, only the
 * button has one. One composable for video and photo; [photo] only changes the words ("picture" for "export").
 *
 * The button sits at the row's end, and drops under the line when the line would have too little room beside it (long languages,
 * large fonts). Nothing is cut. A state change cross-fades in 120 ms and the rows below move without animation.
 */
@Composable
fun ExportWatermarkRow(state: WatermarkAdState, photo: Boolean, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    ConfirmHapticWhenDone(state)
    Box(
        modifier
            .fillMaxWidth()
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .padding(MemixSpacing.space3),
    ) {
        Crossfade(state, animationSpec = tween(MemixMotion.durationPress), label = "watermark-row") { shown ->
            TextBesideAction(
                text = { RowText(shown, photo) },
                action = actionOf(shown, photo, onRemove),
            )
        }
    }
}

// One Confirm tick when the reward lands while this row is on screen (spec → Interactions); not when a sheet opens already holding one.
@Composable
private fun ConfirmHapticWhenDone(state: WatermarkAdState) {
    val haptics = LocalHapticFeedback.current
    var previous by remember { mutableStateOf(state) }
    LaunchedEffect(state) {
        if (state == WatermarkAdState.Done && previous != WatermarkAdState.Done) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        previous = state
    }
}

@Composable
private fun RowText(state: WatermarkAdState, photo: Boolean) {
    val done = state == WatermarkAdState.Done
    val title = stringResource(
        when {
            !done -> Res.string.export_watermark_title
            photo -> Res.string.watermark_done_title_photo
            else -> Res.string.watermark_done_title
        },
    )
    val line = stringResource(lineOf(state, photo))
    // One merged node, a polite live region: a state change is spoken without taking focus (title, then the line).
    Column(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), verticalAlignment = Alignment.CenterVertically) {
            if (done) Icon(MemixIcons.Check, null, MemixColors.success, size = MemixSize.iconMedium)
            Text(title, MemixTheme.type.bodyStrong)
        }
        Text(line, MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

private fun lineOf(state: WatermarkAdState, photo: Boolean): StringResource = when (state) {
    WatermarkAdState.Available, WatermarkAdState.Loading -> if (photo) Res.string.watermark_ad_body_photo else Res.string.watermark_ad_body
    WatermarkAdState.Done -> Res.string.watermark_done_body
    WatermarkAdState.ClosedEarly -> Res.string.watermark_early
    WatermarkAdState.NoFill -> Res.string.watermark_nofill
    WatermarkAdState.Offline -> Res.string.watermark_offline
}

// The button the state calls for, or null in Done. Remove while no ad is on its way; Try again after a failure; "Loading ad…" while one is.
@Composable
private fun actionOf(state: WatermarkAdState, photo: Boolean, onRemove: () -> Unit): (@Composable () -> Unit)? = when (state) {
    WatermarkAdState.Done -> null
    WatermarkAdState.Loading -> {
        { Button(
                stringResource(Res.string.watermark_loading), onRemove,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ButtonVariant.Quiet, MemixIcons.Play, busy = true,
            ) }
    }
    WatermarkAdState.Available, WatermarkAdState.ClosedEarly -> {
        { RowButton(Res.string.watermark_remove, MemixIcons.Play, onRemove, spokenName = Res.string.watermark_remove_a11y) }
    }
    WatermarkAdState.NoFill, WatermarkAdState.Offline -> {
        { RowButton(Res.string.watermark_retry, MemixIcons.RotateRight, onRemove, spokenName = null) }
    }
}

// Named in full for TalkBack ("Remove watermark by watching an ad" begins with the visible word, SC 2.5.3); Try again is named by its label.
@Composable
private fun RowButton(label: StringResource, icon: DrawableResource, onClick: () -> Unit, spokenName: StringResource?) {
    val spoken = spokenName?.let { stringResource(it) }
    val named = if (spoken == null) Modifier else Modifier.clearAndSetSemantics {
        contentDescription = spoken
        role = Role.Button
        onClick { onClick(); true }
    }
    Button(stringResource(label), onClick, named, ButtonVariant.Quiet, icon)
}

/**
 * [text] with [action] at the end of the same line, centered; when the text would get less than [MIN_TEXT_SHARE] of the width beside
 * the button, the button goes under the text, start-aligned. No [action]: just the text.
 */
@Composable
private fun TextBesideAction(text: @Composable () -> Unit, action: (@Composable () -> Unit)?) {
    if (action == null) return Column(Modifier.fillMaxWidth()) { text() }
    val gap = MemixSpacing.space2
    Layout({ text(); action() }, Modifier.fillMaxWidth()) { measurables, constraints ->
        val width = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val sidePaddingPx = MemixSpacing.space2.roundToPx()
        val button = measurables[1].measure(Constraints(maxWidth = width))
        val textWidthBeside = width - button.width - gapPx
        if (textWidthBeside >= width * MIN_TEXT_SHARE) {
            val body = measurables[0].measure(Constraints(maxWidth = textWidthBeside))
            val height = maxOf(body.height, button.height)
            layout(width, height) {
                body.place(0, (height - body.height) / 2)
                button.place(width - button.width, (height - button.height) / 2)
            }
        } else {
            val body = measurables[0].measure(Constraints(maxWidth = width))
            layout(width, body.height + button.height) {
                body.place(0, 0)
                // The Quiet button's own side padding is taken back, so its icon lines up with the text above.
                button.place(-sidePaddingPx, body.height)
            }
        }
    }
}

private const val MIN_TEXT_SHARE = 0.6f
