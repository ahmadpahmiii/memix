package app.memix.feature.videoeditor.words

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Chip
import app.memix.core.designsystem.component.IndeterminateProgressBar
import app.memix.core.designsystem.component.ProgressBar
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.Sheet
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.core.domain.speech.SpokenIn
import app.memix.feature.videoeditor.AutoCaptionsUi
import app.memix.feature.videoeditor.CaptionProblem
import app.memix.feature.videoeditor.MicrophoneHooks
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.captions_cancel
import memix.feature.video_editor.generated.resources.captions_download
import memix.feature.video_editor.generated.resources.captions_downloading
import memix.feature.video_editor.generated.resources.captions_failed
import memix.feature.video_editor.generated.resources.captions_hint
import memix.feature.video_editor.generated.resources.captions_in
import memix.feature.video_editor.generated.resources.captions_in_overlay
import memix.feature.video_editor.generated.resources.captions_in_video
import memix.feature.video_editor.generated.resources.captions_in_voice
import memix.feature.video_editor.generated.resources.captions_language
import memix.feature.video_editor.generated.resources.captions_lines
import memix.feature.video_editor.generated.resources.captions_listening
import memix.feature.video_editor.generated.resources.captions_looking
import memix.feature.video_editor.generated.resources.captions_microphone
import memix.feature.video_editor.generated.resources.captions_no_download
import memix.feature.video_editor.generated.resources.captions_not_allowed
import memix.feature.video_editor.generated.resources.captions_nothing_said
import memix.feature.video_editor.generated.resources.captions_pace
import memix.feature.video_editor.generated.resources.captions_remove
import memix.feature.video_editor.generated.resources.captions_tap_instead
import memix.feature.video_editor.generated.resources.captions_unsupported
import memix.feature.video_editor.generated.resources.captions_words
import memix.feature.video_editor.generated.resources.captions_write
import memix.feature.video_editor.generated.resources.tool_auto_captions
import memix.feature.video_editor.generated.resources.voiceover_open_settings
import org.jetbrains.compose.resources.stringResource

/** The Auto captions sheet (L-56, spec docs/ux/specs/L-56-auto-captions.md): which language is spoken, where, and how much shows at a time; then the wait. */
@Composable
internal fun AutoCaptionsSheet(sheet: AutoCaptionsUi?, microphone: MicrophoneHooks, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<AutoCaptionsUi>(1) }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    // A tap beside the sheet doesn't throw a long listen away; Cancel, back and the close button stop it.
    Sheet(visible = sheet != null, onDismiss = { onIntent(VideoEditorIntent.CloseAutoCaptions) }, title = stringResource(Res.string.tool_auto_captions), blocking = sheet?.work != null) {
        val languages = shown?.languages
        val work = shown?.work
        when {
            shown == null -> Unit
            work != null -> Working(stringResource(if (work.isDownload) Res.string.captions_downloading else Res.string.captions_listening), work.progress) { onIntent(VideoEditorIntent.CloseAutoCaptions) }
            languages == null -> {
                val looking = stringResource(Res.string.captions_looking)
                Text(looking, MemixTheme.type.body, color = MemixColors.textSecondary)
                IndeterminateProgressBar(looking)
            }
            languages.isEmpty() -> {
                Text(stringResource(Res.string.captions_unsupported), MemixTheme.type.body, color = MemixColors.textSecondary)
                Button(stringResource(Res.string.captions_tap_instead), { onIntent(VideoEditorIntent.TapWordsInstead) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
            }
            else -> Choosing(shown, languages, microphone, onIntent)
        }
    }
}

@Composable
private fun ColumnScope.Choosing(sheet: AutoCaptionsUi, languages: ImmutableList<SpeechLanguage>, microphone: MicrophoneHooks, onIntent: (VideoEditorIntent) -> Unit) {
    val language = sheet.language ?: return
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        Text(stringResource(Res.string.captions_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            LanguageRow(stringResource(Res.string.captions_language), languages, language, { it.tag }, { it.name }) { onIntent(VideoEditorIntent.CaptionLanguage(it.tag)) }
            if (language.asksMicrophone) Text(stringResource(Res.string.captions_microphone), MemixTheme.type.caption, color = MemixColors.textSecondary)
        }
        if (sheet.places.size > 1) {
            val names = sheet.places.map { stringResource(it.label) }
            Choice(stringResource(Res.string.captions_in), names, sheet.places.indexOf(sheet.place)) { onIntent(VideoEditorIntent.CaptionPlace(sheet.places[it])) }
        }
        Choice(stringResource(Res.string.captions_pace), listOf(stringResource(Res.string.captions_lines), stringResource(Res.string.captions_words)), if (sheet.inLines) 0 else 1) {
            onIntent(VideoEditorIntent.CaptionLines(it == 0))
        }
        Button(stringResource(Res.string.captions_tap_instead), { onIntent(VideoEditorIntent.TapWordsInstead) }, variant = ButtonVariant.Ghost)
        if (sheet.hasCaptions) Button(stringResource(Res.string.captions_remove), { onIntent(VideoEditorIntent.RemoveAutoCaptions) }, variant = ButtonVariant.Ghost)
    }
    // Outside the part that scrolls, so it is in sight on every phone.
    sheet.problem?.let { Problem(it, microphone) }
    Button(
        stringResource(if (language.isReady) Res.string.captions_write else Res.string.captions_download),
        {
            if (!language.asksMicrophone || microphone.isGranted()) return@Button onIntent(VideoEditorIntent.WriteCaptions)
            microphone.request { granted -> onIntent(if (granted) VideoEditorIntent.WriteCaptions else VideoEditorIntent.CaptionsRefused) }
        },
        Modifier.fillMaxWidth(),
        ButtonVariant.Primary,
    )
}

/** A row of languages to pick one from. The picked one is brought into sight when it isn't: the phone may have found it far down the row. */
@Composable
internal fun <T> LanguageRow(name: String, languages: ImmutableList<T>, picked: T, tagOf: (T) -> String, nameOf: (T) -> String, onPick: (T) -> Unit) {
    val at = languages.indexOf(picked).coerceAtLeast(0)
    val row = rememberLazyListState(at)
    LaunchedEffect(at) { if (row.layoutInfo.visibleItemsInfo.none { it.index == at }) row.scrollToItem(at) }
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(name, MemixTheme.type.bodyStrong, Modifier.semantics { heading() }, color = MemixColors.text)
        LazyRow(Modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = name }, row, horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            items(languages, key = tagOf) { Chip(nameOf(it), it == picked, { onPick(it) }) }
        }
    }
}

@Composable
internal fun Choice(name: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(name, MemixTheme.type.bodyStrong, Modifier.semantics { heading() }, color = MemixColors.text)
        SegmentedChoice(options.map { Segment(it) }, selected, onSelect, name, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Problem(problem: CaptionProblem, microphone: MicrophoneHooks) {
    val text = when (problem) {
        CaptionProblem.NOT_ALLOWED -> Res.string.captions_not_allowed
        CaptionProblem.NO_DOWNLOAD -> Res.string.captions_no_download
        CaptionProblem.FAILED -> Res.string.captions_failed
        CaptionProblem.NOTHING_SAID -> Res.string.captions_nothing_said
    }
    Text(stringResource(text), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (problem == CaptionProblem.NOT_ALLOWED) Button(stringResource(Res.string.voiceover_open_settings), microphone.openSettings)
}

@Composable
internal fun Working(doing: String, progress: Float?, onStop: () -> Unit) {
    // Said once; the bar tells how far it is.
    Text(doing, MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MemixColors.textSecondary)
    if (progress == null) IndeterminateProgressBar(doing) else ProgressBar(progress, "${(progress * PERCENT).roundToInt()}%")
    Button(stringResource(Res.string.captions_cancel), onStop, Modifier.fillMaxWidth())
}

internal val SpokenIn.label
    get() = when (this) {
        SpokenIn.VIDEO -> Res.string.captions_in_video
        SpokenIn.OVERLAY -> Res.string.captions_in_overlay
        SpokenIn.VOICE -> Res.string.captions_in_voice
    }

private const val PERCENT = 100
