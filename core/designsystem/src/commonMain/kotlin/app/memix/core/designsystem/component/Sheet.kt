package app.memix.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.DisplayText
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixElevation
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import memix.core.designsystem.generated.resources.Res
import memix.core.designsystem.generated.resources.close
import org.jetbrains.compose.resources.stringResource

/**
 * Bottom sheet over everything, nav included, so place it at the root of the screen tree, and put
 * [coveredByModal] on the content it covers, so TalkBack and the keyboard reach only the sheet while it's open.
 *
 * - **Standard:** closes on its close button, a scrim tap, a drag down, system back and Escape; each calls [onDismiss].
 * - **[blocking]:** for work that must finish or be cancelled, and results the user must acknowledge. No grabber,
 *   close button or drag, and scrim taps do nothing; system back and Escape call [onDismiss], which runs the
 *   screen's cancel or continue action.
 *
 * [heroTitle] sets the title in Anton for sheets that start a flow (Create). With [drawScrim] false the caller draws
 * one [Scrim] for several sheets, so it doesn't blink off and on when one sheet hands over to the next.
 * The sheet grows with its content until its top is `space-10` below the status bar; give the part that should
 * scroll then `Modifier.weight(1f, fill = false)` and a vertical scroll, so the title and bottom button stay put.
 * With [opensAtHalfHeight] (a long list, such as the editor's Meme sounds sheet) it opens no taller than half the
 * window, so the screen's top stays in view, and a drag up on it grows it to the full height. [minOpeningHeight] keeps
 * it from opening lower than a pinned header plus a few rows on a short phone (the sound picker, P3-05); [grow] true
 * grows it to the full height at once (the picker's search field has focus) and it stays grown. [onBack] is what system
 * back and Escape do when that is not closing the sheet.
 */
@Composable
fun Sheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    heroTitle: Boolean = false,
    blocking: Boolean = false,
    drawScrim: Boolean = true,
    opensAtHalfHeight: Boolean = false,
    minOpeningHeight: Dp = 0.dp,
    grow: Boolean = false,
    /** System back and Escape; the close button, a scrim tap and a drag down always call [onDismiss]. A sheet with panes steps back a pane here (P3-05). */
    onBack: () -> Unit = onDismiss,
    /** A control at the start of the title row (the Emojis picker's back arrow, P2-09); the title keeps the rest of the row. */
    titleLeading: (@Composable () -> Unit)? = null,
    /** A control at the end of the title row, before the close button (the sound details' heart, P3-03). */
    titleTrailing: (@Composable () -> Unit)? = null,
    /** How many lines the title may take before an ellipsis; a screen reader still hears all of it. */
    titleMaxLines: Int = Int.MAX_VALUE,
    /** Makes the title focusable and lets the caller move focus to it when the content changes pane (P3-10). */
    titleFocus: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduceMotion = MemixTheme.reduceMotion
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = visible, onBackCompleted = onBack)

    Box(modifier.fillMaxSize()) {
        if (drawScrim) Scrim(visible, onDismiss = if (blocking) null else onDismiss)
        AnimatedVisibility(
            visible,
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = MemixSpacing.space10),
            enter = if (reduceMotion) fadeIn(tween(MemixMotion.durationPress)) else slideInVertically(tween(MemixMotion.durationSheet)) { it },
            exit = if (reduceMotion) fadeOut(tween(MemixMotion.durationPress)) else slideOutVertically(tween(MemixMotion.durationSheet)) { it },
        ) {
            SheetSurface(visible, title, heroTitle, blocking, opensAtHalfHeight, minOpeningHeight, grow, onDismiss, onBack, titleLeading, titleTrailing, titleMaxLines, titleFocus, content)
        }
    }
}

/**
 * The dimmed layer behind a sheet, fading in and out with it. A tap calls [onDismiss], or does nothing when it's
 * null (blocking sheets); either way taps never reach the screen below.
 */
@Composable
fun Scrim(visible: Boolean, onDismiss: (() -> Unit)?, modifier: Modifier = Modifier) {
    val closeLabel = stringResource(Res.string.close)
    AnimatedVisibility(
        visible,
        modifier,
        enter = fadeIn(tween(MemixMotion.durationSheet)),
        exit = fadeOut(tween(MemixMotion.durationSheet)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MemixColors.scrim)
                // A screen reader hears "Close" when a tap closes the sheet, and nothing at all when it doesn't.
                .clearAndSetSemantics {
                    if (onDismiss != null) {
                        contentDescription = closeLabel
                        onClick { onDismiss(); true }
                    }
                }
                .clickable(interactionSource = null, indication = null) { onDismiss?.invoke() },
        )
    }
}

@Composable
private fun SheetSurface(
    visible: Boolean,
    title: String,
    heroTitle: Boolean,
    blocking: Boolean,
    opensAtHalfHeight: Boolean,
    minOpeningHeight: Dp,
    grow: Boolean,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    titleLeading: (@Composable () -> Unit)?,
    titleTrailing: (@Composable () -> Unit)?,
    titleMaxLines: Int,
    titleFocus: FocusRequester?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    var expanded by remember { mutableStateOf(!opensAtHalfHeight) }
    val halfWindowHeight = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height / 2).toDp() }
    LaunchedEffect(grow) { if (grow) expanded = true }
    // Never lower than [minOpeningHeight] while it is open, expanded or not (a filtered list must not shrink it below its rows).
    val heightLimit = Modifier.heightIn(min = minOpeningHeight).then(if (expanded) Modifier else Modifier.heightIn(max = maxOf(halfWindowHeight, minOpeningHeight)))
    val sizeSpec: FiniteAnimationSpec<IntSize> = if (MemixTheme.reduceMotion) snap() else tween(MemixMotion.durationSheet)
    val dismissDistancePx = with(LocalDensity.current) { DismissDistance.toPx() }
    val dismissVelocityPx = with(LocalDensity.current) { DismissVelocityPerSecond.toPx() }
    val focusRequester = remember { FocusRequester() }
    // Focus moves to the sheet itself (no ring is drawn there), so Escape reaches it even after a touch open.
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val dragToDismiss = if (blocking) {
        Modifier
    } else {
        Modifier.draggable(
            rememberDraggableState { delta ->
                // Up grows a half-height sheet to the full height; down follows the finger towards closing.
                if (delta < 0f && !expanded && dragOffset.value == 0f) expanded = true
                scope.launch { dragOffset.snapTo((dragOffset.value + delta).coerceAtLeast(0f)) }
            },
            Orientation.Vertical,
            onDragStopped = { velocity ->
                if (dragOffset.value > dismissDistancePx || velocity > dismissVelocityPx) onDismiss()
                else dragOffset.animateTo(0f, tween(MemixMotion.durationSheet))
            },
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, dragOffset.value.roundToInt()) }
            .then(heightLimit)
            .animateContentSize(sizeSpec)
            .dropShadow(MemixShapes.radiusLgTop, MemixElevation.shadowSheet)
            .clip(MemixShapes.radiusLgTop)
            .background(MemixColors.surface)
            .then(dragToDismiss)
            // The title doubles as the pane title, so a screen reader announces the sheet and each change of its title.
            .semantics { paneTitle = title }
            .focusRequester(focusRequester)
            // Focus stays in the sheet while it's shown; during its exit it may leave, so it can go back to the opener.
            .focusProperties { onExit = { if (visible) cancelFocusChange() } }
            .focusable()
            // The sheet holds focus, so a Back key would otherwise go to the focus system and never close it.
            .onPreviewKeyEvent { event ->
                val closes = event.key == Key.Escape || event.key == Key.Back
                if (closes && event.type == KeyEventType.KeyUp) onBack()
                closes
            }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(start = MemixSpacing.space4, end = MemixSpacing.space4, bottom = MemixSpacing.space6, top = if (blocking) MemixSpacing.space4 else 0.dp),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4),
    ) {
        if (!blocking) Grabber(Modifier.align(Alignment.CenterHorizontally))
        Row(verticalAlignment = Alignment.CenterVertically) {
            titleLeading?.invoke()
            if (heroTitle) DisplayText(title, Modifier.weight(1f)) else Text(title, MemixTheme.type.title, Modifier.weight(1f).then(if (titleFocus != null) Modifier.focusRequester(titleFocus).focusable() else Modifier), maxLines = titleMaxLines, overflow = TextOverflow.Ellipsis)
            titleTrailing?.invoke()
            if (!blocking) CloseButton(onDismiss)
        }
        content()
    }
}

@Composable
private fun Grabber(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = MemixSpacing.space2)
            .size(40.dp, 4.dp)
            .clip(MemixShapes.radiusFull)
            .background(MemixColors.hairline),
    )
}

/** Close button labelled "Close" in the user's language. */
@Composable
fun CloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) =
    CloseButton(stringResource(Res.string.close), onClick, modifier)

@Composable
fun CloseButton(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val container = pressedColor(interactionSource, MemixColors.surface.copy(alpha = 0f), MemixColors.surfaceRaised)
    Box(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusFull)
            .size(MemixSize.touchTarget)
            .clip(MemixShapes.radiusFull)
            .drawBehind { drawRect(container.value) }
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(MemixIcons.Close, contentDescription = null, tint = MemixColors.text)
    }
}

// In dp, so the same drag or flick closes a sheet on every screen density.
private val DismissDistance = 60.dp
private val DismissVelocityPerSecond = 450.dp
