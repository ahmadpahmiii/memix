package app.memix.feature.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.focusRing
import app.memix.core.domain.camera.Teleprompter
import app.memix.core.domain.camera.TeleprompterSize
import app.memix.core.ui.soundLengthText
import kotlin.math.roundToInt
import memix.core.ui.generated.resources.panel_done
import memix.feature.camera.generated.resources.Res
import memix.feature.camera.generated.resources.words_example
import memix.feature.camera.generated.resources.words_go_on
import memix.feature.camera.generated.resources.words_hint
import memix.feature.camera.generated.resources.words_length
import memix.feature.camera.generated.resources.words_pause
import memix.feature.camera.generated.resources.words_size
import memix.feature.camera.generated.resources.words_size_large
import memix.feature.camera.generated.resources.words_size_medium
import memix.feature.camera.generated.resources.words_size_small
import memix.feature.camera.generated.resources.words_speed
import memix.feature.camera.generated.resources.words_speed_value
import memix.feature.camera.generated.resources.words_title
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/**
 * The words next to the lens. They start with the clip and pass the second line from the top, where the reader looks, at the chosen speed. A tap pauses them and
 * a finger moves them; before the clip they can be read through by hand.
 */
@Composable
internal fun TeleprompterView(teleprompter: Teleprompter, isRecording: Boolean, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    var paused by remember(isRecording) { mutableStateOf(false) }
    LaunchedEffect(isRecording) { if (isRecording) scroll.scrollTo(0) }
    // The distance is the height of the text, known once it is laid out, and it takes as long as reading it.
    val currentDuration by rememberUpdatedState(teleprompter.durationUs)
    if (isRecording && !paused) LaunchedEffect(Unit) { scroll.rollBy { scroll.maxValue * MICROS_PER_NANO / currentDuration } }
    val style = styleOf(teleprompter.size)
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    // Fewer lines when the phone's font is large: the record button stays on the screen.
    val lines = (LocalWindowInfo.current.containerDpSize.height * MAX_HEIGHT_SHARE / line).toInt().coerceIn(MIN_LINES, VISIBLE_LINES)
    val interactions = remember { MutableInteractionSource() }
    val action = stringResource(if (paused) Res.string.words_go_on else Res.string.words_pause)
    Box(
        modifier
            .focusRing(interactions, MemixShapes.radiusMd)
            .fillMaxWidth()
            .height(line * lines)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.scrim)
            .clickable(interactions, indication = null, enabled = isRecording, onClickLabel = action, role = Role.Button) { paused = !paused },
    ) {
        Text(
            teleprompter.words,
            style,
            Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                // One line above the first and the rest of the box under the last: both reach the reading line.
                .padding(PaddingValues(MemixSpacing.space3, line, MemixSpacing.space3, line * (lines - 1))),
        )
        if (paused) Icon(MemixIcons.Pause, contentDescription = null, tint = MemixColors.primary, modifier = Modifier.align(Alignment.BottomEnd).padding(MemixSpacing.space2))
    }
}

// Moves on with the frames while no finger holds it. [pixelsPerNano] is asked each frame, so a change of speed or size counts at once.
private suspend fun ScrollableState.rollBy(pixelsPerNano: () -> Double) {
    var last = withFrameNanos { it }
    while (true) {
        val now = withFrameNanos { it }
        if (!isScrollInProgress) dispatchRawDelta(((now - last) * pixelsPerNano()).toFloat())
        last = now
    }
}

@Composable
private fun styleOf(size: TeleprompterSize): TextStyle {
    val large = MemixTheme.type.titleL
    return when (size) {
        TeleprompterSize.SMALL -> MemixTheme.type.title
        TeleprompterSize.MEDIUM -> large
        TeleprompterSize.LARGE -> large.copy(fontSize = large.fontSize * LARGE_SCALE, lineHeight = large.lineHeight * LARGE_SCALE)
    }
}

/** The words, their speed and their size. Every change counts at once and is kept when the sheet closes. */
@Composable
internal fun WordsSheet(visible: Boolean, teleprompter: Teleprompter, onIntent: (CameraIntent) -> Unit) {
    Sheet(visible, { onIntent(CameraIntent.CloseWords) }, stringResource(Res.string.words_title)) { WordsContent(teleprompter, onIntent) }
}

@Composable
private fun ColumnScope.WordsContent(teleprompter: Teleprompter, onIntent: (CameraIntent) -> Unit) {
    val field = rememberTextFieldState(teleprompter.words)
    val current by rememberUpdatedState(teleprompter)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { words -> if (words != current.words) onIntent(CameraIntent.ChangeTeleprompter(current.copy(words = words))) }
    }
    Column(
        // The button under it stays in sight above the keyboard.
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        Text(stringResource(Res.string.words_hint), MemixTheme.type.caption, color = MemixColors.textSecondary)
        WordsField(field)
        if (teleprompter.words.isNotBlank()) {
            Text(stringResource(Res.string.words_length, soundLengthText(teleprompter.durationUs)), MemixTheme.type.caption, color = MemixColors.textSecondary)
        }
        Slider(
            stringResource(Res.string.words_speed),
            teleprompter.wordsPerMinute.toFloat(),
            { onIntent(CameraIntent.ChangeTeleprompter(current.copy(wordsPerMinute = (it / SPEED_STEP).roundToInt() * SPEED_STEP))) },
            stringResource(Res.string.words_speed_value, teleprompter.wordsPerMinute),
            valueRange = Teleprompter.SPEEDS.first.toFloat()..Teleprompter.SPEEDS.last.toFloat(),
            defaultValue = Teleprompter.DEFAULT_SPEED.toFloat(),
            step = SPEED_STEP.toFloat(),
        )
        Text(stringResource(Res.string.words_size), MemixTheme.type.label, Modifier.semantics { heading() })
        val sizes = TeleprompterSize.entries.map { Segment(it.label()) }
        SegmentedChoice(sizes, teleprompter.size.ordinal, { onIntent(CameraIntent.ChangeTeleprompter(current.copy(size = TeleprompterSize.entries[it]))) }, stringResource(Res.string.words_size), Modifier.fillMaxWidth())
    }
    Button(stringResource(UiRes.string.panel_done), { onIntent(CameraIntent.CloseWords) }, Modifier.fillMaxWidth(), ButtonVariant.Primary)
}

@Composable
private fun TeleprompterSize.label(): String = stringResource(
    when (this) {
        TeleprompterSize.SMALL -> Res.string.words_size_small
        TeleprompterSize.MEDIUM -> Res.string.words_size_medium
        TeleprompterSize.LARGE -> Res.string.words_size_large
    },
)

@Composable
private fun WordsField(field: TextFieldState) {
    val spoken = stringResource(Res.string.words_title)
    BasicTextField(
        state = field,
        modifier = Modifier.fillMaxWidth().clip(MemixShapes.radiusMd).background(MemixColors.surfaceRaised).semantics { contentDescription = spoken },
        inputTransformation = { if (length > Teleprompter.MAX_CHARACTERS) replace(Teleprompter.MAX_CHARACTERS, length, "") },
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

private const val VISIBLE_LINES = 5
private const val MIN_LINES = 2
private const val MAX_HEIGHT_SHARE = 0.3f
private const val LARGE_SCALE = 1.4f
private const val MICROS_PER_NANO = 1e-3
private const val SPEED_STEP = 10
private const val MIN_FIELD_LINES = 4
private const val MAX_FIELD_LINES = 8
