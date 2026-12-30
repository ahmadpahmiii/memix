package app.memix.feature.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.focusRing
import app.memix.core.ui.appLanguageCode
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_home_title
import memix.feature.hub.generated.resources.hub_see_all
import memix.feature.hub.generated.resources.hub_see_all_a11y
import org.jetbrains.compose.resources.stringResource

private const val HOME_MIN_RATIO = 0.6f
private const val HOME_MAX_RATIO = 1.6f

/** Home's "Memes from people" row (spec L-73): pictures of one height, whole, in a row that scrolls sideways. Nothing is drawn while the hub is shut or empty. */
@Composable
fun MemesFromPeopleSection(state: HomeHubUiState, onIntent: (HomeHubIntent) -> Unit, onOpen: (postId: String) -> Unit, onSeeAll: () -> Unit, modifier: Modifier = Modifier) {
    val language = appLanguageCode()
    // After Home's first frame, so the hub never delays app start.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        onIntent(HomeHubIntent.ScreenShown(language))
    }
    AnimatedVisibility(state.cards.isNotEmpty(), modifier, enter = fadeIn(tween(MemixMotion.durationPress)), exit = ExitTransition.None) {
        Column(Modifier.fillMaxWidth().padding(top = MemixSpacing.space6)) {
            // The same heading as Home's other rows: at a large font See all wraps under it.
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4).defaultMinSize(minHeight = MemixSize.touchTarget),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.Center,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(Res.string.hub_home_title), MemixTheme.type.title, Modifier.semantics { heading() })
                val spoken = stringResource(Res.string.hub_see_all_a11y)
                Button(stringResource(Res.string.hub_see_all), onSeeAll, Modifier.semantics { contentDescription = spoken }, variant = ButtonVariant.Quiet)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
                state.cards.forEach { card -> key(card.post.id) { SmallMeme(card, Modifier.height(MemixSize.homePosterHeight), HOME_MIN_RATIO..HOME_MAX_RATIO) { onOpen(card.post.id) } } }
            }
        }
    }
}

/** Only the picture, which opens the post: in Home's row and in the grids of answers and versions. */
@Composable
internal fun SmallMeme(card: HubPostUi, modifier: Modifier = Modifier, ratios: ClosedFloatingPointRange<Float>, onOpen: () -> Unit) {
    val post = card.post
    val spoken = spokenMeme(post)
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .aspectRatio(post.ratio().coerceIn(ratios))
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.stage)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = spoken },
    ) {
        MemePicture(post.pictureUrl, Modifier.fillMaxSize())
        if (post.isVideo) VideoMark(Modifier.align(Alignment.Center))
    }
}
