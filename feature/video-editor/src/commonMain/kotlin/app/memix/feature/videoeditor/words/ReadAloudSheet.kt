package app.memix.feature.videoeditor.words

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.IndeterminateProgressBar
import app.memix.core.designsystem.component.Sheet
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.feature.videoeditor.ReadAloudUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlinx.collections.immutable.ImmutableList
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.captions_looking
import memix.feature.video_editor.generated.resources.read_all
import memix.feature.video_editor.generated.resources.read_failed
import memix.feature.video_editor.generated.resources.read_hint
import memix.feature.video_editor.generated.resources.read_language
import memix.feature.video_editor.generated.resources.read_no_language
import memix.feature.video_editor.generated.resources.read_none
import memix.feature.video_editor.generated.resources.read_one
import memix.feature.video_editor.generated.resources.read_tap
import memix.feature.video_editor.generated.resources.read_voice
import memix.feature.video_editor.generated.resources.read_voices
import memix.feature.video_editor.generated.resources.read_what
import memix.feature.video_editor.generated.resources.read_working
import memix.feature.video_editor.generated.resources.tool_read_aloud
import org.jetbrains.compose.resources.stringResource

/** The Read aloud sheet (L-57, spec docs/ux/specs/L-57-read-aloud.md): a language, a voice to listen to, and which texts it reads; then the wait. */
@Composable
internal fun ReadAloudSheet(sheet: ReadAloudUi?, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<ReadAloudUi>(1) }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    val onClose = { onIntent(VideoEditorIntent.CloseReadAloud) }
    Sheet(visible = sheet != null, onDismiss = onClose, title = stringResource(Res.string.tool_read_aloud), blocking = sheet?.work != null) {
        val languages = shown?.languages
        val work = shown?.work
        when {
            shown == null -> Unit
            work != null -> Working(stringResource(Res.string.read_working), work.progress, onClose)
            languages == null -> {
                val looking = stringResource(Res.string.captions_looking)
                Text(looking, MemixTheme.type.body, color = MemixColors.textSecondary)
                IndeterminateProgressBar(looking)
            }
            languages.isEmpty() -> Text(stringResource(Res.string.read_none), MemixTheme.type.body, color = MemixColors.textSecondary)
            else -> Choosing(shown, languages, onIntent)
        }
    }
}

@Composable
private fun ColumnScope.Choosing(sheet: ReadAloudUi, languages: ImmutableList<SpeechLanguage>, onIntent: (VideoEditorIntent) -> Unit) {
    val language = sheet.language ?: return
    val voice = sheet.voice ?: return
    // Android gives its voices no names.
    val names = sheet.voices.mapIndexed { index, one -> one.id to (one.name ?: stringResource(Res.string.read_voice, index + 1)) }.toMap()
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        Text(stringResource(Res.string.read_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        if (sheet.isLanguageMissing) Text(stringResource(Res.string.read_no_language), MemixTheme.type.body)
        LanguageRow(stringResource(Res.string.read_language), languages, language, { it.tag }, { it.name }) { onIntent(VideoEditorIntent.ReadAloudLanguage(it.tag)) }
        LanguageRow(stringResource(Res.string.read_voices), sheet.voices, voice, { it.id }, { names.getValue(it.id) }) { onIntent(VideoEditorIntent.ReadAloudVoice(it.id)) }
        Text(stringResource(Res.string.read_tap), MemixTheme.type.caption, color = MemixColors.textSecondary)
        if (sheet.hasMore) {
            Choice(stringResource(Res.string.read_what), listOf(stringResource(Res.string.read_one), stringResource(Res.string.read_all)), if (sheet.readsAll) 1 else 0) {
                onIntent(VideoEditorIntent.ReadAloudAll(it == 1))
            }
        }
    }
    // Outside the part that scrolls, so it is in sight on every phone.
    if (sheet.hasFailed) Text(stringResource(Res.string.read_failed), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    Button(stringResource(Res.string.tool_read_aloud), { onIntent(VideoEditorIntent.ReadAloud) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
}
