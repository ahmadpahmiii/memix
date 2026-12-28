package app.memix.feature.stickers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Toggle
import app.memix.core.domain.community.MAX_COMMUNITY_STICKER_BYTES
import app.memix.core.domain.community.limitCommunityTitle
import app.memix.core.ui.NameField
import app.memix.core.ui.appLanguageCode
import memix.feature.stickers.generated.resources.Res
import memix.feature.stickers.generated.resources.stickers_import_unreadable
import memix.feature.stickers.generated.resources.stickers_share_agree
import memix.feature.stickers.generated.resources.stickers_share_agree_body
import memix.feature.stickers.generated.resources.stickers_share_failed
import memix.feature.stickers.generated.resources.stickers_share_limit
import memix.feature.stickers.generated.resources.stickers_share_name
import memix.feature.stickers.generated.resources.stickers_share_name_hint
import memix.feature.stickers.generated.resources.stickers_share_needs_agree
import memix.feature.stickers.generated.resources.stickers_share_needs_name
import memix.feature.stickers.generated.resources.stickers_share_note
import memix.feature.stickers.generated.resources.stickers_share_offline
import memix.feature.stickers.generated.resources.stickers_share_send
import memix.feature.stickers.generated.resources.stickers_share_sending
import memix.feature.stickers.generated.resources.stickers_share_too_big
import org.jetbrains.compose.resources.stringResource

/** The share form (L-33): the [picture] that would be sent, its name, the promise that the person may share it, and Send. */
@Composable
internal fun ColumnScope.StickerSharePane(form: StickerShareUi, onAction: (StickerSheetAction) -> Unit, picture: @Composable () -> Unit) {
    val field = rememberTextFieldState()
    val nameFocus = remember { FocusRequester() }
    val consentLine = remember { BringIntoViewRequester() }
    val canSend = form.status == StickerShareStatus.MAKING || form.status == StickerShareStatus.READY
    // A message names the control to act on; at a large font it can be out of sight, and Send would seem to do nothing.
    LaunchedEffect(form.messageCount) {
        when (form.message) {
            StickerShareMessage.NEEDS_NAME -> nameFocus.requestFocus()
            StickerShareMessage.NEEDS_CONSENT -> {
                withFrameNanos {} // the line has a place from the next frame on
                consentLine.bringIntoView()
            }
            else -> Unit
        }
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
        Box(Modifier.fillMaxWidth().clip(MemixShapes.radiusMd).background(MemixColors.surfaceRaised).padding(MemixSpacing.space2), contentAlignment = Alignment.Center) { picture() }
        when (form.status) {
            StickerShareStatus.TOO_BIG -> StatusLine(stringResource(Res.string.stickers_share_too_big, MAX_COMMUNITY_STICKER_BYTES / BYTES_PER_MB))
            StickerShareStatus.UNREADABLE -> StatusLine(stringResource(Res.string.stickers_import_unreadable))
            StickerShareStatus.MAKING, StickerShareStatus.READY -> {
                Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
                    Text(stringResource(Res.string.stickers_share_name), MemixTheme.type.label, color = MemixColors.textSecondary)
                    NameField(field, stringResource(Res.string.stickers_share_name), nameFocus, enabled = !form.sending, ::limitCommunityTitle)
                    if (form.message == StickerShareMessage.NEEDS_NAME && field.text.isBlank()) {
                        StatusLine(stringResource(Res.string.stickers_share_needs_name))
                    } else {
                        Text(stringResource(Res.string.stickers_share_name_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
                    Toggle(stringResource(Res.string.stickers_share_agree), form.agreed, { onAction(StickerSheetAction.ShareAgreed(it)) }, supportingText = stringResource(Res.string.stickers_share_agree_body))
                    if (form.message == StickerShareMessage.NEEDS_CONSENT) StatusLine(stringResource(Res.string.stickers_share_needs_agree), Modifier.bringIntoViewRequester(consentLine))
                }
                Text(stringResource(Res.string.stickers_share_note), MemixTheme.type.label, color = MemixColors.textSecondary)
            }
        }
    }
    when (form.message) {
        StickerShareMessage.OFFLINE -> StatusLine(stringResource(Res.string.stickers_share_offline))
        StickerShareMessage.LIMIT -> StatusLine(stringResource(Res.string.stickers_share_limit))
        StickerShareMessage.FAILED -> StatusLine(stringResource(Res.string.stickers_share_failed))
        else -> Unit
    }
    if (canSend) {
        val language = appLanguageCode()
        Button(
            stringResource(if (form.sending) Res.string.stickers_share_sending else Res.string.stickers_share_send),
            { onAction(StickerSheetAction.SendShare(field.text.toString(), language)) },
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            variant = ButtonVariant.Primary,
            busy = form.sending,
        )
    }
}

@Composable
private fun StatusLine(message: String, modifier: Modifier = Modifier) =
    Text(message, MemixTheme.type.body, modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })

private const val BYTES_PER_MB = 1_000_000
