package app.memix.feature.templates

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Toast
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.domain.template.TemplatePreviewPlayer
import app.memix.core.domain.template.TemplatePreviewState
import app.memix.core.model.project.ProjectType
import app.memix.core.model.template.TemplateSide
import app.memix.feature.mediaimport.ImportWording
import app.memix.feature.mediaimport.ProjectImportSheet
import kotlinx.coroutines.flow.Flow
import app.memix.core.ui.EmptyState
import app.memix.core.ui.HideRow
import app.memix.core.ui.ReportRow
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.soundLengthText
import kotlinx.coroutines.flow.StateFlow
import memix.feature.templates.generated.resources.Res
import memix.feature.templates.generated.resources.a11y_template_preview
import memix.feature.templates.generated.resources.a11y_template_preview_pause
import memix.feature.templates.generated.resources.a11y_template_preview_play
import memix.feature.templates.generated.resources.a11y_template_sound_off
import memix.feature.templates.generated.resources.a11y_template_sound_on
import memix.feature.templates.generated.resources.templates_back_a11y
import memix.feature.templates.generated.resources.templates_credit
import memix.feature.templates.generated.resources.templates_error_body
import memix.feature.templates.generated.resources.templates_error_title
import memix.feature.templates.generated.resources.templates_gone_body
import memix.feature.templates.generated.resources.templates_gone_title
import memix.feature.templates.generated.resources.templates_hidden
import memix.feature.templates.generated.resources.templates_hide
import memix.feature.templates.generated.resources.templates_offline_body
import memix.feature.templates.generated.resources.templates_offline_title
import memix.feature.templates.generated.resources.templates_preview_offline
import memix.feature.templates.generated.resources.templates_report
import memix.feature.templates.generated.resources.templates_report_broken
import memix.feature.templates.generated.resources.templates_report_failed
import memix.feature.templates.generated.resources.templates_report_info
import memix.feature.templates.generated.resources.templates_report_offensive
import memix.feature.templates.generated.resources.templates_report_offline
import memix.feature.templates.generated.resources.templates_report_other
import memix.feature.templates.generated.resources.templates_report_prompt
import memix.feature.templates.generated.resources.templates_report_rights
import memix.feature.templates.generated.resources.templates_report_thanks
import memix.feature.templates.generated.resources.templates_reported
import memix.feature.templates.generated.resources.templates_retry
import memix.feature.templates.generated.resources.templates_summary_captions
import memix.feature.templates.generated.resources.templates_summary_clips
import memix.feature.templates.generated.resources.templates_summary_photos
import memix.feature.templates.generated.resources.templates_from_community
import memix.feature.templates.generated.resources.templates_gone_action
import memix.feature.templates.generated.resources.templates_fill_missing
import memix.feature.templates.generated.resources.templates_offline_assets
import memix.feature.templates.generated.resources.templates_open_failed
import memix.feature.templates.generated.resources.templates_storage_full
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val PREVIEW_MAX_HEIGHT_SHARE = 0.45f
private const val MICROS_PER_MILLI = 1_000L
private const val FACT_SEPARATOR = " · "
private const val VIDEO_RATIO = 9f / 16f
private const val PHOTO_RATIO = 4f / 5f

/**
 * The Template screen (spec P4-05 → The Template screen): the muted looping preview and the facts, then the slots the user fills and the pinned
 * Open in editor button. [previewSurface] is the engine's picture of the player, handed in by the composition root, which also opens the system
 * picker for [TemplateUiState.pickRequest] and the phone's storage screen ([onFreeUpSpace]). [events] brings the editor's opening ([onOpenEditor]).
 */
@Composable
fun TemplateScreen(
    state: TemplateUiState,
    preview: StateFlow<TemplatePreviewPlayer?>,
    events: Flow<TemplateEvent>,
    reduceMotion: Boolean,
    onIntent: (TemplateIntent) -> Unit,
    onBack: () -> Unit,
    onOpenEditor: (projectId: String, type: ProjectType) -> Unit,
    onFreeUpSpace: (requestedBytes: Long) -> Unit,
    previewSurface: @Composable (TemplatePreviewPlayer, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val detail = state.detail
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onIntent(TemplateIntent.StopPreview) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { onIntent(TemplateIntent.ResumePreview) }
    LaunchedEffect(detail?.previewUrl, reduceMotion) {
        if (detail?.previewUrl != null) onIntent(TemplateIntent.StartPreview(startPlaying = !reduceMotion))
    }
    val requesters = remember(state.slots.media.map { it.id }) { state.slots.media.associate { it.id to BringIntoViewRequester() } }
    val currentOnOpenEditor by rememberUpdatedState(onOpenEditor)
    LaunchedEffect(events, requesters) {
        events.collect { event ->
            when (event) {
                is TemplateEvent.OpenEditor -> currentOnOpenEditor(event.projectId, event.type)
                is TemplateEvent.ScrollToSlot -> requesters[event.slotId]?.bringIntoView()
            }
        }
    }
    Box(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.statusBars)) {
        Column(Modifier.fillMaxSize().coveredByModal(state.reportOpen)) {
            TopBar(detail?.name?.inLanguage(appLanguageCode()).orEmpty(), onBack)
            if (detail != null) {
                Ready(detail, state, requesters, preview, onIntent, previewSurface)
            } else {
                Unavailable(state.status, onIntent, onBack)
            }
        }
        FadingToast(state.toast, Modifier.align(Alignment.TopCenter).padding(top = MemixSize.navRowHeight, start = MemixSpacing.space4, end = MemixSpacing.space4)) { toast ->
            Toast(templateToastText(toast))
        }
        ReportSheet(state.reportOpen, onIntent)
        state.importUi?.let { importUi ->
            ProjectImportSheet(
                importUi,
                ImportWording.MEDIA,
                onIntent = { onIntent(TemplateIntent.Import(it)) },
                onPickAgain = { onIntent(TemplateIntent.PickAgain) },
                onFreeUpSpace = onFreeUpSpace,
            )
        }
    }
}

@Composable
private fun templateToastText(toast: TemplateToast): String = stringResource(
    when (toast) {
        TemplateToast.FILL_MISSING -> Res.string.templates_fill_missing
        TemplateToast.OFFLINE_ASSETS -> Res.string.templates_offline_assets
        TemplateToast.OPEN_FAILED -> Res.string.templates_open_failed
        TemplateToast.STORAGE_FULL -> Res.string.templates_storage_full
        TemplateToast.REPORT_SENT -> Res.string.templates_report_thanks
        TemplateToast.REPORT_OFFLINE -> Res.string.templates_report_offline
        TemplateToast.REPORT_FAILED -> Res.string.templates_report_failed
    },
)

@Composable
internal fun TopBar(title: String, onBack: () -> Unit, maxLines: Int = 1) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = MemixSize.navRowHeight), verticalAlignment = Alignment.CenterVertically) {
        IconButton(MemixIcons.ArrowBack, stringResource(Res.string.templates_back_a11y), onBack, Modifier.padding(start = MemixSpacing.space1))
        Text(title, MemixTheme.type.title, Modifier.weight(1f).padding(horizontal = MemixSpacing.space2).semantics { heading() }, maxLines = maxLines)
    }
}

@Composable
private fun Ready(
    detail: TemplateDetailUi,
    state: TemplateUiState,
    requesters: Map<String, BringIntoViewRequester>,
    preview: StateFlow<TemplatePreviewPlayer?>,
    onIntent: (TemplateIntent) -> Unit,
    previewSurface: @Composable (TemplatePreviewPlayer, Modifier) -> Unit,
) {
    // The page above the bar rides over the keyboard (the bar stays pinned above it); a focused field scrolls into view by itself.
    Column(Modifier.fillMaxSize().imePadding()) {
        // The scrolling column has no height of its own, so the band's share is taken from the viewport out here (plus the top bar: the spec's 45% is of the window).
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val bandMaxHeight = (maxHeight + MemixSize.navRowHeight) * PREVIEW_MAX_HEIGHT_SHARE
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                val player by preview.collectAsStateWithLifecycle()
                PreviewBand(detail, player, bandMaxHeight, onIntent, previewSurface)
                Facts(detail)
                Column(Modifier.padding(horizontal = MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
                    MediaSlotArea(state.slots, requesters, onPick = { onIntent(TemplateIntent.PickSlot(it)) })
                    CaptionSlotArea(state.slots, onCaption = { slotId, text -> onIntent(TemplateIntent.CaptionChanged(slotId, text)) })
                    ReportEntry(state.reported, state.hidden.takeIf { detail.community }, onHide = { onIntent(TemplateIntent.ToggleHidden) }, onOpen = { onIntent(TemplateIntent.OpenReport) })
                }
            }
        }
        OpenBar(state.button, onClick = { onIntent(TemplateIntent.OpenInEditor) })
    }
}

/** The black stage with the picture inside it, at most 45% of the window tall. */
@Composable
private fun PreviewBand(
    detail: TemplateDetailUi,
    player: TemplatePreviewPlayer?,
    maxHeight: Dp,
    onIntent: (TemplateIntent) -> Unit,
    previewSurface: @Composable (TemplatePreviewPlayer, Modifier) -> Unit,
) {
    val ratio = if (detail.side == TemplateSide.PHOTO) PHOTO_RATIO else VIDEO_RATIO
    val previewState = player?.state?.collectAsStateWithLifecycle()?.value
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val bandHeight = maxHeight.coerceAtMost(this.maxWidth / ratio)
        Box(Modifier.fillMaxWidth().height(bandHeight).background(MemixColors.stage), contentAlignment = Alignment.Center) {
            Picture(detail, player, previewState, onIntent, previewSurface, Modifier.fillMaxHeight().aspectRatio(ratio))
        }
    }
    // No file to play (never saved and offline, or damaged): the poster stays and says why. A community template never had one.
    if (detail.hasPreview && (detail.previewUrl == null || previewState?.failed == true)) {
        Text(
            stringResource(Res.string.templates_preview_offline),
            MemixTheme.type.label,
            Modifier.fillMaxWidth().padding(MemixSpacing.space4),
            color = MemixColors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Picture(
    detail: TemplateDetailUi,
    player: TemplatePreviewPlayer?,
    previewState: TemplatePreviewState?,
    onIntent: (TemplateIntent) -> Unit,
    previewSurface: @Composable (TemplatePreviewPlayer, Modifier) -> Unit,
    modifier: Modifier,
) {
    Box(modifier.background(MemixColors.surfaceRaised)) {
        PosterImage(detail.posterUrl, Modifier.fillMaxSize())
        if (player != null && previewState != null && !previewState.failed) {
            val videoAlpha by animateFloatAsState(if (previewState.firstFrameShown) 1f else 0f, tween(MemixMotion.durationPress), label = "preview-fade")
            val previewName = stringResource(Res.string.a11y_template_preview)
            val tapSource = remember { MutableInteractionSource() }
            previewSurface(
                player,
                Modifier.fillMaxSize().alpha(videoAlpha)
                    .semantics { contentDescription = previewName }
                    .clickable(tapSource, indication = null, role = Role.Button) { onIntent(TemplateIntent.TogglePreview) },
            )
            Controls(previewState.playing, previewState.muted, onIntent)
        }
    }
}

@Composable
private fun Controls(playing: Boolean, muted: Boolean, onIntent: (TemplateIntent) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        ScrimDisc(Modifier.align(Alignment.BottomStart)) {
            IconButton(
                if (playing) MemixIcons.Pause else MemixIcons.Play,
                stringResource(if (playing) Res.string.a11y_template_preview_pause else Res.string.a11y_template_preview_play),
                { onIntent(TemplateIntent.TogglePreview) },
            )
        }
        ScrimDisc(Modifier.align(Alignment.BottomEnd)) {
            IconButton(
                if (muted) MemixIcons.VolumeOff else MemixIcons.Sounds,
                stringResource(if (muted) Res.string.a11y_template_sound_on else Res.string.a11y_template_sound_off),
                { onIntent(TemplateIntent.ToggleSound) },
            )
        }
    }
}

@Composable
private fun ScrimDisc(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier.padding(MemixSpacing.space2).size(MemixSize.touchTarget).clip(MemixShapes.radiusFull).background(MemixColors.scrim)) { content() }
}

@Composable
private fun Facts(detail: TemplateDetailUi) {
    Column(Modifier.fillMaxWidth().padding(MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(detail.name.inLanguage(appLanguageCode()), MemixTheme.type.titleL)
        val typeWord = templateKindLabel(detail.kind)
        val clips = when {
            detail.clipCount == 0 -> null
            detail.photoSlotsOnly -> pluralStringResource(Res.plurals.templates_summary_photos, detail.clipCount, detail.clipCount)
            else -> pluralStringResource(Res.plurals.templates_summary_clips, detail.clipCount, detail.clipCount)
        }
        val captions = if (detail.captionCount > 0) pluralStringResource(Res.plurals.templates_summary_captions, detail.captionCount, detail.captionCount) else null
        val duration = detail.durationMs?.let { soundLengthText(it * MICROS_PER_MILLI) }
        val labelStyle = MemixTheme.type.label.copy(color = MemixColors.textSecondary)
        val timecodeStyle = MemixTheme.type.timecode.toSpanStyle()
        val line = remember(typeWord, clips, captions, duration, timecodeStyle) {
            buildAnnotatedString {
                append(typeWord)
                if (duration != null) {
                    append(FACT_SEPARATOR)
                    withStyle(timecodeStyle) { append(duration) }
                }
                listOfNotNull(clips, captions).forEach { append(FACT_SEPARATOR); append(it) }
            }
        }
        BasicText(line, style = labelStyle)
        if (detail.community) {
            Text(stringResource(Res.string.templates_from_community), MemixTheme.type.caption, color = MemixColors.textSecondary)
        }
        if (detail.credit != null) {
            Text(stringResource(Res.string.templates_credit, detail.credit), MemixTheme.type.caption, color = MemixColors.textMuted)
        }
    }
}

// "Hide this template" or its way back only for one another person shared (L-71); [hidden] is null for any other.
@Composable
private fun ReportEntry(reported: Boolean, hidden: Boolean?, onHide: () -> Unit, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = MemixSpacing.space4), horizontalAlignment = Alignment.CenterHorizontally) {
        if (hidden != null) HideRow(stringResource(if (hidden) Res.string.templates_hidden else Res.string.templates_hide), hidden, onHide)
        if (reported) {
            Text(stringResource(Res.string.templates_reported), MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
        } else {
            ReportRow(stringResource(Res.string.templates_report), onOpen)
        }
    }
}

/** One tap on a reason sends the report. */
@Composable
private fun ReportSheet(visible: Boolean, onIntent: (TemplateIntent) -> Unit) {
    Sheet(visible, onDismiss = { onIntent(TemplateIntent.CloseReport) }, title = stringResource(Res.string.templates_report_prompt)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
            SoundReportReason.entries.forEach { reason ->
                Button(stringResource(reason.label), { onIntent(TemplateIntent.Report(reason)) }, Modifier.fillMaxWidth())
            }
            Text(stringResource(Res.string.templates_report_info), MemixTheme.type.label, color = MemixColors.textSecondary)
        }
    }
}

private val SoundReportReason.label: StringResource
    get() = when (this) {
        SoundReportReason.RIGHTS -> Res.string.templates_report_rights
        SoundReportReason.OFFENSIVE -> Res.string.templates_report_offensive
        SoundReportReason.BROKEN -> Res.string.templates_report_broken
        SoundReportReason.OTHER -> Res.string.templates_report_other
    }

@Composable
private fun Unavailable(status: TemplateStatus, onIntent: (TemplateIntent) -> Unit, onBack: () -> Unit) {
    val retry: @Composable () -> Unit = {
        Button(stringResource(Res.string.templates_retry), { onIntent(TemplateIntent.Retry) }, variant = ButtonVariant.Primary)
    }
    when (status) {
        TemplateStatus.LOADING, TemplateStatus.READY -> Unit
        TemplateStatus.GONE -> EmptyState(
            stringResource(Res.string.templates_gone_title),
            stringResource(Res.string.templates_gone_body),
            action = { Button(stringResource(Res.string.templates_gone_action), onBack, variant = ButtonVariant.Primary) },
        )
        TemplateStatus.OFFLINE -> EmptyState(stringResource(Res.string.templates_offline_title), stringResource(Res.string.templates_offline_body), action = retry)
        TemplateStatus.FAILED -> EmptyState(stringResource(Res.string.templates_error_title), stringResource(Res.string.templates_error_body), action = retry)
    }
}
