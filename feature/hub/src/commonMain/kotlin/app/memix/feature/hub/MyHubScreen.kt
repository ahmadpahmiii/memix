package app.memix.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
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
import app.memix.core.domain.hub.MyHubPost
import app.memix.core.ui.EmptyState
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_cancel
import memix.feature.hub.generated.resources.hub_delete
import memix.feature.hub.generated.resources.hub_delete_all
import memix.feature.hub.generated.resources.hub_delete_all_body
import memix.feature.hub.generated.resources.hub_delete_all_title
import memix.feature.hub.generated.resources.hub_delete_body
import memix.feature.hub.generated.resources.hub_delete_title
import memix.feature.hub.generated.resources.hub_deleting
import memix.feature.hub.generated.resources.hub_laughs_a11y
import memix.feature.hub.generated.resources.hub_mine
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
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** My memes (spec L-73 → My memes): what became of each meme this phone posted, and taking them back. */
@Composable
fun MyHubScreen(state: MyHubUiState, onIntent: (MyHubIntent) -> Unit, onOpenPost: (postId: String) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MemixColors.canvas)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).coveredByModal(state.confirm != null)) {
            HubTopBar(stringResource(Res.string.hub_mine), onBack)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when (state.status) {
                    HubFeedStatus.LOADING -> LoadingCards()
                    HubFeedStatus.FAILED -> LoadFailed { onIntent(MyHubIntent.TryAgain) }
                    HubFeedStatus.READY -> if (state.posts.isEmpty()) {
                        EmptyState(
                            stringResource(Res.string.hub_mine_empty_title),
                            stringResource(Res.string.hub_mine_empty_body),
                            Modifier.verticalScroll(rememberScrollState()),
                            action = if (state.hasAny) ({ DeleteEverything(onIntent) }) else null,
                        )
                    } else {
                        Posts(state, onIntent, onOpenPost)
                    }
                }
            }
        }
        ConfirmDelete(state, onIntent)
        HubToastHost(state.toast)
    }
}

@Composable
private fun Posts(state: MyHubUiState, onIntent: (MyHubIntent) -> Unit, onOpenPost: (String) -> Unit) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        Modifier.widthIn(max = MemixSize.contentMaxWidth).fillMaxSize(),
        contentPadding = PaddingValues(start = MemixSpacing.space4, end = MemixSpacing.space4, top = MemixSpacing.space2, bottom = bottom + MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space6),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(state.posts, key = { it.post.id }) { mine -> MyPost(mine, onIntent) { onOpenPost(mine.post.id) } }
        item(key = "everything") { DeleteEverything(onIntent) }
    }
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
            ) { if (live) MemePicture(post.pictureUrl, Modifier.fillMaxSize()) else Icon(MemixIcons.Photo, contentDescription = null, tint = MemixColors.textMuted) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1)) {
                Text(post.words.replace('\n', ' ').ifBlank { stringResource(Res.string.hub_mine_no_words) }, MemixTheme.type.bodyStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(mine.statusText()), MemixTheme.type.label, color = MemixColors.textSecondary)
                if (post.laughs > 0) Text(pluralStringResource(Res.plurals.hub_laughs_a11y, post.laughs, post.laughs), MemixTheme.type.label)
                if (post.versions > 0) Text(pluralStringResource(Res.plurals.hub_mine_versions, post.versions, post.versions), MemixTheme.type.label)
            }
        }
        if (mine.status == HubPostStatus.LIVE || mine.status == HubPostStatus.WAITING) {
            Toggle(stringResource(Res.string.hub_mine_versions_toggle), post.allowsVersions, { onIntent(MyHubIntent.AllowVersions(post.id, it)) })
        }
        Button(stringResource(Res.string.hub_delete), { onIntent(MyHubIntent.AskDelete(HubDelete.One(post.id))) }, variant = ButtonVariant.Secondary)
    }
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
    val all = (state.confirm ?: last) == HubDelete.Everything
    Sheet(state.confirm != null, { onIntent(MyHubIntent.Cancel) }, stringResource(if (all) Res.string.hub_delete_all_title else Res.string.hub_delete_title)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
            Text(stringResource(if (all) Res.string.hub_delete_all_body else Res.string.hub_delete_body), MemixTheme.type.body, color = MemixColors.textSecondary)
            Button(stringResource(if (state.deleting) Res.string.hub_deleting else Res.string.hub_delete), { onIntent(MyHubIntent.Delete) }, Modifier.fillMaxWidth(), ButtonVariant.Danger, busy = state.deleting)
            Button(stringResource(Res.string.hub_cancel), { onIntent(MyHubIntent.Cancel) }, Modifier.fillMaxWidth(), ButtonVariant.Ghost)
        }
    }
}
