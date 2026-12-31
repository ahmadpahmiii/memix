package app.memix.feature.hub

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.ProgressBar
import app.memix.core.designsystem.component.Toggle
import app.memix.core.ui.AgeQuestion
import app.memix.core.ui.EmptyState
import app.memix.core.ui.appLanguageCode
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_age_body
import memix.feature.hub.generated.resources.hub_age_title
import memix.feature.hub.generated.resources.hub_mine
import memix.feature.hub.generated.resources.hub_post_agree
import memix.feature.hub.generated.resources.hub_post_agree_body
import memix.feature.hub.generated.resources.hub_post_answer
import memix.feature.hub.generated.resources.hub_post_answer_body
import memix.feature.hub.generated.resources.hub_post_done
import memix.feature.hub.generated.resources.hub_post_error_body
import memix.feature.hub.generated.resources.hub_post_error_title
import memix.feature.hub.generated.resources.hub_post_failed
import memix.feature.hub.generated.resources.hub_post_limit
import memix.feature.hub.generated.resources.hub_post_long_body
import memix.feature.hub.generated.resources.hub_post_long_title
import memix.feature.hub.generated.resources.hub_post_making
import memix.feature.hub.generated.resources.hub_post_name
import memix.feature.hub.generated.resources.hub_post_needs_agree
import memix.feature.hub.generated.resources.hub_post_note
import memix.feature.hub.generated.resources.hub_post_offline
import memix.feature.hub.generated.resources.hub_post_other_name
import memix.feature.hub.generated.resources.hub_post_percent
import memix.feature.hub.generated.resources.hub_post_picture_a11y
import memix.feature.hub.generated.resources.hub_post_send
import memix.feature.hub.generated.resources.hub_post_sending
import memix.feature.hub.generated.resources.hub_post_sent_body
import memix.feature.hub.generated.resources.hub_post_sent_title
import memix.feature.hub.generated.resources.hub_post_title
import memix.feature.hub.generated.resources.hub_post_versions
import memix.feature.hub.generated.resources.hub_post_versions_body
import memix.feature.hub.generated.resources.hub_post_web_body
import memix.feature.hub.generated.resources.hub_post_web_title
import memix.feature.hub.generated.resources.hub_retry
import memix.feature.hub.generated.resources.hub_too_young
import memix.feature.hub.generated.resources.hub_too_young_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val PICTURE_MAX_HEIGHT_SHARE = 0.4f

/** Post to Memix (spec L-73 → Post): the meme as others will see it, the made-up name, whether others may make a version, the sharing statement, and Post. */
@Composable
fun PostToHubScreen(state: PostToHubUiState, onIntent: (PostToHubIntent) -> Unit, onOpenMine: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.statusBars)) {
        HubTopBar(stringResource(Res.string.hub_post_title), onClose)
        when (state.status) {
            PostToHubStatus.MAKING -> Making(state.progress)
            PostToHubStatus.ASK_AGE -> Column(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(MemixSpacing.space4),
                verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
            ) {
                Text(stringResource(Res.string.hub_age_title), MemixTheme.type.titleL, Modifier.semantics { heading() })
                AgeQuestion(stringResource(Res.string.hub_age_body), state.wrongYear) { onIntent(PostToHubIntent.BirthYear(it)) }
            }
            PostToHubStatus.TOO_YOUNG -> Ended(Res.string.hub_too_young_title, Res.string.hub_too_young, Res.string.hub_post_done, onClose)
            PostToHubStatus.READY -> Form(state, onIntent)
            PostToHubStatus.FROM_THE_WEB -> Ended(Res.string.hub_post_web_title, Res.string.hub_post_web_body, Res.string.hub_post_done, onClose)
            PostToHubStatus.TOO_LONG -> Ended(Res.string.hub_post_long_title, Res.string.hub_post_long_body, Res.string.hub_post_done, onClose)
            PostToHubStatus.FAILED -> Ended(Res.string.hub_post_error_title, Res.string.hub_post_error_body, Res.string.hub_retry, { onIntent(PostToHubIntent.TryAgain) })
            PostToHubStatus.SENT -> Ended(Res.string.hub_post_sent_title, Res.string.hub_post_sent_body, Res.string.hub_post_done, onClose) {
                Button(stringResource(Res.string.hub_mine), onOpenMine, variant = ButtonVariant.Ghost)
            }
        }
    }
}

/** A photo takes a blink; a video says how far it is. */
@Composable
private fun Making(progress: Float?) {
    Column(
        Modifier.fillMaxSize().padding(MemixSpacing.space6),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(Res.string.hub_post_making), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
        if (progress != null) {
            val percent = stringResource(Res.string.hub_post_percent, (progress * 100).toInt())
            ProgressBar(progress, percent)
            Text(percent, MemixTheme.type.timecode, color = MemixColors.textSecondary)
        }
    }
}

@Composable
private fun Ended(title: StringResource, body: StringResource, action: StringResource, onAction: () -> Unit, second: (@Composable () -> Unit)? = null) {
    EmptyState(stringResource(title), stringResource(body), Modifier.verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            Button(stringResource(action), onAction, variant = ButtonVariant.Primary)
            second?.invoke()
        }
    }
}

@Composable
private fun Form(state: PostToHubUiState, onIntent: (PostToHubIntent) -> Unit) {
    val consentLine = remember { BringIntoViewRequester() }
    // At a large font the switch can be out of sight, and Post would seem to do nothing.
    LaunchedEffect(state.messageCount) {
        if (state.message != PostToHubMessage.NEEDS_CONSENT) return@LaunchedEffect
        withFrameNanos {} // the line has a place from the next frame on
        consentLine.bringIntoView()
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pictureHeight = maxHeight * PICTURE_MAX_HEIGHT_SHARE
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                state.picture?.let { picture ->
                    Box(Modifier.fillMaxWidth().background(MemixColors.stage), contentAlignment = Alignment.Center) {
                        Image(picture, stringResource(Res.string.hub_post_picture_a11y), Modifier.heightIn(max = pictureHeight))
                        if (state.isVideo) VideoMark()
                    }
                }
                Column(Modifier.padding(MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space5)) {
                    state.name?.let { name ->
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                                Text(stringResource(Res.string.hub_post_name), MemixTheme.type.label, color = MemixColors.textSecondary)
                                Text(nameOf(name), MemixTheme.type.bodyStrong)
                            }
                            Button(stringResource(Res.string.hub_post_other_name), { onIntent(PostToHubIntent.AnotherName) }, variant = ButtonVariant.Secondary)
                        }
                    }
                    state.answersName?.let { name ->
                        Toggle(stringResource(Res.string.hub_post_answer, nameOf(name)), state.isAnswer, { onIntent(PostToHubIntent.IsAnswer(it)) }, supportingText = stringResource(Res.string.hub_post_answer_body))
                    }
                    if (!state.isVideo) Toggle(
                        stringResource(Res.string.hub_post_versions),
                        state.allowsVersions,
                        { onIntent(PostToHubIntent.AllowVersions(it)) },
                        supportingText = stringResource(Res.string.hub_post_versions_body),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
                        Toggle(stringResource(Res.string.hub_post_agree), state.agreed, { onIntent(PostToHubIntent.Agreed(it)) }, supportingText = stringResource(Res.string.hub_post_agree_body))
                        if (state.message == PostToHubMessage.NEEDS_CONSENT) StatusLine(Res.string.hub_post_needs_agree, Modifier.bringIntoViewRequester(consentLine))
                    }
                    Text(stringResource(Res.string.hub_post_note), MemixTheme.type.label, color = MemixColors.textSecondary)
                }
            }
            PostBar(state, onIntent)
        }
    }
}

@Composable
private fun PostBar(state: PostToHubUiState, onIntent: (PostToHubIntent) -> Unit) {
    val language = appLanguageCode()
    Column(Modifier.fillMaxWidth().background(MemixColors.canvas).navigationBarsPadding().padding(MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        when (state.message) {
            PostToHubMessage.OFFLINE -> StatusLine(Res.string.hub_post_offline)
            PostToHubMessage.LIMIT -> StatusLine(Res.string.hub_post_limit)
            PostToHubMessage.FAILED -> StatusLine(Res.string.hub_post_failed)
            else -> Unit
        }
        Button(
            stringResource(if (state.sending) Res.string.hub_post_sending else Res.string.hub_post_send),
            { onIntent(PostToHubIntent.Send(language)) },
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            variant = ButtonVariant.Primary,
            busy = state.sending,
        )
    }
}

@Composable
private fun StatusLine(message: StringResource, modifier: Modifier = Modifier) =
    Text(stringResource(message), MemixTheme.type.body, modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
