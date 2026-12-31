package app.memix.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Toggle
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.domain.hub.HubPostStatus
import app.memix.core.domain.hub.HubRefusal
import app.memix.core.domain.hub.MyHubComment
import app.memix.core.domain.hub.MyHubPost
import app.memix.core.ui.EmptyState
import app.memix.core.ui.person.ProfileRow
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_cancel
import memix.feature.hub.generated.resources.hub_comments_a11y
import memix.feature.hub.generated.resources.hub_delete
import memix.feature.hub.generated.resources.hub_delete_all
import memix.feature.hub.generated.resources.hub_delete_all_body
import memix.feature.hub.generated.resources.hub_delete_all_title
import memix.feature.hub.generated.resources.hub_delete_body
import memix.feature.hub.generated.resources.hub_delete_comment_body
import memix.feature.hub.generated.resources.hub_delete_comment_title
import memix.feature.hub.generated.resources.hub_delete_title
import memix.feature.hub.generated.resources.hub_deleting
import memix.feature.hub.generated.resources.hub_mine
import memix.feature.hub.generated.resources.hub_mine_answers
import memix.feature.hub.generated.resources.hub_mine_comment_hidden
import memix.feature.hub.generated.resources.hub_mine_comments
import memix.feature.hub.generated.resources.hub_mine_empty_body
import memix.feature.hub.generated.resources.hub_mine_empty_title
import memix.feature.hub.generated.resources.hub_mine_hidden
import memix.feature.hub.generated.resources.hub_mine_live
import memix.feature.hub.generated.resources.hub_mine_no_words
import memix.feature.hub.generated.resources.hub_mine_refused_offensive
import memix.feature.hub.generated.resources.hub_mine_refused_other
import memix.feature.hub.generated.resources.hub_mine_refused_person
import memix.feature.hub.generated.resources.hub_mine_refused_rights
import memix.feature.hub.generated.resources.hub_mine_versions
import memix.feature.hub.generated.resources.hub_mine_versions_toggle
import memix.feature.hub.generated.resources.hub_mine_waiting
import memix.feature.hub.generated.resources.hub_open_a11y
import memix.feature.hub.generated.resources.hub_reactions_a11y
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** My memes (spec L-73 → My memes, L-74 → My memes, L-77): how others see the user, what became of each meme and comment this phone sent, and taking them back. */
@Composable
fun MyHubScreen(state: MyHubUiState, onIntent: (MyHubIntent) -> Unit, onOpenPost: (postId: String) -> Unit, onOpenProfile: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MemixColors.canvas)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).coveredByModal(state.confirm != null)) {
            HubTopBar(stringResource(Res.string.hub_mine), onBack)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when (state.status) {
                    HubFeedStatus.LOADING -> LoadingCards()
                    HubFeedStatus.FAILED -> LoadFailed { onIntent(MyHubIntent.TryAgain) }
                    HubFeedStatus.READY -> if (state.posts.isEmpty() && state.comments.isEmpty()) {
                        Column(Modifier.widthIn(max = MemixSize.contentMaxWidth).verticalScroll(rememberScrollState()).padding(top = MemixSpacing.space2)) {
                            Me(state, onOpenProfile, Modifier.padding(horizontal = MemixSpacing.space4))
                            EmptyState(
                                stringResource(Res.string.hub_mine_empty_title),
                                stringResource(Res.string.hub_mine_empty_body),
                                action = if (state.hasAny) ({ DeleteEverything(onIntent) }) else null,
                            )
                        }
                    } else {
                        Posts(state, onIntent, onOpenPost, onOpenProfile)
                    }
                }
            }
        }
        ConfirmDelete(state, onIntent)
        HubToastHost(state.toast, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Composable
private fun Posts(state: MyHubUiState, onIntent: (MyHubIntent) -> Unit, onOpenPost: (String) -> Unit, onOpenProfile: () -> Unit) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        Modifier.widthIn(max = MemixSize.contentMaxWidth).fillMaxSize(),
        contentPadding = PaddingValues(start = MemixSpacing.space4, end = MemixSpacing.space4, top = MemixSpacing.space2, bottom = bottom + MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space6),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.showsProfile) item(key = "me") { Me(state, onOpenProfile) }
        items(state.posts, key = { it.post.id }) { mine -> MyPost(mine, onIntent) { onOpenPost(mine.post.id) } }
        if (state.comments.isNotEmpty()) {
            item(key = "comments") { Text(stringResource(Res.string.hub_mine_comments), MemixTheme.type.title, Modifier.fillMaxWidth().semantics { heading() }) }
            items(state.comments, key = { it.comment.id }) { mine -> MyComment(mine, { onOpenPost(mine.comment.postId) }) { onIntent(MyHubIntent.AskDelete(HubDelete.Comment(mine.comment.id))) } }
        }
        item(key = "everything") { DeleteEverything(onIntent) }
    }
}

/** Whoever has no username yet, or isn't signed in, chooses one here: comments show it, too. */
@Composable
private fun Me(state: MyHubUiState, onOpenProfile: () -> Unit, modifier: Modifier = Modifier) {
    val profile = state.profile
    if (state.showsProfile) ProfileRow(profile?.person?.username, profile?.photoUrl, isWaiting = profile?.isWaiting == true, wasRefused = profile?.refused == true, onOpenProfile, modifier)
}

@Composable
private fun DeleteEverything(onIntent: (MyHubIntent) -> Unit) =
    Button(stringResource(Res.string.hub_delete_all), { onIntent(MyHubIntent.AskDelete(HubDelete.Everything)) }, variant = ButtonVariant.Ghost)

@Composable
private fun MyPost(mine: MyHubPost, onIntent: (MyHubIntent) -> Unit, onOpen: () -> Unit) {
    val post = mine.post
    val live = mine.status == HubPostStatus.LIVE
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        Row(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
            val spoken = spokenMeme(post)
            Box(
                Modifier
                    .size(MemixSize.postThumbSize)
                    .clip(MemixShapes.radiusMd)
                    .background(if (live) MemixColors.stage else MemixColors.surface)
                    .then(if (live) Modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onOpen).semantics { contentDescription = spoken } else Modifier),
                contentAlignment = Alignment.Center,
            ) { if (live) MemePicture(post.pictureUrl, Modifier.fillMaxSize()) else Icon(if (post.isVideo) MemixIcons.Video else MemixIcons.Photo, contentDescription = null, tint = MemixColors.textMuted) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1)) {
                Text(post.words.replace('\n', ' ').ifBlank { stringResource(Res.string.hub_mine_no_words) }, MemixTheme.type.bodyStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(mine.statusText()), MemixTheme.type.label, color = MemixColors.textSecondary)
                val reactions = post.reactions.values.sum()
                if (reactions > 0) Text(pluralStringResource(Res.plurals.hub_reactions_a11y, reactions, reactions), MemixTheme.type.label)
                if (post.comments > 0) Text(pluralStringResource(Res.plurals.hub_comments_a11y, post.comments, post.comments), MemixTheme.type.label)
                if (post.answers > 0) Text(pluralStringResource(Res.plurals.hub_mine_answers, post.answers, post.answers), MemixTheme.type.label)
                if (post.versions > 0) Text(pluralStringResource(Res.plurals.hub_mine_versions, post.versions, post.versions), MemixTheme.type.label)
            }
        }
        if (!post.isVideo && (mine.status == HubPostStatus.LIVE || mine.status == HubPostStatus.WAITING)) {
            Toggle(stringResource(Res.string.hub_mine_versions_toggle), post.allowsVersions, { onIntent(MyHubIntent.AllowVersions(post.id, it)) })
        }
        Button(stringResource(Res.string.hub_delete), { onIntent(MyHubIntent.AskDelete(HubDelete.One(post.id))) }, variant = ButtonVariant.Secondary)
    }
}

/** One of the user's comments; a tap on its words opens the meme it is under. */
@Composable
private fun MyComment(mine: MyHubComment, onOpen: () -> Unit, onDelete: () -> Unit) {
    // At large font the button goes under the words.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f, fill = false).padding(end = MemixSpacing.space3).defaultMinSize(minHeight = MemixSize.touchTarget)
                .clickable(interactionSource = null, indication = null, onClickLabel = stringResource(Res.string.hub_open_a11y), role = Role.Button, onClick = onOpen),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(wordsOf(mine.comment), MemixTheme.type.body)
            Text(stringResource(mine.statusText()), MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        Button(stringResource(Res.string.hub_delete), onDelete, variant = ButtonVariant.Secondary)
    }
}

private fun MyHubComment.statusText(): StringResource = when (status) {
    HubPostStatus.WAITING -> Res.string.hub_mine_waiting
    HubPostStatus.LIVE -> Res.string.hub_mine_live
    HubPostStatus.HIDDEN -> Res.string.hub_mine_comment_hidden
    HubPostStatus.REFUSED -> if (refusal == HubRefusal.OFFENSIVE) Res.string.hub_mine_refused_offensive else Res.string.hub_mine_refused_other
}

private fun MyHubPost.statusText(): StringResource = when (status) {
    HubPostStatus.WAITING -> Res.string.hub_mine_waiting
    HubPostStatus.LIVE -> Res.string.hub_mine_live
    HubPostStatus.HIDDEN -> Res.string.hub_mine_hidden
    HubPostStatus.REFUSED -> when (refusal) {
        HubRefusal.RIGHTS -> Res.string.hub_mine_refused_rights
        HubRefusal.PERSON -> Res.string.hub_mine_refused_person
        HubRefusal.OFFENSIVE -> Res.string.hub_mine_refused_offensive
        HubRefusal.OTHER, null -> Res.string.hub_mine_refused_other
    }
}

@Composable
private fun ConfirmDelete(state: MyHubUiState, onIntent: (MyHubIntent) -> Unit) {
    // The question stays drawn while its sheet slides away.
    var last by remember { mutableStateOf<HubDelete?>(null) }
    SideEffect { state.confirm?.let { last = it } }
    val (title, body) = when (state.confirm ?: last) {
        HubDelete.Everything -> Res.string.hub_delete_all_title to Res.string.hub_delete_all_body
        is HubDelete.Comment -> Res.string.hub_delete_comment_title to Res.string.hub_delete_comment_body
        is HubDelete.One, null -> Res.string.hub_delete_title to Res.string.hub_delete_body
    }
    Sheet(state.confirm != null, { onIntent(MyHubIntent.Cancel) }, stringResource(title)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
            Text(stringResource(body), MemixTheme.type.body, color = MemixColors.textSecondary)
            Button(stringResource(if (state.deleting) Res.string.hub_deleting else Res.string.hub_delete), { onIntent(MyHubIntent.Delete) }, Modifier.fillMaxWidth(), ButtonVariant.Danger, busy = state.deleting)
            Button(stringResource(Res.string.hub_cancel), { onIntent(MyHubIntent.Cancel) }, Modifier.fillMaxWidth(), ButtonVariant.Ghost)
        }
    }
}
