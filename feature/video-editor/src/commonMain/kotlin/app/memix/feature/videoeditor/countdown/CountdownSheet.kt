package app.memix.feature.videoeditor.countdown

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Sheet
import app.memix.core.model.project.CountdownCatalog
import app.memix.core.model.text.takeGraphemes
import app.memix.core.ui.NameField
import app.memix.feature.videoeditor.CountdownClipUi
import app.memix.feature.videoeditor.CountdownSheetUi
import app.memix.feature.videoeditor.VideoEditorIntent
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.countdown_hint
import memix.feature.video_editor.generated.resources.countdown_make
import memix.feature.video_editor.generated.resources.countdown_name
import memix.feature.video_editor.generated.resources.countdown_name_title
import memix.feature.video_editor.generated.resources.countdown_title
import memix.feature.video_editor.generated.resources.countdown_top
import memix.feature.video_editor.generated.resources.countdown_update
import org.jetbrains.compose.resources.stringResource

/** The Countdown sheet (L-40, spec docs/ux/specs/L-40-countdown.md): a title and a name for each clip, all optional, so one tap on the button is enough. */
@Composable
internal fun CountdownSheet(sheet: CountdownSheetUi?, onIntent: (VideoEditorIntent) -> Unit) {
    // Kept for the sheet's slide-out, once the state is gone.
    val held = remember { arrayOfNulls<CountdownSheetUi>(1) }
    if (sheet != null) held[0] = sheet
    val shown = sheet ?: held[0]
    Sheet(visible = sheet != null, onDismiss = { onIntent(VideoEditorIntent.CloseCountdownSheet) }, title = stringResource(Res.string.countdown_title)) {
        if (shown != null) CountdownContent(shown, onIntent)
    }
}

@Composable
private fun ColumnScope.CountdownContent(sheet: CountdownSheetUi, onIntent: (VideoEditorIntent) -> Unit) {
    val title = rememberTextFieldState(sheet.title ?: stringResource(Res.string.countdown_top, sheet.clips.size))
    val names = sheet.clips.map { clip -> key(clip.clipId) { rememberTextFieldState(clip.name) } }
    Column(
        // The button under it stays in sight above the keyboard.
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        Text(stringResource(Res.string.countdown_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        val titleLabel = stringResource(Res.string.countdown_name_title)
        NameField(title, titleLabel, remember { FocusRequester() }, enabled = true, { it.takeGraphemes(CountdownCatalog.MAX_TITLE) }, hint = titleLabel, imeAction = ImeAction.Next)
        sheet.clips.forEachIndexed { index, clip -> ClipRow(clip, names[index], isLast = index == sheet.clips.lastIndex) }
    }
    Button(
        stringResource(if (sheet.isMade) Res.string.countdown_update else Res.string.countdown_make),
        { onIntent(VideoEditorIntent.MakeCountdown(title.text.toString(), names.map { it.text.toString() })) },
        Modifier.fillMaxWidth(),
        ButtonVariant.Primary,
    )
}

@Composable
private fun ClipRow(clip: CountdownClipUi, name: TextFieldState, isLast: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        // Figures of one width, so the tiles stay in one column.
        Text(clip.number.toString(), MemixTheme.type.title.copy(fontFeatureSettings = "tnum"))
        Box(Modifier.size(MemixSize.touchTarget).clip(MemixShapes.radiusSm).background(MemixColors.surfaceRaised)) {
            // The row's field says which number it is; the picture is for the eyes.
            if (clip.picture != null) Image(clip.picture, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        val label = stringResource(Res.string.countdown_name, clip.number)
        NameField(name, label, remember { FocusRequester() }, enabled = true, { it.takeGraphemes(CountdownCatalog.MAX_NAME) }, hint = label, imeAction = if (isLast) ImeAction.Done else ImeAction.Next)
    }
}
