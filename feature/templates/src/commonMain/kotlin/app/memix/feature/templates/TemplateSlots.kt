package app.memix.feature.templates

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.domain.template.SlotNote
import app.memix.core.model.template.SlotMedia
import app.memix.core.model.template.TemplateCatalog
import app.memix.core.model.text.graphemeCount
import app.memix.core.model.text.takeGraphemes
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.soundLengthText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import memix.core.ui.generated.resources.text_entry_count
import memix.core.ui.generated.resources.Res as UiRes
import memix.feature.templates.generated.resources.Res
import memix.feature.templates.generated.resources.a11y_slot_empty
import memix.feature.templates.generated.resources.a11y_slot_filled
import memix.feature.templates.generated.resources.a11y_template_caption_field
import memix.feature.templates.generated.resources.a11y_template_slot
import memix.feature.templates.generated.resources.templates_slot_change
import memix.feature.templates.generated.resources.templates_slot_failed
import memix.feature.templates.generated.resources.templates_slot_kind_any
import memix.feature.templates.generated.resources.templates_slot_kind_photo
import memix.feature.templates.generated.resources.templates_slot_kind_video
import memix.feature.templates.generated.resources.templates_slot_long
import memix.feature.templates.generated.resources.templates_slot_meta
import memix.feature.templates.generated.resources.templates_slot_short
import memix.feature.templates.generated.resources.templates_slots_clips
import memix.feature.templates.generated.resources.templates_slots_photo
import memix.feature.templates.generated.resources.templates_slots_text
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

private const val MICROS_PER_MILLI = 1_000L

/** The rows of "Your clips" or "Your photo" under the facts; [requesters] let Open in editor bring the first empty row into view. */
@Composable
internal fun MediaSlotArea(
    slots: TemplateSlotsUi,
    requesters: Map<String, BringIntoViewRequester>,
    onPick: (slotId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (slots.media.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        SlotHeading(stringResource(if (slots.photoOnly) Res.string.templates_slots_photo else Res.string.templates_slots_clips))
        slots.media.forEachIndexed { index, slot ->
            MediaSlotRow(slot, index, slots.media.size, { onPick(slot.id) }, Modifier.bringIntoViewRequester(requesters.getValue(slot.id)))
        }
    }
}

/** The fields of "Your text". */
@Composable
internal fun CaptionSlotArea(slots: TemplateSlotsUi, onCaption: (slotId: String, text: String) -> Unit, modifier: Modifier = Modifier) {
    if (slots.captions.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        SlotHeading(stringResource(Res.string.templates_slots_text))
        slots.captions.forEachIndexed { index, slot ->
            CaptionField(slot, isLast = index == slots.captions.lastIndex, onChanged = { onCaption(slot.id, it) })
        }
    }
}

@Composable
private fun SlotHeading(text: String) {
    Text(text, MemixTheme.type.label, Modifier.semantics { heading() }, color = MemixColors.textSecondary)
}

/**
 * One clip slot (spec P4-05 → The slot area): the whole row is the target. Empty shows `create`; filled shows the clip's first frame, its
 * length for a video, and "Tap to change". A quiet note under the row says when the clip is shorter or longer than the slot, or the pick failed.
 */
@Composable
private fun MediaSlotRow(slot: MediaSlotUi, index: Int, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val language = appLanguageCode()
    val label = slot.label.inLanguage(language)
    val filledOrEmpty = stringResource(if (slot.filled) Res.string.a11y_slot_filled else Res.string.a11y_slot_empty)
    // A picked video's length is part of what TalkBack says, since the badge on the picture is hidden from it.
    val state = slot.clipDurationUs?.let { "$filledOrEmpty, ${soundLengthText(it)}" } ?: filledOrEmpty
    val spoken = stringResource(Res.string.a11y_template_slot, label, index + 1, count, state)
    val interactionSource = remember { MutableInteractionSource() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1)) {
        Row(
            Modifier
                .fillMaxWidth()
                .focusRing(interactionSource, MemixShapes.radiusLg)
                .clip(MemixShapes.radiusLg)
                .background(MemixColors.surface)
                .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
                .clearAndSetSemantics { contentDescription = spoken }
                .defaultMinSize(minHeight = MemixSize.packRowHeight)
                .padding(MemixSpacing.space3),
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SlotThumb(slot)
            Column(Modifier.weight(1f)) {
                Text(label, MemixTheme.type.bodyStrong, maxLines = 2)
                Text(secondLine(slot), MemixTheme.type.label, color = MemixColors.textSecondary, maxLines = 2)
            }
            Icon(MemixIcons.ChevronRight, contentDescription = null, tint = MemixColors.textSecondary)
        }
        slotNoteText(slot)?.let { Text(it, MemixTheme.type.label, Modifier.padding(horizontal = MemixSpacing.space1), color = MemixColors.textSecondary) }
    }
}

@Composable
private fun secondLine(slot: MediaSlotUi): String {
    if (slot.filled) return stringResource(Res.string.templates_slot_change)
    val kind = stringResource(
        when (slot.accepts) {
            SlotMedia.VIDEO -> Res.string.templates_slot_kind_video
            SlotMedia.PHOTO -> Res.string.templates_slot_kind_photo
            SlotMedia.ANY -> Res.string.templates_slot_kind_any
        },
    )
    val length = slot.lengthMs?.let { soundLengthText(it * MICROS_PER_MILLI) } ?: return kind
    return stringResource(Res.string.templates_slot_meta, kind, length)
}

@Composable
private fun slotNoteText(slot: MediaSlotUi): String? = when {
    slot.pickFailed -> stringResource(Res.string.templates_slot_failed)
    slot.note == SlotNote.SHORTER -> stringResource(Res.string.templates_slot_short)
    slot.note == SlotNote.LONGER -> stringResource(Res.string.templates_slot_long, soundLengthText((slot.noteLengthMs ?: 0L) * MICROS_PER_MILLI))
    else -> null
}

@Composable
private fun SlotThumb(slot: MediaSlotUi) {
    Box(Modifier.size(MemixSize.listThumbSize).clip(MemixShapes.radiusSm).background(MemixColors.surfaceRaised), contentAlignment = Alignment.Center) {
        val picture = slot.thumbnail?.let { thumbnail ->
            // Decoded off the main thread, once per file.
            val bitmap by produceState<ImageBitmap?>(null, thumbnail.key) { value = withContext(Dispatchers.Default) { thumbnail.bytes.decodeToImageBitmap() } }
            bitmap
        }
        if (picture != null) {
            Image(picture, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (!slot.filled) {
            Icon(MemixIcons.Create, contentDescription = null, tint = MemixColors.textSecondary)
        }
        slot.clipDurationUs?.let { duration ->
            // A badge on a fixed-size picture: it keeps its size at large font settings, where it would not fit (the row's own text scales).
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                Text(
                    soundLengthText(duration),
                    MemixTheme.type.timecode,
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(MemixSpacing.space1)
                        .clip(MemixShapes.radiusSm)
                        .background(MemixColors.scrim)
                        .padding(horizontal = MemixSpacing.space1),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * One caption slot: its label over a field that starts empty with the template's sample words as the placeholder; a slot left empty adds no
 * caption. The field keeps the typed text itself and reports it to the ViewModel only to be remembered for the visit, so a keystroke recomposes
 * nothing else. From [TemplateCatalog.CAPTION_COUNTER_FROM] characters a counter shows under it.
 */
@Composable
private fun CaptionField(slot: CaptionSlotUi, isLast: Boolean, onChanged: (String) -> Unit) {
    val language = appLanguageCode()
    val label = slot.label.inLanguage(language)
    val field = rememberTextFieldState(slot.initialText)
    val currentOnChanged by rememberUpdatedState(onChanged)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.distinctUntilChanged().collect { currentOnChanged(it) } }
    val count by remember(field) { derivedStateOf { field.text.toString().graphemeCount() } }
    val spoken = stringResource(Res.string.a11y_template_caption_field, label, count, slot.maxLength)
    val limit = remember(slot.maxLength) {
        InputTransformation {
            val text = asCharSequence().toString()
            val limited = text.takeGraphemes(slot.maxLength)
            if (limited != text) replace(0, length, limited)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1)) {
        Text(label, MemixTheme.type.label, color = MemixColors.textSecondary)
        BasicTextField(
            state = field,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MemixSize.touchTarget)
                .clip(MemixShapes.radiusMd)
                .background(MemixColors.surfaceRaised)
                .semantics { contentDescription = spoken },
            inputTransformation = limit,
            textStyle = MemixTheme.type.body.copy(color = MemixColors.text),
            cursorBrush = SolidColor(MemixColors.text),
            keyboardOptions = KeyboardOptions(
                capitalization = if (slot.allCaps) KeyboardCapitalization.Characters else KeyboardCapitalization.Sentences,
                imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
            ),
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = MAX_FIELD_LINES),
            decorator = { inner ->
                Box(Modifier.padding(MemixSpacing.space3), contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) Text(slot.sample.inLanguage(language), MemixTheme.type.body, color = MemixColors.textMuted)
                    inner()
                }
            },
        )
        if (count >= TemplateCatalog.CAPTION_COUNTER_FROM) {
            Text(
                stringResource(UiRes.string.text_entry_count, count, slot.maxLength),
                MemixTheme.type.caption,
                Modifier.fillMaxWidth(),
                color = MemixColors.textMuted,
                textAlign = TextAlign.End,
            )
        }
    }
}

private const val MAX_FIELD_LINES = 3
