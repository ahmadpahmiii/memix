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
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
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
import app.memix.core.domain.hub.HubPerson
import app.memix.core.domain.hub.HubPost
import app.memix.core.domain.hub.HubReaction
import app.memix.core.ui.person.Avatar
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_adjectives
import memix.feature.hub.generated.resources.hub_animals
import memix.feature.hub.generated.resources.hub_answer
import memix.feature.hub.generated.resources.hub_answer_to
import memix.feature.hub.generated.resources.hub_answer_to_deleted
import memix.feature.hub.generated.resources.hub_back_a11y
import memix.feature.hub.generated.resources.hub_comments
import memix.feature.hub.generated.resources.hub_comments_a11y
import memix.feature.hub.generated.resources.hub_laugh
import memix.feature.hub.generated.resources.hub_love
import memix.feature.hub.generated.resources.hub_make_mine
import memix.feature.hub.generated.resources.hub_make_version
import memix.feature.hub.generated.resources.hub_make_version_busy
import memix.feature.hub.generated.resources.hub_meme_a11y
import memix.feature.hub.generated.resources.hub_meme_words_a11y
import memix.feature.hub.generated.resources.hub_more_a11y
import memix.feature.hub.generated.resources.hub_name
import memix.feature.hub.generated.resources.hub_open_a11y
import memix.feature.hub.generated.resources.hub_react_title
import memix.feature.hub.generated.resources.hub_reactions_a11y
import memix.feature.hub.generated.resources.hub_sad
import memix.feature.hub.generated.resources.hub_share
import memix.feature.hub.generated.resources.hub_time_days
import memix.feature.hub.generated.resources.hub_time_hours
import memix.feature.hub.generated.resources.hub_time_minutes
import memix.feature.hub.generated.resources.hub_time_now
import memix.feature.hub.generated.resources.hub_time_yesterday
import memix.feature.hub.generated.resources.hub_version_of
import memix.feature.hub.generated.resources.hub_version_of_deleted
import memix.feature.hub.generated.resources.hub_wow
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

/** Their username, or the made-up name of whoever has none (yet). */
@Composable
internal fun nameOf(name: HubName, person: HubPerson?): String = person?.username ?: nameOf(name)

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
    val name = nameOf(post.name, post.person)
    return if (post.words.isBlank()) stringResource(Res.string.hub_meme_a11y, name) else stringResource(Res.string.hub_meme_words_a11y, name, post.words)
}

@Composable
internal fun HubTopBar(title: String, onBack: (() -> Unit)?, action: (@Composable () -> Unit)? = null) {
    // At large font the action goes under the title, so neither is broken in the middle of a word.
    FlowRow(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = MemixSize.navRowHeight).padding(horizontal = MemixSpacing.space1),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // A tab has nowhere to go back to, and the large title of the other tabs.
            if (onBack != null) IconButton(MemixIcons.ArrowBack, stringResource(Res.string.hub_back_a11y), onBack)
            Text(title, if (onBack == null) MemixTheme.type.titleL else MemixTheme.type.title, Modifier.padding(horizontal = if (onBack == null) MemixSpacing.space3 else MemixSpacing.space2).semantics { heading() })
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
 * One meme of a list with who made it and what can be done with it (spec L-73 → The card). [onOpen] opens its own screen; [onOpenParent] opens the meme this one is a version of
 * or answers.
 */
@Composable
internal fun HubCard(card: HubPostUi, busy: Boolean, onOpen: () -> Unit, onOpenParent: (String) -> Unit, onAction: (HubAction) -> Unit, modifier: Modifier = Modifier) {
    val post = card.post
    val shareLabel = stringResource(Res.string.hub_share)
    Column(modifier.fillMaxWidth()) {
        CardHeader(card, onOpenParent, onMore = { onAction(HubAction.More(HubSubject.Meme(post), card.isMine)) })
        Meme(card, onOpen, onLaugh = { if (card.reaction == null) onAction(HubAction.React(post, HubReaction.LAUGH)) })
        // At large font the button goes under the icons.
        FlowRow(
            Modifier.fillMaxWidth().padding(start = MemixSpacing.space2, end = MemixSpacing.space4, top = MemixSpacing.space1),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ReactButton(card, onReact = { onAction(HubAction.React(post, it)) }, onChoose = { onAction(HubAction.ChooseReaction(post)) })
                CommentsButton(post.comments, onOpen)
                IconButton(MemixIcons.Share, shareLabel, { onAction(HubAction.Share(post, shareLabel)) })
            }
            if (post.allowsVersions) MakeVersionButton(Res.string.hub_make_mine, busy, ButtonVariant.Secondary, Modifier.padding(start = MemixSpacing.space2)) { onAction(HubAction.MakeVersion(post)) }
        }
    }
}

/**
 * The meme on its own screen (spec L-74): all four reactions with their numbers, and one blue button: Make my version, or Answer with a meme when it has none. [video] is what
 * plays in the place of the picture; null for a photo.
 */
@Composable
internal fun HubPostHeader(card: HubPostUi, busy: Boolean, onOpenParent: (String) -> Unit, onAction: (HubAction) -> Unit, video: (@Composable BoxScope.() -> Unit)?) {
    val post = card.post
    val shareLabel = stringResource(Res.string.hub_share)
    Column(Modifier.fillMaxWidth()) {
        CardHeader(card, onOpenParent, onMore = { onAction(HubAction.More(HubSubject.Meme(post), card.isMine)) })
        if (video == null) {
            Meme(card, onOpen = null, onLaugh = { if (card.reaction == null) onAction(HubAction.React(post, HubReaction.LAUGH)) })
        } else {
            Box(Modifier.fillMaxWidth().aspectRatio(post.ratio().coerceAtLeast(POST_MIN_RATIO)).background(MemixColors.stage), contentAlignment = Alignment.Center, content = video)
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space2, vertical = MemixSpacing.space1), itemVerticalAlignment = Alignment.CenterVertically) {
            HubReaction.entries.forEach { kind ->
                ReactionButton(kind, chosen = card.reaction == kind, count = card.reactions[kind] ?: 0, onClick = { onAction(HubAction.React(post, kind.takeIf { card.reaction != kind })) })
            }
            IconButton(MemixIcons.Share, shareLabel, { onAction(HubAction.Share(post, shareLabel)) })
        }
        Column(Modifier.padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            if (post.allowsVersions) MakeVersionButton(Res.string.hub_make_version, busy, ButtonVariant.Primary, Modifier.fillMaxWidth()) { onAction(HubAction.MakeVersion(post)) }
            Button(stringResource(Res.string.hub_answer), { onAction(HubAction.Answer(post)) }, Modifier.fillMaxWidth(), if (post.allowsVersions) ButtonVariant.Secondary else ButtonVariant.Primary)
        }
    }
}

internal fun HubPost.ratio(): Float = widthPx.toFloat() / heightPx

@Composable
private fun MakeVersionButton(label: StringResource, busy: Boolean, variant: ButtonVariant, modifier: Modifier, onClick: () -> Unit) =
    Button(stringResource(if (busy) Res.string.hub_make_version_busy else label), onClick, modifier, variant, busy = busy)

@Composable
private fun CardHeader(card: HubPostUi, onOpenParent: (String) -> Unit, onMore: () -> Unit) {
    val name = nameOf(card.post.name, card.post.person)
    Row(
        Modifier.fillMaxWidth().padding(start = MemixSpacing.space4, end = MemixSpacing.space1),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, card.post.person?.photoUrl)
        Column(Modifier.weight(1f).padding(vertical = MemixSpacing.space2)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(name, MemixTheme.type.bodyStrong)
                Text(timeOf(card.time), MemixTheme.type.label, color = MemixColors.textSecondary)
            }
            if (card.post.isVersion || card.post.isAnswer) MadeFrom(card.post, onOpenParent)
        }
        IconButton(MemixIcons.More, stringResource(Res.string.hub_more_a11y, name), onMore, tint = MemixColors.textSecondary)
    }
}

@Composable
private fun MadeFrom(post: HubPost, onOpenParent: (String) -> Unit) {
    val parentId = post.parentId
    val parentName = post.parentName
    if (parentId == null || parentName == null) return Text(stringResource(if (post.isAnswer) Res.string.hub_answer_to_deleted else Res.string.hub_version_of_deleted), MemixTheme.type.label, color = MemixColors.textSecondary)
    val interactionSource = remember { MutableInteractionSource() }
    val color by pressedColor(interactionSource, MemixColors.primary, MemixColors.primaryPressed)
    Box(
        Modifier
            .focusRing(interactionSource, MemixShapes.radiusSm)
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clickable(interactionSource, indication = null, role = Role.Button) { onOpenParent(parentId) },
        contentAlignment = Alignment.CenterStart,
    ) { Text(stringResource(if (post.isAnswer) Res.string.hub_answer_to else Res.string.hub_version_of, nameOf(parentName, post.parentPerson)), MemixTheme.type.label, color = color) }
}

@Composable
private fun Meme(card: HubPostUi, onOpen: (() -> Unit)?, onLaugh: () -> Unit) {
    val post = card.post
    val spoken = spokenMeme(post)
    val ratio = post.ratio().coerceAtLeast(if (onOpen == null) POST_MIN_RATIO else CARD_MIN_RATIO)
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
    ) {
        MemePicture(post.pictureUrl, Modifier.fillMaxSize())
        if (post.isVideo) VideoMark(Modifier.align(Alignment.Center))
    }
}

/** Says that a picture is out of a video: nothing plays by itself in a list. */
@Composable
internal fun VideoMark(modifier: Modifier = Modifier) = Box(modifier.size(MemixSize.touchTarget).clip(MemixShapes.radiusFull).background(MemixColors.scrim), contentAlignment = Alignment.Center) {
    Icon(MemixIcons.Play, contentDescription = null, tint = MemixColors.text)
}

internal fun HubReaction.icon(filled: Boolean): DrawableResource = when (this) {
    HubReaction.LAUGH -> if (filled) MemixIcons.LaughFilled else MemixIcons.Laugh
    HubReaction.LOVE -> if (filled) MemixIcons.HeartFilled else MemixIcons.Heart
    HubReaction.WOW -> if (filled) MemixIcons.WowFilled else MemixIcons.Wow
    HubReaction.SAD -> if (filled) MemixIcons.SadFilled else MemixIcons.Sad
}

internal fun HubReaction.label(): StringResource = when (this) {
    HubReaction.LAUGH -> Res.string.hub_laugh
    HubReaction.LOVE -> Res.string.hub_love
    HubReaction.WOW -> Res.string.hub_wow
    HubReaction.SAD -> Res.string.hub_sad
}

/**
 * The reaction on a card: a tap laughs, or takes back what the user chose before; a long press lets them choose among the four, which screen readers get as an action. The number
 * counts every reaction and shows from 1.
 */
@Composable
private fun ReactButton(card: HubPostUi, onReact: (HubReaction?) -> Unit, onChoose: () -> Unit) {
    val mine = card.reaction
    val total = card.reactionCount
    val spokenCount = if (total > 0) pluralStringResource(Res.plurals.hub_reactions_a11y, total, total) else null
    val label = stringResource((mine ?: HubReaction.LAUGH).label())
    val chooseLabel = stringResource(Res.string.hub_react_title)
    val haptics = LocalHapticFeedback.current
    val toggle = { onReact(if (mine == null) HubReaction.LAUGH else null) }
    CountRow(
        Modifier.clearAndSetSemantics {
            contentDescription = listOfNotNull(label, spokenCount).joinToString(", ")
            role = Role.Checkbox
            toggleableState = if (mine != null) ToggleableState.On else ToggleableState.Off
            onClick { toggle(); true }
            customActions = listOf(CustomAccessibilityAction(chooseLabel) { onChoose(); true })
        },
        onClick = toggle,
        onLongClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onChoose()
        },
    ) {
        ReactionIcon(mine ?: HubReaction.LAUGH, chosen = mine != null)
        if (total > 0) Text(total.toString(), MemixTheme.type.bodyStrong)
    }
}

/** One of the four on the post's own screen. */
@Composable
private fun ReactionButton(kind: HubReaction, chosen: Boolean, count: Int, onClick: () -> Unit) {
    val spoken = listOfNotNull(stringResource(kind.label()), if (count > 0) count.toString() else null).joinToString(", ")
    CountRow(
        Modifier.clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Checkbox
            toggleableState = if (chosen) ToggleableState.On else ToggleableState.Off
            onClick { onClick(); true }
        },
        onClick = onClick,
    ) {
        ReactionIcon(kind, chosen)
        if (count > 0) Text(count.toString(), MemixTheme.type.bodyStrong)
    }
}

/** Fills white with a small bounce and a light tick when it is chosen. */
@Composable
private fun ReactionIcon(kind: HubReaction, chosen: Boolean) {
    val haptics = LocalHapticFeedback.current
    val scale = remember { Animatable(1f) }
    val reduceMotion by rememberUpdatedState(MemixTheme.reduceMotion)
    // Only a change on screen moves it, not a card that scrolls in.
    var shown by remember { mutableStateOf(chosen) }
    LaunchedEffect(chosen) {
        if (shown == chosen) return@LaunchedEffect
        shown = chosen
        if (!chosen || reduceMotion) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        scale.snapTo(BOUNCE_FROM)
        scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
    }
    Icon(
        kind.icon(chosen),
        contentDescription = null,
        modifier = Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        tint = if (chosen) MemixColors.selection else MemixColors.text,
    )
}

private const val BOUNCE_FROM = 0.6f

/** Opens the post, where its comments are; the number shows from 1. */
@Composable
private fun CommentsButton(count: Int, onClick: () -> Unit) {
    val spoken = if (count > 0) pluralStringResource(Res.plurals.hub_comments_a11y, count, count) else stringResource(Res.string.hub_comments)
    CountRow(
        Modifier.clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Button
            onClick { onClick(); true }
        },
        onClick,
    ) {
        Icon(MemixIcons.Bubble, contentDescription = null, tint = MemixColors.text)
        if (count > 0) Text(count.toString(), MemixTheme.type.bodyStrong)
    }
}

@Composable
private fun CountRow(modifier: Modifier, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val container by pressedColor(interactionSource, MemixColors.surfaceRaised.copy(alpha = 0f), MemixColors.surfaceRaised)
    Row(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .defaultMinSize(minWidth = MemixSize.touchTarget, minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .background(container)
            .combinedClickable(interactionSource, indication = null, hapticFeedbackEnabled = false, onLongClick = onLongClick, onClick = onClick)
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
