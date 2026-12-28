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
import androidx.compose.ui.semantics.contentDescription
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
import app.memix.feature.videoeditor.WordsSheetUi
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.words_count
import memix.feature.video_editor.generated.resources.words_example
import memix.feature.video_editor.generated.resources.words_hint
import memix.feature.video_editor.generated.resources.words_remove
import memix.feature.video_editor.generated.resources.words_start
import memix.feature.video_editor.generated.resources.words_title
import memix.feature.video_editor.generated.resources.words_too_many
import org.jetbrains.compose.resources.stringResource

/** The Tap the words sheet (L-41, spec docs/ux/specs/L-41-tap-the-words.md): one field for the words; the tapping itself is on [WordTapBar]. */
@Composable
internal fun WordsSheet(sheet: WordsSheetUi?, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<WordsSheetUi>(1) }
    val field = rememberTextFieldState()
    LaunchedEffect(sheet != null) { if (sheet != null && field.text.toString() != sheet.text) field.edit { replace(0, length, sheet.text) } }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    Sheet(visible = sheet != null, onDismiss = { onIntent(VideoEditorIntent.CloseWordsSheet(field.text.toString())) }, title = stringResource(Res.string.words_title)) {
        if (shown != null) WordsContent(shown, field, onIntent)
    }
}

@Composable
private fun ColumnScope.WordsContent(sheet: WordsSheetUi, field: TextFieldState, onIntent: (VideoEditorIntent) -> Unit) {
    val count by remember { derivedStateOf { WordTapCatalog.wordsOf(field.text.toString()).size } }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(
        // The button under it stays in sight above the keyboard.
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        Text(stringResource(Res.string.words_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        WordsField(field, focus)
        val isTooMany = count > WordTapCatalog.MAX_WORDS
        Text(
            if (isTooMany) stringResource(Res.string.words_too_many, WordTapCatalog.MAX_WORDS) else stringResource(Res.string.words_count, count, WordTapCatalog.MAX_WORDS),
            MemixTheme.type.caption,
            color = if (isTooMany) MemixColors.text else MemixColors.textSecondary,
        )
        if (sheet.hasTapped) Button(stringResource(Res.string.words_remove), { onIntent(VideoEditorIntent.RemoveTappedWords(field.text.toString())) }, variant = ButtonVariant.Ghost)
    }
    Button(
        stringResource(Res.string.words_start),
        {
            if (count > 0) return@Button onIntent(VideoEditorIntent.StartWordTap(field.text.toString()))
            // Nothing typed yet: the field asks for it.
            focus.requestFocus()
            keyboard?.show()
        },
        Modifier.fillMaxWidth(),
        ButtonVariant.Primary,
    )
}

@Composable
private fun WordsField(field: TextFieldState, focus: FocusRequester) {
    val spoken = stringResource(Res.string.words_title)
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

private const val MIN_FIELD_LINES = 3
private const val MAX_FIELD_LINES = 6
private const val MAX_FIELD_CHARACTERS = 4_000
