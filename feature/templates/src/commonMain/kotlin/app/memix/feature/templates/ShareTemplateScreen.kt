package app.memix.feature.templates

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Toggle
import app.memix.core.domain.community.limitCommunityTitle
import app.memix.core.model.template.TemplateSide
import app.memix.core.ui.EmptyState
import app.memix.core.ui.appLanguageCode
import memix.feature.templates.generated.resources.Res
import memix.feature.templates.generated.resources.templates_retry
import memix.feature.templates.generated.resources.templates_share_agree
import memix.feature.templates.generated.resources.templates_share_agree_body
import memix.feature.templates.generated.resources.templates_share_body_photo
import memix.feature.templates.generated.resources.templates_share_body_video
import memix.feature.templates.generated.resources.templates_share_done
import memix.feature.templates.generated.resources.templates_share_error_body
import memix.feature.templates.generated.resources.templates_share_error_title
import memix.feature.templates.generated.resources.templates_share_failed
import memix.feature.templates.generated.resources.templates_share_limit
import memix.feature.templates.generated.resources.templates_share_making
import memix.feature.templates.generated.resources.templates_share_name
import memix.feature.templates.generated.resources.templates_share_needs_agree
import memix.feature.templates.generated.resources.templates_share_needs_name
import memix.feature.templates.generated.resources.templates_share_no_words_body
import memix.feature.templates.generated.resources.templates_share_no_words_title
import memix.feature.templates.generated.resources.templates_share_note
import memix.feature.templates.generated.resources.templates_share_offline
import memix.feature.templates.generated.resources.templates_share_picture_a11y
import memix.feature.templates.generated.resources.templates_share_send
import memix.feature.templates.generated.resources.templates_share_sending
import memix.feature.templates.generated.resources.templates_share_sent_body
import memix.feature.templates.generated.resources.templates_share_sent_title
import memix.feature.templates.generated.resources.templates_share_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val PICTURE_MAX_HEIGHT_SHARE = 0.4f

/** Share as a template (spec L-23-fast-memes.md → L-27): what others will get, a name, the sharing statement, and Send. [onClose] leaves it, sent or not. */
@Composable
fun ShareTemplateScreen(state: ShareTemplateUiState, onIntent: (ShareTemplateIntent) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.statusBars)) {
        TopBar(stringResource(Res.string.templates_share_title), onClose, maxLines = 2)
        when (state.status) {
            ShareTemplateStatus.MAKING -> Box(Modifier.fillMaxSize().padding(MemixSpacing.space4), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.templates_share_making), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MemixColors.textSecondary)
            }
            ShareTemplateStatus.READY -> Form(state, onIntent)
            ShareTemplateStatus.NO_WORDS -> Ended(Res.string.templates_share_no_words_title, Res.string.templates_share_no_words_body, Res.string.templates_share_done, onClose)
            ShareTemplateStatus.FAILED -> Ended(Res.string.templates_share_error_title, Res.string.templates_share_error_body, Res.string.templates_retry) { onIntent(ShareTemplateIntent.TryAgain) }
            ShareTemplateStatus.SENT -> Ended(Res.string.templates_share_sent_title, Res.string.templates_share_sent_body, Res.string.templates_share_done, onClose)
        }
    }
}

@Composable
private fun Ended(title: StringResource, body: StringResource, action: StringResource, onAction: () -> Unit) {
    EmptyState(
        stringResource(title),
        stringResource(body),
        Modifier.verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite },
        action = { Button(stringResource(action), onAction, variant = ButtonVariant.Primary) },
    )
}

@Composable
private fun Form(state: ShareTemplateUiState, onIntent: (ShareTemplateIntent) -> Unit) {
    val field = rememberTextFieldState()
    val nameFocus = remember { FocusRequester() }
    val consentLine = remember { BringIntoViewRequester() }
    // A message names the control to act on; at a large font it can be out of sight, and Send would seem to do nothing.
    LaunchedEffect(state.messageCount) {
        when (state.message) {
            ShareTemplateMessage.NEEDS_NAME -> nameFocus.requestFocus()
            ShareTemplateMessage.NEEDS_CONSENT -> {
                withFrameNanos {} // the line has a place from the next frame on
                consentLine.bringIntoView()
            }
            else -> Unit
        }
    }
    val photo = state.kind.side == TemplateSide.PHOTO
    Column(Modifier.fillMaxSize().imePadding()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val pictureHeight = maxHeight * PICTURE_MAX_HEIGHT_SHARE
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                state.poster?.let { poster ->
                    Box(Modifier.fillMaxWidth().background(MemixColors.stage), contentAlignment = Alignment.Center) {
                        Poster(poster, Modifier.heightIn(max = pictureHeight))
                    }
                }
                Column(Modifier.padding(MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space5)) {
                    Text(stringResource(if (photo) Res.string.templates_share_body_photo else Res.string.templates_share_body_video), MemixTheme.type.body)
                    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
                        Text(stringResource(Res.string.templates_share_name), MemixTheme.type.label, color = MemixColors.textSecondary)
                        NameField(field, nameFocus, enabled = !state.sending)
                        if (state.message == ShareTemplateMessage.NEEDS_NAME && field.text.isBlank()) StatusLine(Res.string.templates_share_needs_name)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
                        Toggle(
                            stringResource(Res.string.templates_share_agree),
                            state.agreed,
                            { onIntent(ShareTemplateIntent.Agreed(it)) },
                            supportingText = stringResource(Res.string.templates_share_agree_body),
                        )
                        if (state.message == ShareTemplateMessage.NEEDS_CONSENT) StatusLine(Res.string.templates_share_needs_agree, Modifier.bringIntoViewRequester(consentLine))
                    }
                    Text(stringResource(Res.string.templates_share_note), MemixTheme.type.label, color = MemixColors.textSecondary)
                }
            }
        }
        SendBar(state, field, onIntent)
    }
}

@Composable
private fun Poster(poster: ImageBitmap, modifier: Modifier) {
    Image(poster, stringResource(Res.string.templates_share_picture_a11y), modifier)
}

@Composable
private fun SendBar(state: ShareTemplateUiState, field: TextFieldState, onIntent: (ShareTemplateIntent) -> Unit) {
    val language = appLanguageCode()
    Column(
        Modifier.fillMaxWidth().background(MemixColors.canvas).navigationBarsPadding().padding(MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        when (state.message) {
            ShareTemplateMessage.OFFLINE -> StatusLine(Res.string.templates_share_offline)
            ShareTemplateMessage.LIMIT -> StatusLine(Res.string.templates_share_limit)
            ShareTemplateMessage.FAILED -> StatusLine(Res.string.templates_share_failed)
            else -> Unit
        }
        Button(
            stringResource(if (state.sending) Res.string.templates_share_sending else Res.string.templates_share_send),
            { onIntent(ShareTemplateIntent.Send(field.text.toString(), language)) },
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            variant = ButtonVariant.Primary,
            busy = state.sending,
        )
    }
}

@Composable
private fun StatusLine(message: StringResource, modifier: Modifier = Modifier) =
    Text(stringResource(message), MemixTheme.type.body, modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })

@Composable
private fun NameField(field: TextFieldState, focus: FocusRequester, enabled: Boolean) {
    val label = stringResource(Res.string.templates_share_name)
    BasicTextField(
        state = field,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .focusRequester(focus)
            .semantics { contentDescription = label },
        enabled = enabled,
        inputTransformation = NameLimit,
        textStyle = MemixTheme.type.body.copy(color = if (enabled) MemixColors.text else MemixColors.textSecondary),
        cursorBrush = SolidColor(MemixColors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        lineLimits = TextFieldLineLimits.SingleLine,
        decorator = { inner -> Box(Modifier.padding(MemixSpacing.space3), contentAlignment = Alignment.CenterStart) { inner() } },
    )
}

// At most what the server takes, on one line.
private val NameLimit = InputTransformation {
    val text = asCharSequence().toString()
    val limited = limitCommunityTitle(text.replace('\n', ' ').replace('\r', ' '))
    if (limited != text) replace(0, length, limited)
}
