package app.memix.feature.videoeditor.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Toggle
import app.memix.core.model.project.ChatStoryCatalog
import app.memix.feature.videoeditor.ChatMessageUi
import app.memix.feature.videoeditor.ChatSheetUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlinx.coroutines.flow.drop
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.a11y_chat_message
import memix.feature.video_editor.generated.resources.chat_add
import memix.feature.video_editor.generated.resources.chat_hint
import memix.feature.video_editor.generated.resources.chat_make
import memix.feature.video_editor.generated.resources.chat_mine
import memix.feature.video_editor.generated.resources.chat_pops
import memix.feature.video_editor.generated.resources.chat_swap
import memix.feature.video_editor.generated.resources.chat_theirs
import memix.feature.video_editor.generated.resources.chat_title
import memix.feature.video_editor.generated.resources.chat_update
import org.jetbrains.compose.resources.stringResource

/** The Chat story sheet (L-39, spec docs/ux/specs/L-39-chat-story.md): one field per message, looking like the bubble it becomes. */
@Composable
internal fun ChatSheet(sheet: ChatSheetUi?, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<ChatSheetUi>(1) }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    Sheet(visible = sheet != null, onDismiss = { onIntent(VideoEditorIntent.CloseChatSheet) }, title = stringResource(Res.string.chat_title)) {
        if (shown != null) ChatContent(shown, onIntent)
    }
}

@Composable
private fun ColumnScope.ChatContent(sheet: ChatSheetUi, onIntent: (VideoEditorIntent) -> Unit) {
    Column(
        // The button under it stays in sight above the keyboard.
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        Text(stringResource(Res.string.chat_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        sheet.messages.forEachIndexed { index, message ->
            key(message.id) { MessageRow(message, index + 1, sheet.focusSerial.takeIf { sheet.focusId == message.id }, onIntent) }
        }
        if (sheet.canAdd) Button(stringResource(Res.string.chat_add), { onIntent(VideoEditorIntent.ChatMessageAdded) }, variant = ButtonVariant.Ghost, leadingIcon = MemixIcons.Plus)
        Toggle(stringResource(Res.string.chat_pops), sheet.pops, { onIntent(VideoEditorIntent.ChatPopsChanged(it)) })
    }
    Button(
        stringResource(if (sheet.isMade) Res.string.chat_update else Res.string.chat_make),
        { onIntent(VideoEditorIntent.MakeChat) },
        Modifier.fillMaxWidth(),
        ButtonVariant.Primary,
    )
}

// The bubble on its side of the screen, and on the other side the button that sends it across. [focusSerial] is set on the message to type in.
@Composable
private fun MessageRow(message: ChatMessageUi, position: Int, focusSerial: Long?, onIntent: (VideoEditorIntent) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        val swap = @Composable { IconButton(MemixIcons.Flip, stringResource(Res.string.chat_swap, position), { onIntent(VideoEditorIntent.ChatSideSwapped(message.id)) }) }
        if (message.isMine) swap()
        MessageField(message, position, focusSerial, onIntent)
        if (!message.isMine) swap()
    }
}

@Composable
private fun RowScope.MessageField(message: ChatMessageUi, position: Int, focusSerial: Long?, onIntent: (VideoEditorIntent) -> Unit) {
    val field = remember { TextFieldState(message.text) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val currentOnIntent by rememberUpdatedState(onIntent)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { text ->
            // Enter, or a pasted chat: this field keeps the first line, the others become messages of their own.
            val lines = text.lines()
            if (lines.size > 1) field.edit { replace(0, length, lines.first()) }
            currentOnIntent(VideoEditorIntent.ChatTyped(message.id, lines))
        }
    }
    LaunchedEffect(focusSerial) {
        if (focusSerial == null) return@LaunchedEffect
        focus.requestFocus()
        keyboard?.show()
    }
    val style = if (message.isMine) ChatStoryCatalog.mine else ChatStoryCatalog.theirs
    val ink = Color(style.color.argb.toInt())
    val label = stringResource(if (message.isMine) Res.string.chat_mine else Res.string.chat_theirs)
    val spoken = stringResource(Res.string.a11y_chat_message, position, label)
    BasicTextField(
        state = field,
        modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusLg)
            .background(Color((style.box?.color ?: style.color).argb.toInt()))
            .focusRequester(focus)
            .semantics { contentDescription = spoken },
        textStyle = MemixTheme.type.body.copy(color = ink),
        cursorBrush = SolidColor(ink),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = MAX_FIELD_LINES),
        decorator = { innerField ->
            Box(Modifier.padding(MemixSpacing.space3), contentAlignment = Alignment.CenterStart) {
                if (field.text.isEmpty()) Text(label, MemixTheme.type.body, color = MemixColors.surfaceRaised)
                innerField()
            }
        },
    )
}

private const val MAX_FIELD_LINES = 3
