package app.memix.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.ui.EmptyState
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_gone_body
import memix.feature.hub.generated.resources.hub_gone_title
import memix.feature.hub.generated.resources.hub_title
import memix.feature.hub.generated.resources.hub_versions
import memix.feature.hub.generated.resources.hub_versions_none
import org.jetbrains.compose.resources.stringResource

private const val COLUMNS = 2

/** One meme on its own (spec L-73 → The post's own screen): its blue Make my version, then the versions people made, newest first. */
@Composable
fun HubPostScreen(
    state: HubPostUiState,
    actions: HubActionsUiState,
    onIntent: (HubPostIntent) -> Unit,
    onOpenPost: (postId: String) -> Unit,
    onOpenMine: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onAction = { action: HubAction -> onIntent(HubPostIntent.Do(action)) }
    Box(modifier.fillMaxSize().background(MemixColors.canvas)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).coveredByModal(actions.sheet != null)) {
            HubTopBar(stringResource(Res.string.hub_title), onBack)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when (state.status) {
                    HubPostScreenStatus.LOADING -> LoadingCards()
                    HubPostScreenStatus.FAILED -> LoadFailed { onIntent(HubPostIntent.TryAgain) }
                    HubPostScreenStatus.GONE -> EmptyState(stringResource(Res.string.hub_gone_title), stringResource(Res.string.hub_gone_body), Modifier.verticalScroll(rememberScrollState()))
                    HubPostScreenStatus.READY -> state.card?.let { Post(it, state.versions, actions.makingVersionOf == it.post.id, onOpenPost, onAction) }
                }
            }
        }
        HubOverlays(actions, onAction, onOpenMine)
    }
}

@Composable
private fun Post(card: HubPostUi, versions: List<HubPostUi>?, busy: Boolean, onOpenPost: (String) -> Unit, onAction: (HubAction) -> Unit) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val rows = remember(versions) { versions?.chunked(COLUMNS).orEmpty() }
    LazyColumn(
        Modifier.widthIn(max = MemixSize.contentMaxWidth).fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottom + MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        item(key = "meme") { HubCard(card, busy, onOpen = null, onOpenParent = onOpenPost, onAction = onAction) }
        if (versions != null && (versions.isNotEmpty() || card.post.allowsVersions)) {
            item(key = "heading") {
                Column(Modifier.padding(horizontal = MemixSpacing.space4).padding(top = MemixSpacing.space3), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
                    Text(stringResource(Res.string.hub_versions), MemixTheme.type.title, Modifier.semantics { heading() })
                    if (versions.isEmpty()) Text(stringResource(Res.string.hub_versions_none), MemixTheme.type.body, color = MemixColors.textSecondary)
                }
            }
            items(rows, key = { it.first().post.id }) { row ->
                Row(Modifier.padding(horizontal = MemixSpacing.space4), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
                    row.forEach { version -> SmallMeme(version, Modifier.weight(1f), CARD_MIN_RATIO..CARD_MAX_RATIO) { onOpenPost(version.post.id) } }
                    if (row.size < COLUMNS) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private const val CARD_MAX_RATIO = 1.6f
