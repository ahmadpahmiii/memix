package app.memix.core.designsystem.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.DrawableResource

/** How a tool looks (`design/system/components/ToolBar/README.md`). */
enum class ToolTone {
    /** `text-secondary`. */
    Default,

    /** Delete: `danger`, always with its word. */
    Danger,

    /** Meme-sound UI (the Meme sounds tool): `primary`. */
    MemeSound,

    /** Its panel or sheet is open: `primary` on a `primary-subtle` highlight. */
    Active,
}

/**
 * One tool: an icon over its label. The label is always its spoken name, so voice control finds it by what's on screen
 * (WCAG 2.2 SC 2.5.3). [clickLabel] adds context after it ("Move here, button, double-tap to move to playhead"). A tool
 * that can't act right now keeps its look; its [onClick] explains why. [focusRequester] lets the caller move focus to
 * it after the bar swaps.
 */
@Immutable
class ToolBarItem(
    val label: String,
    val icon: DrawableResource,
    val onClick: () -> Unit,
    val tone: ToolTone = ToolTone.Default,
    val clickLabel: String? = null,
    val focusRequester: FocusRequester? = null,
    /**
     * Makes the tool a switch (P4-10's Reverse): null for a plain button, else whether it is on. A switch is spoken as "switch, on" or "off" and its
     * [clickLabel] names what the tap does; the visual look is [tone] ([ToolTone.Active] when on), which the caller sets from the same state.
     */
    val switchOn: Boolean? = null,
    /** What the [tone]'s active look says, spoken after the label, on a tool that isn't a switch ("Reversed" on the closed Speed group). */
    val state: String? = null,
)

/** The clip mode's leading button, which closes the clip tools; icon only, so it has a spoken name. */
@Immutable
class ToolBarClose(val contentDescription: String, val onClick: () -> Unit)

/**
 * The editors' bottom tool bar (`design/system/components/ToolBar/README.md`): a `surface` bar at least
 * `toolbar-height` tall under a `hairline`, with [tools] left-aligned in a row that scrolls sideways when they
 * overflow. With [close] it's in clip mode: a 48 dp back button and a divider lead the tools. When [scrollResetKey]
 * changes the row scrolls back to its first tool. A caller that swaps bars keeps the place in its own [scroll]. [leading] is a custom first item of the scrolling row (the beat bar's Tap beat pad, P4-14).
 *
 * Each tool is `tool-item-width` wide with its label in `caption`, never cut; at large font sizes a tool widens only
 * when a word can't break, and the bar grows taller instead of cutting labels.
 */
@Composable
fun ToolBar(tools: ImmutableList<ToolBarItem>, modifier: Modifier = Modifier, close: ToolBarClose? = null, scrollResetKey: Any = Unit, leading: (@Composable () -> Unit)? = null, scroll: ScrollState = rememberScrollState()) {
    // A bar whose tools reorder under the user's finger starts again from its first tool (instant, no animation).
    var shownKey by remember { mutableStateOf(scrollResetKey) }
    LaunchedEffect(scrollResetKey) {
        if (shownKey == scrollResetKey) return@LaunchedEffect
        shownKey = scrollResetKey
        scroll.scrollTo(0)
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = MemixSize.toolbarHeight)
            .background(MemixColors.surface)
            .drawBehind { drawRect(MemixColors.hairline, Offset.Zero, Size(size.width, MemixStroke.strokeHairline.toPx())) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (close != null) {
            IconButton(MemixIcons.ArrowBack, close.contentDescription, close.onClick, Modifier.padding(start = MemixSpacing.space1))
            Box(Modifier.width(MemixStroke.strokeHairline).height(MemixSpacing.space6).background(MemixColors.hairline))
        }
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = MemixSpacing.space1)) {
            leading?.invoke()
            tools.forEach { tool -> ToolButton(tool) }
        }
    }
}

@Composable
private fun ToolButton(tool: ToolBarItem) {
    val interactionSource = remember { MutableInteractionSource() }
    val highlight = if (tool.tone == ToolTone.Active) MemixColors.primarySubtle else Color.Transparent
    // Pressed fills fade in from a see-through copy of the same gray, so the press never passes through black.
    val pressed = pressedColor(interactionSource, MemixColors.surfaceRaised.copy(alpha = 0f), MemixColors.surfaceRaised)
    val tint = toneColor(tool.tone)
    Column(
        Modifier
            .then(tool.focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .focusRing(interactionSource, MemixShapes.radiusMd)
            // `tool-item-width`, wider only when a word of the label can't break at large font sizes.
            .widthIn(min = MemixSize.toolItemWidth)
            .width(IntrinsicSize.Min)
            .heightIn(min = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .drawBehind {
                drawRect(highlight)
                drawRect(pressed.value)
            }
            .clickable(interactionSource, indication = null, role = if (tool.switchOn != null) Role.Switch else Role.Button, onClick = tool.onClick)
            .clearAndSetSemantics {
                contentDescription = tool.label
                role = if (tool.switchOn != null) Role.Switch else Role.Button
                tool.state?.let { stateDescription = it }
                tool.switchOn?.let { toggleableState = if (it) ToggleableState.On else ToggleableState.Off }
                onClick(label = tool.clickLabel) { tool.onClick(); true }
            }
            // `space-2` each side of the widest word, so neighbours never run together at large fonts (P2-08 review, P2).
            .padding(horizontal = MemixSpacing.space2, vertical = MemixSpacing.space2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
    ) {
        Icon(tool.icon, contentDescription = null, tint = tint)
        // Never cut: two lines is the copy budget, not a cap (a three-word label at 200% takes three). Every label keeps
        // room for two, so the icons don't jump between bars with and without a two-line label (P1-09 review, P2).
        Text(tool.label, MemixTheme.type.caption, Modifier.fillMaxWidth(), color = tint, textAlign = TextAlign.Center, minLines = 2)
    }
}

private fun toneColor(tone: ToolTone): Color = when (tone) {
    ToolTone.Default -> MemixColors.textSecondary
    ToolTone.Danger -> MemixColors.danger
    ToolTone.MemeSound, ToolTone.Active -> MemixColors.primary
}

