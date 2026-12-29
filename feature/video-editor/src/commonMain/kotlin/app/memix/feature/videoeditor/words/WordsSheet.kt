package app.memix.feature.videoeditor.words

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Sheet
import app.memix.core.model.project.WordTapCatalog
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.WordsProblem
import app.memix.feature.videoeditor.WordsSheetUi
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.captions_in
import memix.feature.video_editor.generated.resources.captions_lines
import memix.feature.video_editor.generated.resources.captions_pace
import memix.feature.video_editor.generated.resources.captions_words
import memix.feature.video_editor.generated.resources.tool_words
import memix.feature.video_editor.generated.resources.words_count
import memix.feature.video_editor.generated.resources.words_example
import memix.feature.video_editor.generated.resources.words_finding
import memix.feature.video_editor.generated.resources.words_hint
import memix.feature.video_editor.generated.resources.words_more_than_sung
import memix.feature.video_editor.generated.resources.words_no_voice
import memix.feature.video_editor.generated.resources.words_place
import memix.feature.video_editor.generated.resources.words_remove
import memix.feature.video_editor.generated.resources.words_start
import memix.feature.video_editor.generated.resources.words_tap_instead
import memix.feature.video_editor.generated.resources.words_too_many
import memix.feature.video_editor.generated.resources.words_unread
import memix.feature.video_editor.generated.resources.words_voice_hint
import org.jetbrains.compose.resources.stringResource

/**
 * The Words sheet: one field for the words, then Memix puts them on the voice (L-67, spec docs/ux/specs/L-67-words-on-the-voice.md) or the user taps along (L-41, spec
 * docs/ux/specs/L-41-tap-the-words.md; the tapping itself is on [WordTapBar]). A video without sound only has the tapping.
 */
@Composable
internal fun WordsSheet(sheet: WordsSheetUi?, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<WordsSheetUi>(1) }
    val field = rememberTextFieldState()
    LaunchedEffect(sheet != null) { if (sheet != null && field.text.toString() != sheet.text) field.edit { replace(0, length, sheet.text) } }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    Sheet(visible = sheet != null, onDismiss = { onIntent(VideoEditorIntent.CloseWordsSheet(field.text.toString())) }, title = stringResource(Res.string.tool_words), blocking = sheet?.progress != null) {
        val progress = shown?.progress
        if (progress != null) Working(stringResource(Res.string.words_finding), progress) { onIntent(VideoEditorIntent.CloseWordsSheet(field.text.toString())) } else if (shown != null) WordsContent(shown, field, onIntent)
    }
}

@Composable
private fun ColumnScope.WordsContent(sheet: WordsSheetUi, field: TextFieldState, onIntent: (VideoEditorIntent) -> Unit) {
    val count by remember { derivedStateOf { WordTapCatalog.wordsOf(field.text.toString()).size } }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Nothing typed yet: the field asks for it.
    fun go(intent: (String) -> VideoEditorIntent) {
        if (count > 0) return onIntent(intent(field.text.toString()))
        focus.requestFocus()
        keyboard?.show()
    }
    Column(
        // The button under it stays in sight above the keyboard.
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        Text(stringResource(if (sheet.place == null) Res.string.words_hint else Res.string.words_voice_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        WordsField(field, focus)
        val isTooMany = count > WordTapCatalog.MAX_WORDS
        Text(
            if (isTooMany) stringResource(Res.string.words_too_many, WordTapCatalog.MAX_WORDS) else stringResource(Res.string.words_count, count, WordTapCatalog.MAX_WORDS),
            MemixTheme.type.caption,
            color = if (isTooMany) MemixColors.text else MemixColors.textSecondary,
        )
        if (sheet.places.size > 1) {
            Choice(stringResource(Res.string.captions_in), sheet.places.map { stringResource(it.label) }, sheet.places.indexOf(sheet.place)) { onIntent(VideoEditorIntent.WordsPlace(sheet.places[it])) }
        }
        if (sheet.place != null) {
            Choice(stringResource(Res.string.captions_pace), listOf(stringResource(Res.string.captions_lines), stringResource(Res.string.captions_words)), if (sheet.inLines) 0 else 1) {
                onIntent(VideoEditorIntent.WordsInLines(it == 0))
            }
            Button(stringResource(Res.string.words_tap_instead), { go(VideoEditorIntent::StartWordTap) }, variant = ButtonVariant.Ghost)
        }
        if (sheet.hasTapped) Button(stringResource(Res.string.words_remove), { onIntent(VideoEditorIntent.RemoveTappedWords(field.text.toString())) }, variant = ButtonVariant.Ghost)
    }
    // Outside the part that scrolls, so it is in sight on every phone.
    sheet.problem?.let { Text(stringResource(it.text), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    if (sheet.place == null) {
        Button(stringResource(Res.string.words_start), { go(VideoEditorIntent::StartWordTap) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
    } else {
        Button(stringResource(Res.string.words_place), { go(VideoEditorIntent::PlaceWords) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
    }
}

@Composable
private fun WordsField(field: TextFieldState, focus: FocusRequester) {
    val spoken = stringResource(Res.string.tool_words)
    BasicTextField(
        state = field,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .focusRequester(focus)
            .semantics { contentDescription = spoken },
        // Far more than the words that are used; a whole pasted book would not fit in the screen's saved state.
        inputTransformation = { if (length > MAX_FIELD_CHARACTERS) replace(MAX_FIELD_CHARACTERS, length, "") },
        textStyle = MemixTheme.type.body.copy(color = MemixColors.text),
        cursorBrush = SolidColor(MemixColors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = MIN_FIELD_LINES, maxHeightInLines = MAX_FIELD_LINES),
        decorator = { innerField ->
            Box(Modifier.padding(MemixSpacing.space3), contentAlignment = Alignment.TopStart) {
                if (field.text.isEmpty()) Text(stringResource(Res.string.words_example), MemixTheme.type.body, color = MemixColors.textSecondary)
                innerField()
            }
        },
    )
}

private val WordsProblem.text
    get() = when (this) {
        WordsProblem.FAILED -> Res.string.words_unread
        WordsProblem.NO_VOICE -> Res.string.words_no_voice
        WordsProblem.TOO_MANY -> Res.string.words_more_than_sung
    }

private const val MIN_FIELD_LINES = 3
private const val MAX_FIELD_LINES = 6
private const val MAX_FIELD_CHARACTERS = 4_000
