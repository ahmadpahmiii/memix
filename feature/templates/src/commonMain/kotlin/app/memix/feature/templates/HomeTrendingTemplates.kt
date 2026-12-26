package app.memix.feature.templates

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import memix.feature.templates.generated.resources.Res
import memix.feature.templates.generated.resources.home_templates_see_all
import memix.feature.templates.generated.resources.home_templates_see_all_a11y
import memix.feature.templates.generated.resources.home_templates_title
import org.jetbrains.compose.resources.stringResource

/**
 * Home's "Trending templates" row (L-03, spec docs/ux/specs/L-before-launch-improvements.md): posters of one height in a row that
 * scrolls sideways. The app fills Home's slot with it. Nothing is drawn, not even the heading, until there is a template to show.
 */
@Composable
fun TrendingTemplatesSection(
    state: HomeTemplatesUiState,
    onIntent: (HomeTemplatesIntent) -> Unit,
    onOpenTemplate: (templateId: String) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnIntent by rememberUpdatedState(onIntent)
    // After Home's first frame, so the catalog never delays app start.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        currentOnIntent(HomeTemplatesIntent.ScreenShown)
    }
    AnimatedVisibility(state.cards.isNotEmpty(), modifier, enter = fadeIn(tween(MemixMotion.durationPress)), exit = ExitTransition.None) {
        // At large font the cards grow with the text, so a name isn't broken mid-word.
        val posterHeight = MemixSize.homePosterHeight * LocalDensity.current.fontScale.coerceIn(1f, MAX_CARD_GROWTH)
        Column(Modifier.fillMaxWidth().padding(top = MemixSpacing.space6)) {
            Heading(onSeeAll)
            Row(
                Modifier.horizontalScroll(rememberScrollState()).height(IntrinsicSize.Min).padding(horizontal = MemixSpacing.space4),
                horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
            ) {
                state.cards.forEach { card ->
                    key(card.id) {
                        GridCard(
                            card,
                            onOpen = {
                                onIntent(HomeTemplatesIntent.Opened(card))
                                onOpenTemplate(card.id)
                            },
                            // One poster height for both shapes, so a photo template is wider than a video one.
                            Modifier.width(posterHeight * card.posterRatio).fillMaxHeight(),
                            // "Preset" and "Character" would cover a poster this small; the spoken name still says it.
                            showType = false,
                        )
                    }
                }
            }
        }
    }
}

private const val MAX_CARD_GROWTH = 1.6f

// The same heading as Home's "Trending sounds": at a large font See all wraps under it, never cut.
@Composable
private fun Heading(onSeeAll: () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4).defaultMinSize(minHeight = MemixSize.touchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.home_templates_title), MemixTheme.type.title, Modifier.semantics { heading() })
        val spoken = stringResource(Res.string.home_templates_see_all_a11y)
        Button(stringResource(Res.string.home_templates_see_all), onSeeAll, Modifier.semantics { contentDescription = spoken }, variant = ButtonVariant.Quiet)
    }
}
