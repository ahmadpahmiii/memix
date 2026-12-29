package app.memix.feature.videoeditor.copylook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Toggle
import app.memix.core.domain.project.LookPart
import app.memix.feature.videoeditor.CopyLookSheetUi
import app.memix.feature.videoeditor.VideoEditorIntent
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.copy_look_animation
import memix.feature.video_editor.generated.resources.copy_look_animation_detail
import memix.feature.video_editor.generated.resources.copy_look_color_detail
import memix.feature.video_editor.generated.resources.copy_look_frame_detail
import memix.feature.video_editor.generated.resources.copy_look_hint
import memix.feature.video_editor.generated.resources.copy_look_keyed
import memix.feature.video_editor.generated.resources.copy_look_make
import memix.feature.video_editor.generated.resources.tool_copy_look
import memix.feature.video_editor.generated.resources.tool_filters
import memix.feature.video_editor.generated.resources.tool_group_frame
import org.jetbrains.compose.resources.stringResource

/** The Copy look sheet (L-50, spec docs/ux/specs/L-50-copy-look.md): three switches, what the clip has is on, so one tap on the button is enough. */
@Composable
internal fun CopyLookSheet(sheet: CopyLookSheetUi?, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<CopyLookSheetUi>(1) }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    Sheet(visible = sheet != null, onDismiss = { onIntent(VideoEditorIntent.CloseCopyLook) }, title = stringResource(Res.string.tool_copy_look)) {
        if (shown != null) CopyLookContent(shown, onIntent)
    }
}

@Composable
private fun ColumnScope.CopyLookContent(sheet: CopyLookSheetUi, onIntent: (VideoEditorIntent) -> Unit) {
    var parts by remember(sheet) { mutableStateOf(sheet.parts) }
    val switch = @Composable { part: LookPart, label: String, detail: String ->
        Toggle(label, part in parts, { on -> parts = if (on) parts + part else parts - part }, supportingText = detail)
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(stringResource(Res.string.copy_look_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        switch(LookPart.COLOR, stringResource(Res.string.tool_filters), stringResource(Res.string.copy_look_color_detail))
        switch(LookPart.FRAME, stringResource(Res.string.tool_group_frame), stringResource(if (sheet.othersMove) Res.string.copy_look_keyed else Res.string.copy_look_frame_detail))
        switch(LookPart.ANIMATION, stringResource(Res.string.copy_look_animation), stringResource(Res.string.copy_look_animation_detail))
    }
    Button(stringResource(Res.string.copy_look_make), { onIntent(VideoEditorIntent.CopyLook(parts)) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
}
