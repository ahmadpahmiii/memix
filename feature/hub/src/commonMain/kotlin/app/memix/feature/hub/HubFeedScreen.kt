package app.memix.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Segment
import app.memix.core.designsystem.component.SegmentedChoice
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.domain.hub.HubSort
import app.memix.core.ui.EmptyState
import app.memix.core.ui.appLanguageCode
import kotlinx.coroutines.delay
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_empty_body
import memix.feature.hub.generated.resources.hub_empty_title
import memix.feature.hub.generated.resources.hub_end
import memix.feature.hub.generated.resources.hub_error_body
import memix.feature.hub.generated.resources.hub_error_title
import memix.feature.hub.generated.resources.hub_loading_a11y
import memix.feature.hub.generated.resources.hub_make
import memix.feature.hub.generated.resources.hub_mine
import memix.feature.hub.generated.resources.hub_retry
import memix.feature.hub.generated.resources.hub_saved
import memix.feature.hub.generated.resources.hub_sort_a11y
import memix.feature.hub.generated.resources.hub_sort_best
import memix.feature.hub.generated.resources.hub_sort_best_a11y
import memix.feature.hub.generated.resources.hub_sort_hot
import memix.feature.hub.generated.resources.hub_sort_new
import memix.feature.hub.generated.resources.hub_title
import org.jetbrains.compose.resources.stringResource

/** The Memes screen (spec L-73 → Memes): what people posted, in one list that ends. [onMakeMeme] starts a new meme. */
@Composable
fun HubFeedScreen(
    state: HubFeedUiState,
    actions: HubActionsUiState,
    onIntent: (HubFeedIntent) -> Unit,
    onOpenPost: (postId: String) -> Unit,
    onOpenMine: () -> Unit,
    onMakeMeme: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val language = appLanguageCode()
    LaunchedEffect(language) { onIntent(HubFeedIntent.Shown(language)) }
    val onAction = { action: HubAction -> onIntent(HubFeedIntent.Do(action)) }
    Box(modifier.fillMaxSize().background(MemixColors.canvas)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).coveredByModal(actions.sheet != null)) {
            HubTopBar(stringResource(Res.string.hub_title), onBack) { Button(stringResource(Res.string.hub_mine), onOpenMine, variant = ButtonVariant.Quiet) }
            SortChoice(state.sort, Modifier.padding(horizontal = MemixSpacing.space4)) { onIntent(HubFeedIntent.Sort(it)) }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when (state.status) {
                    HubFeedStatus.LOADING -> LoadingCards()
                    HubFeedStatus.FAILED -> LoadFailed { onIntent(HubFeedIntent.TryAgain) }
                    HubFeedStatus.READY -> if (state.cards.isEmpty()) {
                        EmptyState(stringResource(Res.string.hub_empty_title), stringResource(Res.string.hub_empty_body), Modifier.verticalScroll(rememberScrollState())) { MakeMeme(onMakeMeme) }
                    } else {
                        Cards(state, actions.makingVersionOf, onOpenPost, onMakeMeme, onAction)
                    }
                }
            }
        }
        HubOverlays(actions, onAction, onOpenMine)
    }
}

@Composable
private fun SortChoice(sort: HubSort, modifier: Modifier, onSort: (HubSort) -> Unit) {
    val segments = listOf(
        Segment(stringResource(Res.string.hub_sort_hot)),
        Segment(stringResource(Res.string.hub_sort_new)),
        Segment(stringResource(Res.string.hub_sort_best), stringResource(Res.string.hub_sort_best_a11y)),
    )
    SegmentedChoice(segments, sort.ordinal, { onSort(HubSort.entries[it]) }, stringResource(Res.string.hub_sort_a11y), modifier.widthIn(max = MemixSize.contentMaxWidth))
}

@Composable
private fun Cards(state: HubFeedUiState, makingVersionOf: String?, onOpenPost: (String) -> Unit, onMakeMeme: () -> Unit, onAction: (HubAction) -> Unit) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        Modifier.widthIn(max = MemixSize.contentMaxWidth).fillMaxSize(),
        contentPadding = PaddingValues(top = MemixSpacing.space2, bottom = bottom + MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4),
    ) {
        if (state.isSaved) {
            item(key = "saved") {
                Text(stringResource(Res.string.hub_saved), MemixTheme.type.label, Modifier.padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2), color = MemixColors.textSecondary)
            }
        }
        items(state.cards, key = { it.post.id }, contentType = { "meme" }) { card ->
            HubCard(card, busy = makingVersionOf == card.post.id, onOpen = { onOpenPost(card.post.id) }, onOpenParent = onOpenPost, onAction = onAction)
        }
        item(key = "end") {
            Column(
                Modifier.fillMaxWidth().padding(MemixSpacing.space6),
                verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(Res.string.hub_end), MemixTheme.type.body, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
                MakeMeme(onMakeMeme)
            }
        }
    }
}

@Composable
private fun MakeMeme(onClick: () -> Unit) = Button(stringResource(Res.string.hub_make), onClick, variant = ButtonVariant.Primary)

private const val PLACEHOLDER_AFTER_MILLIS = 300L

/** Quiet places for cards, and only when loading takes long enough to notice. */
@Composable
internal fun LoadingCards() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(PLACEHOLDER_AFTER_MILLIS)
        visible = true
    }
    if (!visible) return
    val spoken = stringResource(Res.string.hub_loading_a11y)
    Column(
        Modifier.widthIn(max = MemixSize.contentMaxWidth).fillMaxSize().padding(top = MemixSpacing.space5).verticalScroll(rememberScrollState(), enabled = false).clearAndSetSemantics {
            contentDescription = spoken
            liveRegion = LiveRegionMode.Polite
        },
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space6),
    ) { repeat(2) { PlaceholderCard() } }
}

@Composable
internal fun LoadFailed(onTryAgain: () -> Unit) = EmptyState(
    stringResource(Res.string.hub_error_title),
    stringResource(Res.string.hub_error_body),
    Modifier.verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite },
) { Button(stringResource(Res.string.hub_retry), onTryAgain, variant = ButtonVariant.Primary) }
