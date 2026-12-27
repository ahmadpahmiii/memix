package app.memix.feature.videoeditor.export

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.padding
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.Sheet
import app.memix.core.domain.video.EXPORT_FRAME_RATES
import app.memix.core.domain.video.ExportResolution
import app.memix.core.domain.video.PostingAdvice
import app.memix.core.model.ads.WatermarkAdState
import app.memix.core.ui.SizeRounding
import app.memix.core.ui.export.ExportNotice
import app.memix.core.ui.export.ExportNoticeText
import app.memix.core.ui.export.ExportSheetHeading
import app.memix.core.ui.export.ExportWatermarkRow
import app.memix.core.ui.fileSizeText
import app.memix.core.ui.shortDurationText
import app.memix.feature.videoeditor.ExportSheetUi
import app.memix.feature.videoeditor.VideoEditorIntent
import memix.feature.video_editor.generated.resources.Res
import memix.core.ui.generated.resources.Res as UiRes
import memix.feature.video_editor.generated.resources.export_advice_fps
import memix.feature.video_editor.generated.resources.export_advice_grain
import memix.feature.video_editor.generated.resources.export_advice_small
import memix.feature.video_editor.generated.resources.export_best
import memix.feature.video_editor.generated.resources.export_best_line
import memix.feature.video_editor.generated.resources.export_custom
import memix.feature.video_editor.generated.resources.export_estimate
import memix.feature.video_editor.generated.resources.export_facts_a11y
import memix.feature.video_editor.generated.resources.export_facts_format
import memix.feature.video_editor.generated.resources.export_fps
import memix.feature.video_editor.generated.resources.export_fps_a11y
import memix.feature.video_editor.generated.resources.export_frame_rate
import memix.feature.video_editor.generated.resources.export_lowered_notice
import memix.feature.video_editor.generated.resources.export_missing_media
import memix.feature.video_editor.generated.resources.export_no_space
import memix.feature.video_editor.generated.resources.export_quality
import memix.feature.video_editor.generated.resources.export_resolution
import memix.feature.video_editor.generated.resources.export_cutout_note
import memix.feature.video_editor.generated.resources.export_start
import memix.core.ui.generated.resources.export_title
import memix.core.ui.generated.resources.import_free_up_space
import org.jetbrains.compose.resources.stringResource

/**
 * The Export sheet (spec docs/ux/specs/P1-12-export.md → Export sheet): the "EXPORT" hero, Resolution and Frame rate,
 * the facts line, the notices that apply, and Export video. [sheet] null keeps it closed. [onFreeUpSpace] opens the
 * phone's storage screen asking for the given bytes; null hides Free up space (no such screen on this phone).
 */
@Composable
internal fun ExportSheet(
    sheet: ExportSheetUi?,
    watermarkAd: WatermarkAdState,
    missingMedia: Boolean,
    hasCutOut: Boolean,
    onIntent: (VideoEditorIntent) -> Unit,
    onFreeUpSpace: ((Long) -> Unit)?,
) {
    // The last content stays while the sheet slides away, not an empty panel (spec → While it closes).
    var lastSheet by remember { mutableStateOf(sheet) }
    if (sheet != null) lastSheet = sheet
    Sheet(
        visible = sheet != null,
        onDismiss = { onIntent(VideoEditorIntent.CloseExportSheet) },
        title = stringResource(UiRes.string.export_title),
        heroTitle = true,
    ) {
        val shown = lastSheet ?: return@Sheet
        // The middle scrolls at 200% font; the hero and Export video stay put (Sheet rule).
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4),
        ) {
            Settings(shown, onIntent)
            ExportWatermarkRow(watermarkAd, photo = false, onRemove = { onIntent(VideoEditorIntent.RemoveWatermark) })
            // One Column without spacing: a hidden notice takes no room, a shown one brings its own gap (spec → Spacing).
            Column {
                FactsLine(shown)
                // A removed background costs time (spec P4-13 → Export): one quiet line, as the facts line's neighbor.
                if (hasCutOut) Text(stringResource(Res.string.export_cutout_note), MemixTheme.type.label, color = MemixColors.textSecondary, modifier = Modifier.padding(top = MemixSpacing.space2))
                shown.advice?.let { Text(stringResource(it.text()), MemixTheme.type.label, color = MemixColors.textSecondary, modifier = Modifier.padding(top = MemixSpacing.space2)) }
                Notices(shown, missingMedia, onFreeUpSpace)
            }
        }
        Button(
            stringResource(Res.string.export_start),
            { onIntent(VideoEditorIntent.ExportVideo) },
            Modifier.fillMaxWidth(),
            ButtonVariant.Primary,
        )
    }
}

@Composable
private fun Settings(sheet: ExportSheetUi, onIntent: (VideoEditorIntent) -> Unit) {
    val quality = stringResource(Res.string.export_quality)
    SegmentedChoice(
        listOf(Segment(stringResource(Res.string.export_best)), Segment(stringResource(Res.string.export_custom))),
        if (sheet.custom) 1 else 0,
        { onIntent(VideoEditorIntent.ExportPresetTapped(custom = it == 1)) },
        quality,
        Modifier.fillMaxWidth(),
    )
    if (!sheet.custom) {
        val line = stringResource(Res.string.export_best_line, sheet.choice.resolution.label, stringResource(Res.string.export_fps, sheet.choice.frameRate))
        return Text(line, MemixTheme.type.body, color = MemixColors.textSecondary)
    }
    val resolutionHeading = stringResource(Res.string.export_resolution)
    ExportSheetHeading(resolutionHeading)
    SegmentedChoice(
        ExportResolution.entries.map { Segment(it.label) },
        ExportResolution.entries.indexOf(sheet.choice.resolution),
        { onIntent(VideoEditorIntent.ExportResolutionTapped(it)) },
        resolutionHeading,
        Modifier.fillMaxWidth(),
    )
    val frameRateHeading = stringResource(Res.string.export_frame_rate)
    ExportSheetHeading(frameRateHeading)
    SegmentedChoice(
        EXPORT_FRAME_RATES.map { Segment(stringResource(Res.string.export_fps, it), stringResource(Res.string.export_fps_a11y, it)) },
        EXPORT_FRAME_RATES.indexOf(sheet.choice.frameRate),
        { onIntent(VideoEditorIntent.ExportFrameRateTapped(it)) },
        frameRateHeading,
        Modifier.fillMaxWidth(),
    )
}

private fun PostingAdvice.text() = when (this) {
    PostingAdvice.GRAIN -> Res.string.export_advice_grain
    PostingAdvice.SMALL_CLIP -> Res.string.export_advice_small
    PostingAdvice.HIGH_FRAME_RATE -> Res.string.export_advice_fps
}

// "MP4 · H.264 · AAC" and "Up to 18 MB · about 20 s", side by side, wrapping to two lines when they don't fit. One node.
@Composable
private fun FactsLine(sheet: ExportSheetUi) {
    val format = stringResource(Res.string.export_facts_format, sheet.codec.label)
    val size = sheet.estimate?.let { fileSizeText(it.maxSizeBytes, SizeRounding.UP) }
    val time = sheet.estimate?.let { shortDurationText(it.seconds) }
    val estimate = if (size != null && time != null) stringResource(Res.string.export_estimate, size, time) else null
    // Spoken without the middle dots: "MP4, H.264, AAC. Up to 18 MB, about 20 s".
    val spoken = if (size != null && time != null) {
        stringResource(Res.string.export_facts_a11y, sheet.codec.label, size, time)
    } else {
        format.replace(" · ", ", ")
    }
    FlowRow(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(format, MemixTheme.type.timecode, color = MemixColors.textSecondary)
        if (estimate != null) Text(estimate, MemixTheme.type.timecode, color = MemixColors.textSecondary)
    }
}

// In the spec's order, above Export video; each fades in and out in 120 ms (spec → Motion).
@Composable
private fun Notices(sheet: ExportSheetUi, missingMedia: Boolean, onFreeUpSpace: ((Long) -> Unit)?) {
    ExportNotice(sheet.loweredTo != null) {
        val lowered = sheet.loweredTo ?: sheet.choice
        ExportNoticeText(stringResource(Res.string.export_lowered_notice, lowered.resolution.label, stringResource(Res.string.export_fps, lowered.frameRate)))
    }
    ExportNotice(sheet.spaceShortBytes != null) {
        val shortBytes = sheet.spaceShortBytes ?: 0L
        Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1)) {
            ExportNoticeText(stringResource(Res.string.export_no_space, fileSizeText(shortBytes, SizeRounding.UP), sheet.choice.resolution.label))
            if (onFreeUpSpace != null) {
                // The storage screen is asked for the total the export needs, not the amount missing (spec → Free space).
                Button(stringResource(UiRes.string.import_free_up_space), { onFreeUpSpace(sheet.spaceNeededBytes) }, variant = ButtonVariant.Quiet)
            }
        }
    }
    ExportNotice(missingMedia) { ExportNoticeText(stringResource(Res.string.export_missing_media)) }
}
