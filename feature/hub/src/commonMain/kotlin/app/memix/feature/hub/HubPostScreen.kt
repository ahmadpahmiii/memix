package app.memix.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.domain.template.TemplatePreviewPlayer
import app.memix.core.ui.EmptyState
import kotlinx.coroutines.flow.StateFlow
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_answers
import memix.feature.hub.generated.resources.hub_gone_body
import memix.feature.hub.generated.resources.hub_gone_title
import memix.feature.hub.generated.resources.hub_title
import memix.feature.hub.generated.resources.hub_versions
import memix.feature.hub.generated.resources.hub_versions_none
import memix.feature.hub.generated.resources.hub_video_failed
import memix.feature.hub.generated.resources.hub_video_pause
import memix.feature.hub.generated.resources.hub_video_play
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val COLUMNS = 2

/** One meme on its own (spec L-74 → The post's own screen): its reactions and one blue button, what people say, their answers, then their versions, newest first. [videoSurface] is the engine's picture of the player. */
@Composable
fun HubPostScreen(
    state: HubPostUiState,
    talk: HubTalkUiState,
    actions: HubActionsUiState,
    player: StateFlow<TemplatePreviewPlayer?>,
    onIntent: (HubPostIntent) -> Unit,
    onOpenPost: (postId: String) -> Unit,
    onOpenMine: () -> Unit,
    onBack: () -> Unit,
    videoSurface: @Composable (TemplatePreviewPlayer, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onIntent(HubPostIntent.StopVideo) }
    val onAction = { action: HubAction -> onIntent(HubPostIntent.Do(action)) }
    Box(modifier.fillMaxSize().background(MemixColors.canvas)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).imePadding().coveredByModal(actions.sheet != null)) {
            HubTopBar(stringResource(Res.string.hub_title), onBack)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when (state.status) {
                    HubPostScreenStatus.LOADING -> LoadingCards()
                    HubPostScreenStatus.FAILED -> LoadFailed { onIntent(HubPostIntent.TryAgain) }
                    HubPostScreenStatus.GONE -> EmptyState(stringResource(Res.string.hub_gone_title), stringResource(Res.string.hub_gone_body), Modifier.verticalScroll(rememberScrollState()))
                    HubPostScreenStatus.READY -> state.card?.let { card -> Post(card, state, talk, actions.makingVersionOf == card.post.id, onOpenPost, onIntent) { HubVideoStage(card, player, onIntent, videoSurface) } }
                }
            }
        }
        HubSheets(actions, onAction, onOpenMine)
        HubToastHost(actions.toast, Modifier.align(Alignment.BottomCenter).navigationBarsPadding(), onUndo = { onAction(HubAction.Undo) })
    }
}

@Composable
private fun Post(
    card: HubPostUi,
    state: HubPostUiState,
    talk: HubTalkUiState,
    busy: Boolean,
    onOpenPost: (String) -> Unit,
    onIntent: (HubPostIntent) -> Unit,
    video: @Composable BoxScope.() -> Unit,
) {
    val onAction = { action: HubAction -> onIntent(HubPostIntent.Do(action)) }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val answers = remember(state.answers) { state.answers.chunked(COLUMNS) }
    val versions = remember(state.versions) { state.versions?.chunked(COLUMNS).orEmpty() }
    LazyColumn(
        Modifier.widthIn(max = MemixSize.contentMaxWidth).fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottom + MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        item(key = "meme") { HubPostHeader(card, busy, onOpenPost, onAction, video.takeIf { card.post.isVideo }) }
        comments(talk, isMyMeme = card.isMine, onIntent)
        if (answers.isNotEmpty()) {
            item(key = "answers") { SectionTitle(Res.string.hub_answers) }
            memes(answers, onOpenPost)
        }
        if (state.versions != null && (versions.isNotEmpty() || card.post.allowsVersions)) {
            item(key = "versions") { SectionTitle(Res.string.hub_versions, Res.string.hub_versions_none.takeIf { versions.isEmpty() }) }
            memes(versions, onOpenPost)
        }
    }
}

@Composable
internal fun SectionTitle(title: StringResource, note: StringResource? = null) {
    Column(Modifier.padding(horizontal = MemixSpacing.space4).padding(top = MemixSpacing.space3), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Text(stringResource(title), MemixTheme.type.title, Modifier.semantics { heading() })
        if (note != null) Text(stringResource(note), MemixTheme.type.body, color = MemixColors.textSecondary)
    }
}

private fun LazyListScope.memes(rows: List<List<HubPostUi>>, onOpenPost: (String) -> Unit) = items(rows, key = { it.first().post.id }) { row ->
    Row(Modifier.padding(horizontal = MemixSpacing.space4), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        row.forEach { meme -> SmallMeme(meme, Modifier.weight(1f), CARD_MIN_RATIO..CARD_MAX_RATIO) { onOpenPost(meme.post.id) } }
        if (row.size < COLUMNS) Spacer(Modifier.weight(1f))
    }
}

/** The video in the place of the picture: the picture until the first frame, and a play button; a tap on the video stops and goes on. */
@Composable
private fun HubVideoStage(card: HubPostUi, player: StateFlow<TemplatePreviewPlayer?>, onIntent: (HubPostIntent) -> Unit, surface: @Composable (TemplatePreviewPlayer, Modifier) -> Unit) {
    val open by player.collectAsStateWithLifecycle()
    val shown = open?.state?.collectAsStateWithLifecycle()?.value
    val playing = shown?.playing == true && !shown.failed
    val spoken = spokenMeme(card.post)
    val tapLabel = stringResource(if (playing) Res.string.hub_video_pause else Res.string.hub_video_play)
    Box(
        Modifier
            .fillMaxHeight()
            .aspectRatio(card.post.ratio(), matchHeightConstraintsFirst = true)
            .clickable(interactionSource = null, indication = null, onClickLabel = tapLabel, role = Role.Button) { onIntent(HubPostIntent.TogglePlay) }
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        MemePicture(card.post.pictureUrl, Modifier.fillMaxSize())
        val current = open
        if (current != null && shown?.failed == false) surface(current, Modifier.fillMaxSize().alpha(if (shown.firstFrameShown) 1f else 0f))
        if (!playing) VideoMark()
        if (shown?.failed == true) {
            Text(
                stringResource(Res.string.hub_video_failed),
                MemixTheme.type.label,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(MemixColors.scrim).padding(MemixSpacing.space3).semantics { liveRegion = LiveRegionMode.Polite },
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val CARD_MAX_RATIO = 1.6f
