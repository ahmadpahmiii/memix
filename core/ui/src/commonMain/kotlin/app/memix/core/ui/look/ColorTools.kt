package app.memix.core.ui.look

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.Chip
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.Swatch
import app.memix.core.designsystem.component.Tabs
import app.memix.core.designsystem.focusRing
import app.memix.core.model.project.AdjustPart
import app.memix.core.model.project.BandShift
import app.memix.core.model.project.ColorBand
import app.memix.core.model.project.CurveChannel
import app.memix.core.model.project.ImageAdjust
import app.memix.core.model.project.ToneCurves
import app.memix.core.model.project.ToneZone
import app.memix.core.model.project.WheelShift
import app.memix.core.model.project.smoothCurve
import app.memix.core.model.project.valueOf
import app.memix.core.model.project.with
import app.memix.core.ui.panels.bleedPastPanelPadding
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.adjust_auto
import memix.core.ui.generated.resources.adjust_blacks
import memix.core.ui.generated.resources.adjust_brightness
import memix.core.ui.generated.resources.adjust_contrast
import memix.core.ui.generated.resources.adjust_fade
import memix.core.ui.generated.resources.adjust_highlights
import memix.core.ui.generated.resources.adjust_midtones
import memix.core.ui.generated.resources.adjust_saturation
import memix.core.ui.generated.resources.adjust_shadows
import memix.core.ui.generated.resources.adjust_sharpen
import memix.core.ui.generated.resources.adjust_tint
import memix.core.ui.generated.resources.adjust_vibrance
import memix.core.ui.generated.resources.adjust_vignette
import memix.core.ui.generated.resources.adjust_warmth
import memix.core.ui.generated.resources.adjust_whites
import memix.core.ui.generated.resources.color_blue
import memix.core.ui.generated.resources.color_compare
import memix.core.ui.generated.resources.color_green
import memix.core.ui.generated.resources.color_light_blue
import memix.core.ui.generated.resources.color_orange
import memix.core.ui.generated.resources.color_pink
import memix.core.ui.generated.resources.color_purple
import memix.core.ui.generated.resources.color_red
import memix.core.ui.generated.resources.color_tab_changed
import memix.core.ui.generated.resources.color_tab_curve
import memix.core.ui.generated.resources.color_tab_mix
import memix.core.ui.generated.resources.color_tab_wheels
import memix.core.ui.generated.resources.color_yellow
import memix.core.ui.generated.resources.curve_all
import memix.core.ui.generated.resources.edit_photo_reset
import memix.core.ui.generated.resources.edit_photo_tab_adjust
import memix.core.ui.generated.resources.edit_photo_tab_filters
import memix.core.ui.generated.resources.mix_hue
import memix.core.ui.generated.resources.mix_lightness
import memix.core.ui.generated.resources.wheel_more_blue
import memix.core.ui.generated.resources.wheel_more_green
import memix.core.ui.generated.resources.wheel_more_red
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/*
 * The color tabs of both editors (L-19 to L-21, spec docs/ux/specs/L-19-color.md). Each takes the whole [ImageAdjust] and reports the whole
 * changed one: live while a finger moves (`onChange`), and once when it lets go (`onEnd`).
 */

/** The panel's tabs: Filters, Adjust, Color mix, Curve, Wheels, then [extra] (the photo editor's Deep-fry). A tab in [changed] has something set on it and carries a dot. */
@Composable
fun ColorTabs(selected: Int, changed: Set<Int>, onSelect: (Int) -> Unit, extra: List<String> = emptyList()) {
    val labels = listOf(Res.string.edit_photo_tab_filters, Res.string.edit_photo_tab_adjust, Res.string.color_tab_mix, Res.string.color_tab_curve, Res.string.color_tab_wheels).map { stringResource(it) } + extra
    val spoken = labels.associateWith { stringResource(Res.string.color_tab_changed, it) }
    Tabs(labels, selected, onSelect, Modifier.fillMaxWidth().bleedPastPanelPadding(), contentPadding = MemixSpacing.space4, markedTabs = changed, markedName = { spoken.getValue(it) })
}

/** The Adjust tab: one slider for the picked tool, and the tools as chips under it. A tool that is set shows its value while another is picked. Auto waits for the picture ([canAuto]). */
@Composable
fun AdjustTools(adjust: ImageAdjust, onChange: (ImageAdjust) -> Unit, onEnd: () -> Unit, canAuto: Boolean, onAuto: () -> Unit) {
    var part by remember { mutableStateOf(AdjustPart.BRIGHTNESS) }
    PartTools(AdjustPart.entries, part, { part = it }, { it.label }, { it.range }, adjust::valueOf, { onChange(adjust.with(part, it)) }, onEnd) {
        Button(stringResource(Res.string.adjust_auto), onAuto, busy = !canAuto, singleLineLabel = true)
    }
}

/** One slider, for [part], over a row of chips, one for each of [parts] with the value it has when it isn't 0; [first] stands before the chips. */
@Composable
fun <T> PartTools(
    parts: List<T>,
    part: T,
    onPart: (T) -> Unit,
    label: (T) -> StringResource,
    range: (T) -> ClosedFloatingPointRange<Float>,
    valueOf: (T) -> Float,
    onChange: (Float) -> Unit,
    onEnd: () -> Unit,
    first: @Composable () -> Unit = {},
) {
    ToolSlider(stringResource(label(part)), valueOf(part), range(part), onChange, onEnd)
    Row(Modifier.fillMaxWidth().bleedPastPanelPadding().horizontalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4), Arrangement.spacedBy(MemixSpacing.space2), Alignment.CenterVertically) {
        first()
        Row(Modifier.selectableGroup(), Arrangement.spacedBy(MemixSpacing.space2)) {
            for (tool in parts) {
                val name = stringResource(label(tool))
                val value = valueOf(tool)
                val shown = if (value == 0f || tool == part) name else "$name ${signedText(value, bipolar = range(tool).start < 0f)}"
                Chip(shown, tool == part, { onPart(tool) })
            }
        }
    }
}

/** The Color mix tab: pick one of eight colors, then change only that color. */
@Composable
fun ColorMixTools(adjust: ImageAdjust, onChange: (ImageAdjust) -> Unit, onEnd: () -> Unit) {
    var band by remember { mutableStateOf(ColorBand.RED) }
    val shift = adjust.grade.shiftOf(band)
    fun change(to: BandShift) = onChange(adjust.copy(grade = adjust.grade.withShift(band, to)))
    // The swatches carry their own space around them: with this much more, the first lines up with the labels and the last one looks cut, so the row reads as scrolling.
    Row(Modifier.fillMaxWidth().bleedPastPanelPadding().horizontalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space2).selectableGroup()) {
        for (choice in ColorBand.entries) Swatch(colorOfHue(choice.hueDegrees), stringResource(choice.label), choice == band, { band = choice })
    }
    ToolSlider(stringResource(Res.string.mix_hue), shift.hue, BIPOLAR, { change(shift.copy(hue = it)) }, onEnd)
    ToolSlider(stringResource(Res.string.adjust_saturation), shift.saturation, BIPOLAR, { change(shift.copy(saturation = it)) }, onEnd)
    ToolSlider(stringResource(Res.string.mix_lightness), shift.lightness, BIPOLAR, { change(shift.copy(lightness = it)) }, onEnd)
}

@Composable
private fun <T> ChipRow(choices: List<T>, chosen: T, label: (T) -> StringResource, onChoose: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().bleedPastPanelPadding().horizontalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4).selectableGroup(),
        Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        for (choice in choices) Chip(stringResource(label(choice)), choice == chosen, { onChoose(choice) })
    }
}

/** The Curve tab: five points from dark (left) to bright (right). Each owns a fifth of the width, so a finger anywhere above or below a point moves it. */
@Composable
fun CurveTools(adjust: ImageAdjust, onChange: (ImageAdjust) -> Unit, onEnd: () -> Unit) {
    var channel by remember { mutableStateOf(CurveChannel.ALL) }
    val curves = adjust.grade.curves
    val heights = curves.of(channel)
    val line = remember(heights) { smoothCurve(heights, CURVE_STEPS) }
    val color = channel.band?.let { colorOfHue(it.hueDegrees) } ?: MemixColors.selection
    fun move(point: Int, to: Float) = onChange(adjust.copy(grade = adjust.grade.copy(curves = curves.with(channel, heights.mapIndexed { i, height -> if (i == point) to.coerceIn(0f, 1f) else height }))))
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        ChipRow(CurveChannel.entries, channel, { it.label }) { channel = it }
        Row(Modifier.fillMaxWidth().height(MemixSize.curveGraphHeight).clip(MemixShapes.radiusMd).drawBehind { drawCurve(heights, line, color) }) {
            heights.forEachIndexed { point, height ->
                CurvePoint(
                    name = "${stringResource(channel.label)}, ${stringResource(POINT_LABELS[point])}",
                    height = height,
                    straight = ToneCurves.STRAIGHT[point],
                    onMove = { move(point, it) },
                    onEnd = onEnd,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun CurvePoint(name: String, height: Float, straight: Float, onMove: (Float) -> Unit, onEnd: () -> Unit, modifier: Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val current by rememberUpdatedState(height)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnEnd by rememberUpdatedState(onEnd)
    fun step(up: Boolean) {
        currentOnMove(current + if (up) SLIDER_STEP else -SLIDER_STEP)
        currentOnEnd()
    }
    Box(
        modifier
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .focusable(interactionSource = interactionSource)
            .onKeyEvent { event ->
                val up = event.key == Key.DirectionUp
                if (event.type != KeyEventType.KeyDown || (!up && event.key != Key.DirectionDown)) return@onKeyEvent false
                step(up)
                true
            }
            .semantics {
                contentDescription = name
                stateDescription = percentText(height)
                progressBarRangeInfo = ProgressBarRangeInfo(height, 0f..1f)
                setProgress { target ->
                    step(up = target > current)
                    true
                }
            }
            .pointerInput(straight) {
                detectTapGestures(onDoubleTap = {
                    currentOnMove(straight)
                    currentOnEnd()
                })
            }
            .pointerInput(Unit) {
                // Counted from where the drag began, so a fast finger isn't outrun by the redraw.
                var at = 0f
                detectVerticalDragGestures(onDragStart = { at = current }, onDragEnd = { currentOnEnd() }, onDragCancel = { currentOnEnd() }) { change, dragged ->
                    change.consume()
                    at -= dragged / (size.height - 2 * CURVE_INSET.toPx())
                    currentOnMove(at)
                }
            },
    )
}

private fun DrawScope.drawCurve(heights: List<Float>, line: FloatArray, color: Color) {
    drawRect(MemixColors.canvas)
    val inset = CURVE_INSET.toPx()
    val column = size.width / heights.size
    val plotWidth = size.width - column
    fun place(x: Float, height: Float) = Offset(column / 2 + x * plotWidth, inset + (1f - height) * (size.height - 2 * inset))
    val hairline = MemixStroke.strokeHairline.toPx()
    for (i in heights.indices) {
        val at = i / (heights.size - 1f)
        drawLine(MemixColors.hairline, place(at, 0f), place(at, 1f), hairline)
        drawLine(MemixColors.hairline, place(0f, at), place(1f, at), hairline)
    }
    drawLine(MemixColors.textMuted, place(0f, 0f), place(1f, 1f), hairline)
    val path = Path()
    line.forEachIndexed { i, height -> place(i / (line.size - 1f), height).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
    drawPath(path, color, style = Stroke(MemixStroke.strokeSelection.toPx()))
    heights.forEachIndexed { i, height -> drawCircle(MemixColors.selection, MemixSpacing.space2.toPx(), place(i / (heights.size - 1f), height)) }
}

/** The Wheels tab: for the dark, middle or bright parts, drag toward a color, and one slider for how bright they are. */
@Composable
fun WheelTools(adjust: ImageAdjust, onChange: (ImageAdjust) -> Unit, onEnd: () -> Unit) {
    var zone by remember { mutableStateOf(ToneZone.SHADOWS) }
    val wheels = adjust.grade.wheels
    val shift = wheels.of(zone)
    fun change(to: WheelShift) = onChange(adjust.copy(grade = adjust.grade.copy(wheels = wheels.with(zone, to))))
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        ChipRow(ToneZone.entries, zone, { it.label }) { zone = it }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(MemixSpacing.space4), Alignment.CenterVertically) {
            ColorWheel(stringResource(zone.label), shift, { change(it) }, onEnd)
            Box(Modifier.weight(1f)) { ToolSlider(stringResource(Res.string.adjust_brightness), shift.level, BIPOLAR, { change(shift.copy(level = it)) }, onEnd) }
        }
    }
}

@Composable
private fun ColorWheel(name: String, shift: WheelShift, onMove: (WheelShift) -> Unit, onEnd: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val current by rememberUpdatedState(shift)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnEnd by rememberUpdatedState(onEnd)
    fun moveTo(x: Float, y: Float) {
        val far = max(1f, hypot(x, y))
        currentOnMove(current.copy(x = x / far, y = y / far))
    }
    fun step(turns: Float): Boolean {
        moveTo(current.x + SLIDER_STEP * cos(turns * FULL_TURN), current.y + SLIDER_STEP * sin(turns * FULL_TURN))
        currentOnEnd()
        return true
    }
    fun center() {
        currentOnMove(current.copy(x = 0f, y = 0f))
        currentOnEnd()
    }
    // A finger drags; a screen reader and a keyboard step toward one color at a time.
    val reset = stringResource(Res.string.edit_photo_reset)
    val far = hypot(shift.x, shift.y)
    val spoken = if (far == 0f) percentText(0f) else "${stringResource(bandToward(shift).label)} ${percentText(far)}"
    val steps = listOf(Res.string.wheel_more_red to 0f, Res.string.wheel_more_green to 1f / 3, Res.string.wheel_more_blue to 2f / 3).map { (label, turns) -> stringResource(label) to turns }
    Box(
        Modifier
            .size(MemixSize.wheelSize)
            .focusRing(interactionSource, MemixShapes.radiusFull)
            .focusable(interactionSource = interactionSource)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> step(0f)
                    Key.DirectionUp -> step(0.25f)
                    Key.DirectionLeft -> step(0.5f)
                    Key.DirectionDown -> step(0.75f)
                    else -> false
                }
            }
            .semantics {
                contentDescription = name
                stateDescription = spoken
                customActions = steps.map { (label, turns) -> CustomAccessibilityAction(label) { step(turns) } } +
                    CustomAccessibilityAction(reset) {
                        center()
                        true
                    }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { center() })
            }
            .pointerInput(Unit) {
                var at = Offset.Zero
                detectDragGestures(onDragStart = { at = Offset(current.x, current.y) }, onDragEnd = { currentOnEnd() }, onDragCancel = { currentOnEnd() }) { change, dragged ->
                    change.consume()
                    val radius = size.width / 2f - WHEEL_RING.toPx() - MemixSpacing.space2.toPx()
                    at += Offset(dragged.x, -dragged.y) / radius
                    moveTo(at.x, at.y)
                }
            }
            .drawBehind {
                val ring = WHEEL_RING.toPx()
                val handle = MemixSpacing.space2.toPx()
                val hairline = MemixStroke.strokeHairline.toPx()
                val inner = size.width / 2 - ring
                drawCircle(MemixColors.canvas, inner)
                // The ring shows the colors themselves (content, like a swatch), so it is the one sweep of color in the panel.
                drawCircle(Brush.sweepGradient(WHEEL_COLORS), size.width / 2 - ring / 2, style = Stroke(ring))
                drawLine(MemixColors.hairline, Offset(center.x - inner, center.y), Offset(center.x + inner, center.y), hairline)
                drawLine(MemixColors.hairline, Offset(center.x, center.y - inner), Offset(center.x, center.y + inner), hairline)
                drawCircle(MemixColors.selection, handle, center + Offset(shift.x, -shift.y) * (inner - handle))
            },
    )
}

// The named color the wheel's handle is nearest to: right is red (0 degrees), and the angle grows toward green.
private fun bandToward(shift: WheelShift): ColorBand {
    val degrees = atan2(shift.y, shift.x) * FULL_CIRCLE / FULL_TURN
    return ColorBand.entries.minBy { band -> abs((degrees - band.hueDegrees).mod(FULL_CIRCLE).let { if (it > FULL_CIRCLE / 2) FULL_CIRCLE - it else it }) }
}

/**
 * Hold it to see the picture without any color edit; a screen reader's double tap switches it on and off instead. The panel owns [on],
 * because an edit and closing the panel end it too.
 */
@Composable
fun CompareButton(on: Boolean, name: String = stringResource(Res.string.color_compare), onCompare: (Boolean) -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val currentOnCompare by rememberUpdatedState(onCompare)
    Box(
        Modifier
            .size(MemixSize.touchTarget)
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .clip(MemixShapes.radiusMd)
            .drawBehind { if (on) drawRect(MemixColors.hairline) }
            .focusable(interactionSource = interactionSource)
            .onKeyEvent { event ->
                if (event.key != Key.Spacebar && event.key != Key.Enter) return@onKeyEvent false
                currentOnCompare(event.type == KeyEventType.KeyDown)
                true
            }
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(on)
                contentDescription = name
                onClick {
                    currentOnCompare(!on)
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    currentOnCompare(true)
                    tryAwaitRelease()
                    currentOnCompare(false)
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(MemixIcons.Compare, contentDescription = null, tint = MemixColors.text)
    }
}

/** A slider from -100 or 0 to 100 that rests at 0. */
@Composable
fun ToolSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onEnd: () -> Unit) {
    val bipolar = range.start < 0f
    Slider(
        label = label,
        value = value,
        onValueChange = onChange,
        valueText = signedText(value, bipolar),
        valueRange = range,
        defaultValue = 0f,
        step = SLIDER_STEP,
        onValueChangeFinished = onEnd,
        snapValue = 0f,
        snapDistance = SNAP_DISTANCE,
        origin = if (bipolar) 0f else null,
    )
}

private val AdjustPart.label: StringResource
    get() = when (this) {
        AdjustPart.BRIGHTNESS -> Res.string.adjust_brightness
        AdjustPart.CONTRAST -> Res.string.adjust_contrast
        AdjustPart.HIGHLIGHTS -> Res.string.adjust_highlights
        AdjustPart.SHADOWS -> Res.string.adjust_shadows
        AdjustPart.WHITES -> Res.string.adjust_whites
        AdjustPart.BLACKS -> Res.string.adjust_blacks
        AdjustPart.SATURATION -> Res.string.adjust_saturation
        AdjustPart.VIBRANCE -> Res.string.adjust_vibrance
        AdjustPart.WARMTH -> Res.string.adjust_warmth
        AdjustPart.TINT -> Res.string.adjust_tint
        AdjustPart.FADE -> Res.string.adjust_fade
        AdjustPart.SHARPEN -> Res.string.adjust_sharpen
        AdjustPart.VIGNETTE -> Res.string.adjust_vignette
    }

private val ColorBand.label: StringResource
    get() = when (this) {
        ColorBand.RED -> Res.string.color_red
        ColorBand.ORANGE -> Res.string.color_orange
        ColorBand.YELLOW -> Res.string.color_yellow
        ColorBand.GREEN -> Res.string.color_green
        ColorBand.AQUA -> Res.string.color_light_blue
        ColorBand.BLUE -> Res.string.color_blue
        ColorBand.PURPLE -> Res.string.color_purple
        ColorBand.PINK -> Res.string.color_pink
    }

private val CurveChannel.band: ColorBand?
    get() = when (this) {
        CurveChannel.ALL -> null
        CurveChannel.RED -> ColorBand.RED
        CurveChannel.GREEN -> ColorBand.GREEN
        CurveChannel.BLUE -> ColorBand.BLUE
    }

private val CurveChannel.label: StringResource get() = band?.label ?: Res.string.curve_all

private val ToneZone.label: StringResource
    get() = when (this) {
        ToneZone.SHADOWS -> Res.string.adjust_shadows
        ToneZone.MIDTONES -> Res.string.adjust_midtones
        ToneZone.HIGHLIGHTS -> Res.string.adjust_highlights
    }

private val POINT_LABELS = listOf(Res.string.adjust_blacks, Res.string.adjust_shadows, Res.string.adjust_midtones, Res.string.adjust_highlights, Res.string.adjust_whites)

// The color a tool acts on, shown as itself: content, like the caption palette, not a chrome token.
private fun colorOfHue(degrees: Float) = Color.hsl(degrees, 0.85f, 0.6f)

// Clockwise from red at the right, so green and blue lie where [WheelShift] puts them.
private val WHEEL_COLORS = (0..6).map { colorOfHue((6 - it) * 60f) }

private val BIPOLAR = -1f..1f
private val CURVE_INSET = MemixSpacing.space3
private val WHEEL_RING = MemixSpacing.space2
private const val CURVE_STEPS = 65
private const val FULL_TURN = (2 * PI).toFloat()
private const val FULL_CIRCLE = 360f
