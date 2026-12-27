package app.memix.feature.sounds

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.captionFontFamily
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Toggle
import app.memix.core.designsystem.focusRing
import app.memix.core.domain.community.COMMUNITY_PICTURE_PX
import app.memix.core.domain.community.MAX_COMMUNITY_SOUND_DURATION_US
import app.memix.core.domain.community.SharedPicture
import app.memix.core.domain.community.limitCommunityTitle
import app.memix.core.ui.appLanguageCode
import memix.feature.sounds.generated.resources.Res
import memix.feature.sounds.generated.resources.mysound_rename_empty
import memix.feature.sounds.generated.resources.mysound_rename_label
import memix.feature.sounds.generated.resources.sound_report_offline
import memix.feature.sounds.generated.resources.sound_report_sending
import memix.feature.sounds.generated.resources.sound_share_agree
import memix.feature.sounds.generated.resources.sound_share_agree_body
import memix.feature.sounds.generated.resources.sound_share_failed
import memix.feature.sounds.generated.resources.sound_share_limit
import memix.feature.sounds.generated.resources.sound_share_needs_agree
import memix.feature.sounds.generated.resources.sound_share_note
import memix.feature.sounds.generated.resources.sound_share_photo_failed
import memix.feature.sounds.generated.resources.sound_share_picture
import memix.feature.sounds.generated.resources.sound_share_picture_drawing_a11y
import memix.feature.sounds.generated.resources.sound_share_picture_photo_a11y
import memix.feature.sounds.generated.resources.sound_share_picture_pick_a11y
import memix.feature.sounds.generated.resources.sound_share_picture_title_a11y
import memix.feature.sounds.generated.resources.sound_share_send
import memix.feature.sounds.generated.resources.sound_share_too_long
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Share pane of a My sound (spec L-22): its name, a picture, the promise that the person may share it, and Send. The picture is made
 * from the name unless they pick a photo or one of Memix's drawings; what the tile shows is what is sent. [form] is the ViewModel's; [player] is the
 * details' player row, to hear the sound before it goes to everyone.
 */
@Composable
internal fun ColumnScope.SharePane(details: SoundDetailsUi, form: SoundShareUi, onPickPhoto: () -> Unit, onIntent: (SoundsIntent) -> Unit, player: @Composable ColumnScope.() -> Unit) {
    if (details.durationUs > MAX_COMMUNITY_SOUND_DURATION_US) {
        player()
        val seconds = (MAX_COMMUNITY_SOUND_DURATION_US / MICROS_PER_SECOND).toInt()
        Text(stringResource(Res.string.sound_share_too_long, seconds, details.length), MemixTheme.type.body)
        return
    }
    val language = appLanguageCode()
    val field = rememberTextFieldState(details.title.inLanguage(language))
    val nameFocus = remember { FocusRequester() }
    val sendFocus = remember { FocusRequester() }
    val consentLine = remember { BringIntoViewRequester() }
    // A message names the control to act on, and the focus goes there.
    LaunchedEffect(form.messageCount) {
        when (form.message) {
            SoundShareMessage.NEEDS_NAME -> nameFocus.requestFocus()
            SoundShareMessage.OFFLINE, SoundShareMessage.LIMIT, SoundShareMessage.FAILED -> sendFocus.requestFocus()
            // At a large font the switch can be out of sight, and Send would seem to do nothing.
            SoundShareMessage.NEEDS_CONSENT -> {
                withFrameNanos {} // the line has a place from the next frame on
                consentLine.bringIntoView()
            }
            SoundShareMessage.PHOTO_FAILED, null -> Unit
        }
    }
    val name = field.text.toString()
    val measurer = rememberTextMeasurer(cacheSize = 0)
    // Anton has no Devanagari, and a name can be Hindi whatever the app's language is.
    val style = if (name.any { it in '\u0900'..'\u097F' }) MemixTheme.type.display.copy(fontFamily = captionFontFamily("teko"), fontWeight = FontWeight.Bold) else MemixTheme.type.display
    val nameArt = remember(name, details.id, style) { nameArt(name.trim(), details.id, measurer, style) }
    val drawings = starterDrawings.map { painterResource(it) }
    val send = {
        val art = when (form.picture) {
            SharedPicture.TITLE -> nameArt
            SharedPicture.PHOTO -> form.photo ?: nameArt
            SharedPicture.DRAWING -> square { with(drawings[form.drawing]) { draw(size) } }
        }
        onIntent(SoundsIntent.SendShare(name, art, language))
    }
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4),
    ) {
        player()
        Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            Text(stringResource(Res.string.mysound_rename_label), MemixTheme.type.label, color = MemixColors.textSecondary)
            NameField(field, nameFocus, onDone = null, limit = CommunityNameLimit, enabled = !form.sending)
            if (form.message == SoundShareMessage.NEEDS_NAME && name.isBlank()) StatusLine(Res.string.mysound_rename_empty)
        }
        Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            Text(stringResource(Res.string.sound_share_picture), MemixTheme.type.label, color = MemixColors.textSecondary)
            Pictures(nameArt, drawings, form, onPickPhoto, onIntent)
            if (form.message == SoundShareMessage.PHOTO_FAILED) StatusLine(Res.string.sound_share_photo_failed)
        }
        Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            Toggle(stringResource(Res.string.sound_share_agree), form.agreed, { onIntent(SoundsIntent.ShareAgreed(it)) }, supportingText = stringResource(Res.string.sound_share_agree_body))
            if (form.message == SoundShareMessage.NEEDS_CONSENT) StatusLine(Res.string.sound_share_needs_agree, Modifier.bringIntoViewRequester(consentLine))
        }
        Text(stringResource(Res.string.sound_share_note), MemixTheme.type.label, color = MemixColors.textSecondary)
    }
    when (form.message) {
        SoundShareMessage.OFFLINE -> StatusLine(Res.string.sound_report_offline)
        SoundShareMessage.LIMIT -> StatusLine(Res.string.sound_share_limit)
        SoundShareMessage.FAILED -> StatusLine(Res.string.sound_share_failed)
        else -> Unit
    }
    Button(
        stringResource(if (form.sending) Res.string.sound_report_sending else Res.string.sound_share_send),
        send,
        Modifier.fillMaxWidth().focusRequester(sendFocus).semantics { liveRegion = LiveRegionMode.Polite },
        variant = ButtonVariant.Primary,
        busy = form.sending,
    )
}

/** The picture choices in one row: made from the name, the person's photo, then Memix's drawings. */
@Composable
private fun Pictures(nameArt: ImageBitmap, drawings: List<Painter>, form: SoundShareUi, onPickPhoto: () -> Unit, onIntent: (SoundsIntent) -> Unit) {
    val enabled = !form.sending
    fun choose(picture: SharedPicture, drawing: Int = 0) = onIntent(SoundsIntent.SharePictureChosen(picture, drawing))
    // To the sheet's edges, so a tile cut by the screen says there are more.
    Row(Modifier.fullBleed(SHEET_SIDE_PADDING).horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = SHEET_SIDE_PADDING), Arrangement.spacedBy(MemixSpacing.space2)) {
        PictureTile(stringResource(Res.string.sound_share_picture_title_a11y), BitmapPainter(nameArt), form.picture == SharedPicture.TITLE, enabled) { choose(SharedPicture.TITLE) }
        val photo = form.photo
        val photoChosen = form.picture == SharedPicture.PHOTO
        PictureTile(
            stringResource(if (photo == null) Res.string.sound_share_picture_pick_a11y else Res.string.sound_share_picture_photo_a11y),
            photo?.let(::BitmapPainter),
            photoChosen,
            enabled,
            // The chosen photo's own tile opens the picker again, to change it.
            onClick = { if (photo == null || photoChosen) onPickPhoto() else choose(SharedPicture.PHOTO) },
        )
        drawings.forEachIndexed { index, drawing ->
            val chosen = form.picture == SharedPicture.DRAWING && form.drawing == index
            PictureTile(stringResource(Res.string.sound_share_picture_drawing_a11y, index + 1, drawings.size), drawing, chosen, enabled) { choose(SharedPicture.DRAWING, index) }
        }
    }
}

/** One picture, a white ring when it is the chosen one; no [picture] yet shows a photo icon. */
@Composable
private fun PictureTile(name: String, picture: Painter?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        Modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .size(MemixSize.filterTileSize)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .then(if (selected) Modifier.border(MemixStroke.strokeSelection, MemixColors.selection, MemixShapes.radiusMd) else Modifier)
            .selectable(selected, interactionSource, indication = null, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (picture == null) Icon(MemixIcons.Photo, contentDescription = null, tint = MemixColors.text) else Image(picture, contentDescription = null, Modifier.fillMaxSize())
    }
}

// ---- The picture made from the name ----

/** [name] in the display face on one of the track colors, chosen by the sound so it stays the same while they type. */
private fun nameArt(name: String, soundId: String, measurer: TextMeasurer, style: TextStyle): ImageBitmap {
    val color = NameArtColors[soundId.hashCode().mod(NameArtColors.size)]
    val text = fitted(name.uppercase(), measurer, style.copy(color = MemixColors.onPrimary, textAlign = TextAlign.Center, lineHeight = 1.1.em))
    return square {
        drawRect(color)
        drawText(text, topLeft = Offset((size.width - text.size.width) / 2, NAME_ART_TOP + (NAME_ART_HEIGHT - text.size.height) / 2f))
    }
}

/** The largest text that fits the box with no word broken; a name too long for the smallest size ends in "…". Pixels, so it looks the same on every phone. */
private fun fitted(text: String, measurer: TextMeasurer, style: TextStyle): TextLayoutResult {
    var size = NAME_ART_LARGEST
    while (true) {
        val layout = measurer.measure(text, style.copy(fontSize = size.sp), TextOverflow.Ellipsis, constraints = Constraints(minWidth = NAME_ART_WIDTH, maxWidth = NAME_ART_WIDTH, maxHeight = NAME_ART_HEIGHT), density = Density(1f))
        if (size <= NAME_ART_SMALLEST) return layout
        if (!layout.hasVisualOverflow && layout.multiParagraph.minIntrinsicWidth <= NAME_ART_WIDTH) return layout
        size -= NAME_ART_STEP
    }
}

private fun square(draw: DrawScope.() -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(COMMUNITY_PICTURE_PX, COMMUNITY_PICTURE_PX)
    val side = COMMUNITY_PICTURE_PX.toFloat()
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(side, side), draw)
    return bitmap
}

// Not the meme-sound blue: the badge of a playing sound is that color and would disappear on it.
private val NameArtColors = listOf(MemixColors.trackText, MemixColors.trackSticker, MemixColors.trackAudio, MemixColors.trackEffect)

// On a 192 px picture shown 48 dp wide, so 4 px are 1 dp: the smallest letters are 9 dp. The lists put the play badge on the bottom end corner,
// from 96 px down, so the text stays above it: two lines at most.
private const val NAME_ART_TOP = 12 // room for the marks above Hindi letters
private const val NAME_ART_WIDTH = 168
private const val NAME_ART_HEIGHT = 88
private const val NAME_ART_LARGEST = 72
private const val NAME_ART_SMALLEST = 36
private const val NAME_ART_STEP = 4
private const val MICROS_PER_SECOND = 1_000_000L

// At most what the server takes, on one line.
private val CommunityNameLimit = InputTransformation {
    val text = asCharSequence().toString()
    val limited = limitCommunityTitle(text.replace('\n', ' ').replace('\r', ' '))
    if (limited != text) replace(0, length, limited)
}
