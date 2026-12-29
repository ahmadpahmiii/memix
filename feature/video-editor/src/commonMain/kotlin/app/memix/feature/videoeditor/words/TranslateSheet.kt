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
import app.memix.core.domain.translate.TranslationLanguage
import app.memix.feature.videoeditor.TranslateProblem
import app.memix.feature.videoeditor.TranslateUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlinx.collections.immutable.ImmutableList
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.captions_downloading
import memix.feature.video_editor.generated.resources.captions_looking
import memix.feature.video_editor.generated.resources.captions_no_download
import memix.feature.video_editor.generated.resources.tool_translate
import memix.feature.video_editor.generated.resources.translate_credit
import memix.feature.video_editor.generated.resources.translate_failed
import memix.feature.video_editor.generated.resources.translate_from
import memix.feature.video_editor.generated.resources.translate_hint
import memix.feature.video_editor.generated.resources.translate_instead
import memix.feature.video_editor.generated.resources.translate_new_language
import memix.feature.video_editor.generated.resources.translate_no_room
import memix.feature.video_editor.generated.resources.translate_place
import memix.feature.video_editor.generated.resources.translate_remove
import memix.feature.video_editor.generated.resources.translate_to
import memix.feature.video_editor.generated.resources.translate_under
import memix.feature.video_editor.generated.resources.translate_unsupported
import memix.feature.video_editor.generated.resources.translate_with_google
import memix.feature.video_editor.generated.resources.translate_working
import org.jetbrains.compose.resources.stringResource

/** The Translate sheet (L-63, spec docs/ux/specs/L-63-second-language.md): from which language to which, and where the translation goes; then the wait. */
@Composable
internal fun TranslateSheet(sheet: TranslateUi?, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<TranslateUi>(1) }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    val onClose = { onIntent(VideoEditorIntent.CloseTranslate) }
    Sheet(visible = sheet != null, onDismiss = onClose, title = stringResource(Res.string.tool_translate), blocking = sheet?.work != null) {
        val languages = shown?.languages
        val work = shown?.work
        when {
            shown == null -> Unit
            work != null -> Working(stringResource(if (work.isDownload) Res.string.captions_downloading else Res.string.translate_working), work.progress, onClose)
            languages == null -> {
                val looking = stringResource(Res.string.captions_looking)
                Text(looking, MemixTheme.type.body, color = MemixColors.textSecondary)
                IndeterminateProgressBar(looking)
            }
            languages.isEmpty() -> Text(stringResource(Res.string.translate_unsupported), MemixTheme.type.body, color = MemixColors.textSecondary)
            else -> Choosing(shown, languages, onIntent)
        }
    }
}

@Composable
private fun ColumnScope.Choosing(sheet: TranslateUi, languages: ImmutableList<TranslationLanguage>, onIntent: (VideoEditorIntent) -> Unit) {
    val from = sheet.from ?: return
    val to = sheet.to ?: return
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        Text(stringResource(Res.string.translate_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        LanguageRow(stringResource(Res.string.translate_from), languages, from, { it.tag }, { it.name }) { onIntent(VideoEditorIntent.TranslateFrom(it.tag)) }
        LanguageRow(stringResource(Res.string.translate_to), languages, to, { it.tag }, { it.name }) { onIntent(VideoEditorIntent.TranslateTo(it.tag)) }
        Choice(stringResource(Res.string.translate_place), listOf(stringResource(Res.string.translate_under), stringResource(Res.string.translate_instead)), if (sheet.isUnder) 0 else 1) {
            onIntent(VideoEditorIntent.TranslateUnder(it == 0))
        }
        if (!from.isReady || !to.isReady) Text(stringResource(Res.string.translate_new_language), MemixTheme.type.caption, color = MemixColors.textSecondary)
        if (sheet.hasTranslations) Button(stringResource(Res.string.translate_remove), { onIntent(VideoEditorIntent.RemoveTranslations) }, variant = ButtonVariant.Ghost)
    }
    // Outside the part that scrolls, so it is in sight on every phone.
    sheet.problem?.let { Text(stringResource(it.label), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    Button(stringResource(if (sheet.isGoogle) Res.string.translate_with_google else Res.string.tool_translate), { onIntent(VideoEditorIntent.Translate) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
    // Google asks for both: its name on the button, and this line.
    if (sheet.isGoogle) Text(stringResource(Res.string.translate_credit), MemixTheme.type.caption, color = MemixColors.textSecondary)
}

private val TranslateProblem.label
    get() = when (this) {
        TranslateProblem.NO_DOWNLOAD -> Res.string.captions_no_download
        TranslateProblem.NO_ROOM -> Res.string.translate_no_room
        TranslateProblem.FAILED -> Res.string.translate_failed
    }
