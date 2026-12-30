package app.memix.feature.hub

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import app.memix.core.domain.drafts.EditedTime
import app.memix.core.domain.hub.HubName
import app.memix.core.domain.hub.HubPost
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_adjectives
import memix.feature.hub.generated.resources.hub_animals
import memix.feature.hub.generated.resources.hub_back_a11y
import memix.feature.hub.generated.resources.hub_laugh
import memix.feature.hub.generated.resources.hub_laughs_a11y
import memix.feature.hub.generated.resources.hub_make_mine
import memix.feature.hub.generated.resources.hub_make_version
import memix.feature.hub.generated.resources.hub_make_version_busy
import memix.feature.hub.generated.resources.hub_meme_a11y
import memix.feature.hub.generated.resources.hub_meme_words_a11y
import memix.feature.hub.generated.resources.hub_more_a11y
import memix.feature.hub.generated.resources.hub_name
import memix.feature.hub.generated.resources.hub_open_a11y
import memix.feature.hub.generated.resources.hub_share
import memix.feature.hub.generated.resources.hub_time_days
import memix.feature.hub.generated.resources.hub_time_hours
import memix.feature.hub.generated.resources.hub_time_minutes
import memix.feature.hub.generated.resources.hub_time_now
import memix.feature.hub.generated.resources.hub_time_yesterday
import memix.feature.hub.generated.resources.hub_version_of
import memix.feature.hub.generated.resources.hub_version_of_deleted
import memix.feature.hub.generated.resources.hub_versions_a11y
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** In a list nothing is taller than 4:5; a longer meme is shown whole, smaller, on the stage black. On its own screen it may be nearly as tall as the phone. */
internal const val CARD_MIN_RATIO = 0.8f
internal const val POST_MIN_RATIO = 0.5f

/** "Sleepy Koala 42" in the app's language. */
@Composable
internal fun nameOf(name: HubName): String =
    stringResource(Res.string.hub_name, stringArrayResource(Res.array.hub_adjectives).getOrElse(name.adjective) { "" }, stringArrayResource(Res.array.hub_animals).getOrElse(name.animal) { "" }, name.number).trim()

@Composable
internal fun timeOf(time: EditedTime): String = when (time) {
    EditedTime.JustNow -> stringResource(Res.string.hub_time_now)
    is EditedTime.MinutesAgo -> stringResource(Res.string.hub_time_minutes, time.minutes)
    is EditedTime.HoursAgo -> stringResource(Res.string.hub_time_hours, time.hours)
    EditedTime.Yesterday -> stringResource(Res.string.hub_time_yesterday)
    is EditedTime.DaysAgo -> stringResource(Res.string.hub_time_days, time.days)
    is EditedTime.OnDate -> time.date
}

/** What a screen reader says for the picture: who made it and the joke itself. */
@Composable
internal fun spokenMeme(post: HubPost): String {
    val name = nameOf(post.name)
    return if (post.words.isBlank()) stringResource(Res.string.hub_meme_a11y, name) else stringResource(Res.string.hub_meme_words_a11y, name, post.words)
}

@Composable
internal fun HubTopBar(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    // At large font the action goes under the title, so neither is broken in the middle of a word.
    FlowRow(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = MemixSize.navRowHeight).padding(horizontal = MemixSpacing.space1),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(MemixIcons.ArrowBack, stringResource(Res.string.hub_back_a11y), onBack)
            Text(title, MemixTheme.type.title, Modifier.padding(horizontal = MemixSpacing.space2).semantics { heading() })
        }
        action?.invoke()
    }
}

/** The picture at [url], whole, never cut: the words at its edges are the joke. While it loads the black behind it shows. */
@Composable
internal fun MemePicture(url: String?, modifier: Modifier = Modifier) {
    if (url == null) return
    val context = LocalPlatformContext.current
    val request = remember(url, context) { ImageRequest.Builder(context).data(url).memoryCacheKey(url).crossfade(MemixMotion.durationPress).build() }
    AsyncImage(request, contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit)
}

/**
 * One meme with who made it and what can be done with it (spec L-73 → The card). [onOpen] opens its own screen; null when this is that screen, where Make my version is the
 * blue button. [onOpenParent] opens the meme this one is a version of.
 */
@Composable
internal fun HubCard(
    card: HubPostUi,
    busy: Boolean,
    onOpen: (() -> Unit)?,
    onOpenParent: (String) -> Unit,
    onAction: (HubAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val post = card.post
    val shareLabel = stringResource(Res.string.hub_share)
    Column(modifier.fillMaxWidth()) {
        CardHeader(card, onOpenParent, onMore = { onAction(HubAction.More(post, card.isMine)) })
        Meme(card, onOpen, onLaugh = { if (!card.laughed) onAction(HubAction.Laugh(post, laughs = true)) })
        // At large font the button goes under the icons.
        FlowRow(
            Modifier.fillMaxWidth().padding(start = MemixSpacing.space2, end = MemixSpacing.space4, top = MemixSpacing.space1),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LaughButton(card.laughed, card.laughs) { onAction(HubAction.Laugh(post, it)) }
                if (post.versions > 0) {
                    val spoken = pluralStringResource(Res.plurals.hub_versions_a11y, post.versions, post.versions)
                    CountButton(MemixIcons.Versions, post.versions, spoken, onOpen)
                }
                IconButton(MemixIcons.Share, shareLabel, { onAction(HubAction.Share(post, shareLabel)) })
            }
            if (post.allowsVersions && onOpen != null) MakeVersionButton(Res.string.hub_make_mine, busy, ButtonVariant.Secondary, Modifier.padding(start = MemixSpacing.space2)) { onAction(HubAction.MakeVersion(post)) }
        }
        if (post.allowsVersions && onOpen == null) {
            MakeVersionButton(Res.string.hub_make_version, busy, ButtonVariant.Primary, Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2)) { onAction(HubAction.MakeVersion(post)) }
        }
    }
}

@Composable
private fun MakeVersionButton(label: StringResource, busy: Boolean, variant: ButtonVariant, modifier: Modifier, onClick: () -> Unit) =
    Button(stringResource(if (busy) Res.string.hub_make_version_busy else label), onClick, modifier, variant, busy = busy)

@Composable
private fun CardHeader(card: HubPostUi, onOpenParent: (String) -> Unit, onMore: () -> Unit) {
    val name = nameOf(card.post.name)
    Row(Modifier.fillMaxWidth().padding(start = MemixSpacing.space4, end = MemixSpacing.space1), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = MemixSpacing.space2)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(name, MemixTheme.type.bodyStrong)
                Text(timeOf(card.time), MemixTheme.type.label, color = MemixColors.textSecondary)
            }
            if (card.post.isVersion) VersionOf(card.post, onOpenParent)
        }
        IconButton(MemixIcons.More, stringResource(Res.string.hub_more_a11y, name), onMore, tint = MemixColors.textSecondary)
    }
}

@Composable
private fun VersionOf(post: HubPost, onOpenParent: (String) -> Unit) {
    val parentId = post.parentId
    val parentName = post.parentName
    if (parentId == null || parentName == null) return Text(stringResource(Res.string.hub_version_of_deleted), MemixTheme.type.label, color = MemixColors.textSecondary)
    val interactionSource = remember { MutableInteractionSource() }
    val color by pressedColor(interactionSource, MemixColors.primary, MemixColors.primaryPressed)
    Box(
        Modifier
            .focusRing(interactionSource, MemixShapes.radiusSm)
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clickable(interactionSource, indication = null, role = Role.Button) { onOpenParent(parentId) },
        contentAlignment = Alignment.CenterStart,
    ) { Text(stringResource(Res.string.hub_version_of, nameOf(parentName)), MemixTheme.type.label, color = color) }
}

@Composable
private fun Meme(card: HubPostUi, onOpen: (() -> Unit)?, onLaugh: () -> Unit) {
    val post = card.post
    val spoken = spokenMeme(post)
    val ratio = (post.widthPx.toFloat() / post.heightPx).coerceAtLeast(if (onOpen == null) POST_MIN_RATIO else CARD_MIN_RATIO)
    // Two taps laugh; the button under the picture does the same, so nobody needs to know.
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .background(MemixColors.stage)
            .combinedClickable(interactionSource = null, indication = null, onClickLabel = onOpen?.let { stringResource(Res.string.hub_open_a11y) }, onDoubleClick = onLaugh) { onOpen?.invoke() }
            .clearAndSetSemantics {
                contentDescription = spoken
                if (onOpen != null) onClick { onOpen(); true }
            },
    ) { MemePicture(post.pictureUrl, Modifier.fillMaxSize()) }
}

/** The laugh: a tap fills it white with a small bounce and a light tick; a second tap takes it back. The number shows from 1. */
@Composable
internal fun LaughButton(laughed: Boolean, laughs: Int, onLaugh: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val scale = remember { Animatable(1f) }
    val reduceMotion by rememberUpdatedState(MemixTheme.reduceMotion)
    // Only a change on screen moves it, not a card that scrolls in.
    var shown by remember { mutableStateOf(laughed) }
    LaunchedEffect(laughed) {
        if (shown == laughed) return@LaunchedEffect
        shown = laughed
        if (!laughed || reduceMotion) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        scale.snapTo(BOUNCE_FROM)
        scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
    }
    val laughLabel = stringResource(Res.string.hub_laugh)
    val count = if (laughs > 0) pluralStringResource(Res.plurals.hub_laughs_a11y, laughs, laughs) else null
    CountRow(
        Modifier.clearAndSetSemantics {
            contentDescription = listOfNotNull(laughLabel, count).joinToString(", ")
            role = Role.Checkbox
            toggleableState = if (laughed) ToggleableState.On else ToggleableState.Off
            onClick { onLaugh(!laughed); true }
        },
        onClick = { onLaugh(!laughed) },
    ) {
        Icon(
            if (laughed) MemixIcons.LaughFilled else MemixIcons.Laugh,
            contentDescription = null,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
            tint = if (laughed) MemixColors.selection else MemixColors.text,
        )
        if (laughs > 0) Text(laughs.toString(), MemixTheme.type.bodyStrong)
    }
}

private const val BOUNCE_FROM = 0.6f

/** An icon and its number; [onClick] null: only the number, nothing to tap. */
@Composable
private fun CountButton(icon: DrawableResource, count: Int, spoken: String, onClick: (() -> Unit)?) = CountRow(
    Modifier.clearAndSetSemantics {
        contentDescription = spoken
        if (onClick != null) {
            role = Role.Button
            onClick { onClick(); true }
        }
    },
    onClick,
) {
    Icon(icon, contentDescription = null, tint = MemixColors.text)
    Text(count.toString(), MemixTheme.type.bodyStrong)
}

@Composable
private fun CountRow(modifier: Modifier, onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val container by pressedColor(interactionSource, MemixColors.surfaceRaised.copy(alpha = 0f), MemixColors.surfaceRaised)
    Row(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .defaultMinSize(minWidth = MemixSize.touchTarget, minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .background(container)
            .then(if (onClick == null) Modifier else Modifier.clickable(interactionSource, indication = null, onClick = onClick))
            .padding(horizontal = MemixSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** A quiet gray place where a card is coming. */
@Composable
internal fun PlaceholderCard(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        Box(Modifier.padding(horizontal = MemixSpacing.space4).size(MemixSize.homePosterHeight, MemixSpacing.space4).clip(MemixShapes.radiusSm).background(MemixColors.surface))
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MemixColors.surface))
    }
}
