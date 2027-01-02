package app.memix.feature.videoeditor.timeline

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.component.waveformDisplayLevel
import app.memix.core.domain.project.LaneTarget
import app.memix.core.domain.project.TrimEdge
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.MediaRef
import app.memix.feature.videoeditor.speedText
import app.memix.feature.videoeditor.KeyframeBarUi
import app.memix.feature.videoeditor.KeyframeMarkerUi
import app.memix.core.model.project.TrackKind
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Draws the timeline (spec docs/ux/specs/P1-05-timeline.md): the ruler, the lanes with their items and thumbnail
 * strips, the selection and the playhead. Each draw call takes the playhead and the scale as plain values, read by
 * the caller inside its draw block, so a scroll frame redraws without recomposing. Only items and tiles near the
 * screen are drawn, found by binary search on start time.
 *
 * Text is measured once and cached here (labels per item, ruler labels per time), so a scroll frame measures
 * nothing new; only a label that is being cut by the screen edge is re-measured, in `space-2` steps.
 */
@Stable
internal class TimelinePainter(
    private val textMeasurer: TextMeasurer,
    private val labelStyle: TextStyle,
    private val rulerStyle: TextStyle,
    private val originalAudioLabel: String,
    private val voiceoverLabel: String,
    private val unnamedMySoundLabel: String,
    /** The word on a sticker's lane item (P4-12a). */
    private val stickerLabel: String,
    /** The names of the effects this build draws, by effect id (P4-06). */
    private val effectNames: Map<String, String>,
    private val missingFileLabel: String,
    /** The app's language, for catalog titles that come in every language. */
    private val languageCode: String,
    /** The marks of the retime chip that are drawn, not written (P4-10). */
    private val retimeIcons: RetimeIcons,
    /** The `animate` glyph of a caption's animation cue (P4-11). */
    private val animateIcon: Painter,
    density: Density,
) {
    private val gapPx = with(density) { MemixSpacing.space1.toPx() }
    private val minItemWidthPx = with(density) { MemixSize.playheadWidth.toPx() }
    private val cornerPx = with(density) { MemixShapes.radiusSm.topStart.toPx(Size.Unspecified, density) }
    private val labelPaddingPx = with(density) { MemixSpacing.space2.toPx() }
    private val outlineGapPx = with(density) { MemixStroke.strokeHairline.toPx() }
    private val outlineWidthPx = with(density) { MemixStroke.strokeSelection.toPx() }
    private val handleWidthPx = with(density) { MemixSize.trimHandleWidth.toPx() }
    private val majorTickPx = with(density) { MemixSpacing.space2.toPx() }
    private val tickWidthPx = with(density) { MemixStroke.strokeHairline.toPx() }
    private val rulerLabelInsetPx = with(density) { MemixSpacing.space1.toPx() }
    private val playheadWidthPx = with(density) { MemixSize.playheadWidth.toPx() }
    private val playheadHeadPx = with(density) { MemixSize.playheadHeadSize.toPx() }
    private val badgeInsetPx = with(density) { MemixSpacing.space1.toPx() }
    private val badgeMinMarginPx = with(density) { MemixSpacing.space2.toPx() }
    private val handleTargetPx = with(density) { MemixSize.touchTarget.toPx() }
    private val barWidthPx = with(density) { MemixSize.waveformBarWidth.toPx() }
    private val barPitchPx = with(density) { (MemixSize.waveformBarWidth + MemixSize.waveformBarGap).toPx() }
    private val barInsetPx = with(density) { MemixSpacing.space1.toPx() }
    private val labelPatchPx = with(density) { MemixSpacing.space1.toPx() }

    /** Thumbnail tiles are squares the main clip's height. */
    val tileSizePx: Int = with(density) { MemixSize.trackHeightVideo.roundToPx() }

    /** An overlay clip's tiles are squares `track-height` tall (28 dp, spec P4-01b → Overlay lanes): the main strip's pictures, drawn smaller. */
    val overlayTileSizePx: Int = with(density) { MemixSize.trackHeight.roundToPx() }

    private val markerSizePx = with(density) { MemixSize.keyframeMarkerSize.toPx() }
    private val markerSelectedSizePx = with(density) { MemixSize.keyframeMarkerSizeSelected.toPx() }
    private val beatMarkerPx = with(density) { MemixSize.beatMarkerSize.toPx() }
    private val beatMarkerSelectedPx = with(density) { MemixSize.beatMarkerSizeSelected.toPx() }
    private val markerBandPx = with(density) { MemixSize.trackHeight.toPx() }
    private val markerLinePx = with(density) { MemixStroke.strokeHairline.toPx() }
    private val badgeMinClipWidthPx = with(density) { MemixSpacing.space8.toPx() }

    // 56 dp: a 40 dp main clip holds the duration badge, a gap and the chip (spec P4-09 → The retime chip).
    private val retimeMinClipWidthPx = with(density) { (MemixSpacing.space8 + MemixSpacing.space6).toPx() }
    private val animationCueMinWidthPx = retimeMinClipWidthPx
    private val animationCueTint = ColorFilter.tint(MemixColors.onTrack)
    private val textIconTint = ColorFilter.tint(MemixColors.text)
    private val retimeLabels = HashMap<Float, TextLayoutResult>()
    private val cueSizePx = with(density) { MemixSize.badge.toPx() }
    private val cueIconPx = with(density) { MemixSize.iconSmall.toPx() }
    private val retimeIconPx = cueIconPx
    private val cueCorner = CornerRadius(cornerPx)
    private val diamondPath = Path()
    private val beatPath = Path()
    private val itemPath = Path()
    private val place = ItemPlace()
    private val layerPaint = Paint()
    private val outlineStroke = Stroke(outlineWidthPx)
    private val itemLabels = HashMap<String, CachedLabel>()
    private val rulerLabels = HashMap<Long, TextLayoutResult>()
    private var rulerLabelsStepUs = 0L

    // ---- Ruler --------------------------------------------------------------------------------------------------

    /**
     * Ticks and labels for the time on screen. [labelSpacingPx] is the widest label plus `space-4`: the step is the
     * smallest on the ladder that keeps labels that far apart. Minor ticks closer than `space-2` are left out.
     */
    fun DrawScope.drawRuler(playheadUs: Long, pxPerUs: Float, labelSpacingPx: Float) {
        if (pxPerUs <= 0f) return
        val centerPx = size.width / 2
        val step = rulerStepFor(pxPerUs, labelSpacingPx)
        // Only a handful of labels are on screen; scrolling through an hour must not keep all of them.
        if (step.labelEveryUs != rulerLabelsStepUs || rulerLabels.size > MAX_CACHED_RULER_LABELS) {
            rulerLabels.clear()
            rulerLabelsStepUs = step.labelEveryUs
        }
        val minorEveryUs = step.labelEveryUs / step.minorTicks
        val tickEveryUs = if (minorEveryUs * pxPerUs >= majorTickPx) minorEveryUs else step.labelEveryUs
        // A label that starts just left of the screen still shows its end.
        val firstUs = max(0L, timeAt(-labelSpacingPx, playheadUs, centerPx, pxPerUs))
        val lastUs = timeAt(size.width, playheadUs, centerPx, pxPerUs)
        var tickUs = (firstUs + tickEveryUs - 1) / tickEveryUs * tickEveryUs
        while (tickUs <= lastUs) {
            val x = xOf(tickUs, playheadUs, centerPx, pxPerUs)
            val isMajor = tickUs % step.labelEveryUs == 0L
            val tickHeightPx = if (isMajor) majorTickPx else majorTickPx / 2
            drawLine(MemixColors.textMuted, Offset(x, size.height - tickHeightPx), Offset(x, size.height), tickWidthPx)
            if (isMajor) drawText(rulerLabelLayout(tickUs), color = MemixColors.textMuted, topLeft = Offset(x + rulerLabelInsetPx, rulerLabelInsetPx))
            tickUs += tickEveryUs
        }
    }

    /**
     * The beat markers (P4-14) on the ruler: a solid triangle pointing down, standing on the ruler's baseline, `text-secondary`; the selected one ([selectedUs]) is
     * larger and white, so selection is never color alone. Only those on screen are drawn.
     */
    fun DrawScope.drawBeatMarkers(markersUs: List<Long>, selectedUs: Long?, playheadUs: Long, pxPerUs: Float) {
        if (pxPerUs <= 0f || markersUs.isEmpty()) return
        val centerPx = size.width / 2
        val firstUs = timeAt(-beatMarkerSelectedPx, playheadUs, centerPx, pxPerUs)
        val lastUs = timeAt(size.width + beatMarkerSelectedPx, playheadUs, centerPx, pxPerUs)
        for (timeUs in markersUs) {
            if (timeUs < firstUs || timeUs > lastUs) continue
            val selected = timeUs == selectedUs
            val width = if (selected) beatMarkerSelectedPx else beatMarkerPx
            val height = width * BEAT_MARKER_HEIGHT_SHARE
            val x = xOf(timeUs, playheadUs, centerPx, pxPerUs)
            beatPath.reset()
            beatPath.moveTo(x - width / 2, size.height - height)
            beatPath.lineTo(x + width / 2, size.height - height)
            beatPath.lineTo(x, size.height)
            beatPath.close()
            drawPath(beatPath, if (selected) MemixColors.selection else MemixColors.textSecondary)
        }
    }

    /** While the beat bar is open: a `stroke-hairline` line down the lanes at each marker, behind the items, so they can be lined up by eye (P4-14). */
    fun DrawScope.drawBeatLines(markersUs: List<Long>, playheadUs: Long, pxPerUs: Float, bottomPx: Float) {
        if (pxPerUs <= 0f) return
        val centerPx = size.width / 2
        val firstUs = timeAt(0f, playheadUs, centerPx, pxPerUs)
        val lastUs = timeAt(size.width, playheadUs, centerPx, pxPerUs)
        for (timeUs in markersUs) {
            if (timeUs < firstUs || timeUs > lastUs) continue
            val x = xOf(timeUs, playheadUs, centerPx, pxPerUs)
            drawLine(MemixColors.hairline, Offset(x, 0f), Offset(x, bottomPx), tickWidthPx)
        }
    }

    private fun rulerLabelLayout(timeUs: Long): TextLayoutResult =
        rulerLabels.getOrPut(timeUs) { textMeasurer.measure(rulerLabel(timeUs), rulerStyle, softWrap = false, maxLines = 1) }

    // ---- Lanes --------------------------------------------------------------------------------------------------

    /**
     * Bands, items, strips, washes and labels of every row, for the time on screen plus one tile on each side. An item
     * being trimmed ([trim]) is drawn last, at its dragged size, so on the main track it covers a neighbor it overlaps;
     * an item being moved ([move]) is drawn last too, on the lane it would land on, with the selection outline. Rows
     * slide to their new places when a lane comes or goes ([EditMotion.laneShiftPx]). In reorder mode
     * ([hideMainClips]) the main clips are left to [drawReorder].
     */
    fun DrawScope.drawLanes(
        timeline: TimelineUi,
        lanes: LaneLayout,
        playheadUs: Long,
        pxPerUs: Float,
        thumbnails: TimelineThumbnails?,
        waveforms: TimelineWaveforms?,
        missingSources: Set<MediaRef>,
        trim: TrimDrag?,
        move: MoveDrag?,
        motion: EditMotion,
        hideMainClips: Boolean,
    ) {
        if (pxPerUs <= 0f) return
        val centerPx = size.width / 2
        val zeroX = xOf(0, playheadUs, centerPx, pxPerUs)
        val endX = xOf(timeline.lengthUs, playheadUs, centerPx, pxPerUs)
        place.set(playheadUs, centerPx, pxPerUs, endX, timeline.lengthUs, thumbnails, waveforms, missingSources)
        val draggedId = trim?.item?.id ?: move?.item?.id
        for (rowIndex in lanes.rows.indices) {
            val row = lanes.rows[rowIndex]
            if (hideMainClips && row.track.kind == TrackKind.MAIN_VIDEO) continue
            val shiftPx = motion.laneShiftPx(row.track.id)
            if (shiftPx == 0f) {
                drawRow(row, draggedId, zeroX, endX, motion)
            } else {
                translate(top = shiftPx) { drawRow(row, draggedId, zeroX, endX, motion) }
            }
        }
        if (trim != null) drawItem(trim.row, trim.item, trim.startUs, trim.endUs, trim.trimInUs, trim.trimOutUs, place)
        if (move != null) {
            // Over the add row, the lane the drop will make shows under the carried sound (spec P1-05 → Add a meme sound).
            if (move.laneTarget == LaneTarget.NewLane && timeline.lengthUs > 0) drawBand(move.row, zeroX, endX)
            drawItem(move.row, move.item, move.startUs, move.endUs, move.item.trimInUs, move.item.trimOutUs, place)
            drawSelection(move.startUs, move.endUs, move.row, playheadUs, pxPerUs, badge = null, alpha = 1f, withHandles = false)
        }
    }

    // One row's band and its items on screen, except the one being dragged ([draggedId]).
    private fun DrawScope.drawRow(row: LaneRow, draggedId: String?, zeroX: Float, endX: Float, motion: EditMotion) {
        if (row.track.kind != TrackKind.MAIN_VIDEO && place.lengthUs > 0) drawBand(row, zeroX, endX)
        val isMain = row.track.kind == TrackKind.MAIN_VIDEO
        val windowStartUs = timeAt(-tileSizePx.toFloat(), place.playheadUs, place.centerPx, place.pxPerUs)
        val windowEndUs = timeAt(size.width + tileSizePx, place.playheadUs, place.centerPx, place.pxPerUs)
        row.track.forEachItemBetween(windowStartUs, windowEndUs) { item ->
            if (item.id == draggedId) return@forEachItemBetween
            val startUs = if (isMain) motion.startUsOf(item) else item.startUs
            drawLandingItem(row, item, startUs, startUs + item.durationUs, place, motion)
        }
    }

    /** What every item of this frame is drawn against; one holder, refilled each frame, so drawing allocates nothing. */
    private class ItemPlace {
        var playheadUs = 0L
        var centerPx = 0f
        var pxPerUs = 0f
        var endX = 0f
        var lengthUs = 0L
        var thumbnails: TimelineThumbnails? = null
        var waveforms: TimelineWaveforms? = null
        var missingSources: Set<MediaRef> = emptySet()

        fun set(playheadUs: Long, centerPx: Float, pxPerUs: Float, endX: Float, lengthUs: Long, thumbnails: TimelineThumbnails?, waveforms: TimelineWaveforms?, missing: Set<MediaRef>) {
            this.playheadUs = playheadUs
            this.centerPx = centerPx
            this.pxPerUs = pxPerUs
            this.endX = endX
            this.lengthUs = lengthUs
            this.thumbnails = thumbnails
            this.waveforms = waveforms
            this.missingSources = missing
        }
    }

    /**
     * An item at [startUs]..[endUs]; one that just landed bonks (or fades in, with reduce motion) around its center. Its
     * height scales by the bonk and its width grows by the same pixels (never by more than the bonk's own scale), so a
     * long clip swells a few dp at each end instead of 12% of its width over its neighbors.
     */
    private fun DrawScope.drawLandingItem(row: LaneRow, item: ItemUi, startUs: Long, endUs: Long, place: ItemPlace, motion: EditMotion) {
        if (item.id !in motion.landedItemIds) return drawItem(row, item, startUs, endUs, item.trimInUs, item.trimOutUs, place)
        val left = xOf(startUs, place.playheadUs, place.centerPx, place.pxPerUs)
        val right = left + widthPx(endUs - startUs, place.pxPerUs)
        val scale = motion.bonkScale.value
        val scaleX = min(scale, 1f + (scale - 1f) * row.itemHeightPx / max(right - left, 1f))
        val alpha = motion.bonkAlpha.value
        withTransform({ scale(scaleX, scale, Offset((left + right) / 2, row.itemTopPx + row.itemHeightPx / 2)) }) {
            if (alpha >= 1f) return@withTransform drawItem(row, item, startUs, endUs, item.trimInUs, item.trimOutUs, place)
            layerPaint.alpha = alpha
            drawContext.canvas.saveLayer(Rect(left, row.itemTopPx, right, row.itemTopPx + row.itemHeightPx), layerPaint)
            drawItem(row, item, startUs, endUs, item.trimInUs, item.trimOutUs, place)
            drawContext.canvas.restore()
        }
    }

    /** One item from [startUs] to [endUs] (its own times, or a trim's), showing its source from [trimInUs]. */
    private fun DrawScope.drawItem(row: LaneRow, item: ItemUi, startUs: Long, endUs: Long, trimInUs: Long, trimOutUs: Long, place: ItemPlace) {
        val left = xOf(startUs, place.playheadUs, place.centerPx, place.pxPerUs)
        val right = left + widthPx(endUs - startUs, place.pxPerUs)
        val pastEnd = endUs > place.lengthUs
        when (row.track.kind) {
            TrackKind.MAIN_VIDEO -> drawStrip(item, row, left, right, trimInUs, trimOutUs, place, tileSizePx)
            // Thumbnails and no label; the part past the end of the video is washed (spec P4-01b → Overlay lanes).
            TrackKind.OVERLAY -> {
                drawStrip(item, row, left, right, trimInUs, trimOutUs, place, overlayTileSizePx)
                if (pastEnd) drawPastEndWash(row, left, right, place.endX)
            }
            TrackKind.TEXT, TrackKind.STICKER, TrackKind.MEME_SOUND, TrackKind.AUDIO, TrackKind.EFFECT -> {
                val color = trackColorOf(row.track.kind)
                drawItemBody(row, left, right, color)
                // With bars, the label sits on a solid patch of the clip's color and no bar runs behind it (spec P3-09); the patch is under the wash.
                val hasPatch = item.sound != null && measureLabelPatch(item, row, left, right)
                val hasBars = drawWaveform(row, item, startUs, endUs, trimInUs, left, right, place, skipPatch = hasPatch)
                if (hasBars && hasPatch) drawRoundRect(color, Offset(patchLeft, patchTop), Size(patchRight - patchLeft, patchHeight), CornerRadius(cornerPx))
                if (pastEnd) drawPastEndWash(row, left, right, place.endX)
                // The label is cut before the badge (spec P4-02b).
                // and before the animation cue, which sits left of the badge (spec P4-11 → Tokens and icons).
                val badgeLeft = if (item.keyframeCount > 0 && right - left >= badgeMinClipWidthPx) right - 2 * (markerSizePx + 2 * markerLinePx) * HALF_DIAGONAL - badgeInsetPx else right
                val hasCue = item.animation != null && right - left >= animationCueMinWidthPx
                val labelRight = if (hasCue) badgeLeft - cueIconPx - 2 * badgeInsetPx else badgeLeft
                labelOf(item)?.let { drawItemLabel(item.id, it, row, left, labelRight, place.endX, MemixColors.onTrack) }
                if (hasCue) drawAnimationCue(row, badgeLeft)
            }
        }
        drawKeyframeBadge(row, item, left, right)
        drawRetimeChip(row, item, left, right)
        drawCutOutChip(row, item, left, right)
    }

    private fun DrawScope.drawBand(row: LaneRow, zeroX: Float, endX: Float) {
        val left = max(zeroX, 0f)
        val right = min(endX, size.width)
        if (right <= left) return
        drawRect(MemixColors.surface, Offset(left, row.itemTopPx), Size(right - left, row.itemHeightPx))
    }

    /** Duration × scale minus the `space-1` gap at its end, but never thinner than the playhead. */
    fun itemWidthPx(item: ItemUi, pxPerUs: Float): Float = widthPx(item.durationUs, pxPerUs)

    private fun widthPx(durationUs: Long, pxPerUs: Float): Float = max(durationUs * pxPerUs - gapPx, minItemWidthPx)

    /**
     * The trim handle of the selected item ([startUs]..[endUs]) under [x] on screen, or null. Each target is
     * `touch-target` wide and reaches outward from its edge, so even a thin item keeps its body free to tap; only
     * where the screen edge cuts the outward side off does the target move inward (spec P1-06 → Trim → Targets).
     * The caller checks that the touch is in the item's row.
     */
    fun trimHandleAt(startUs: Long, endUs: Long, x: Float, playheadUs: Long, pxPerUs: Float, widthPx: Float): TrimEdge? {
        if (pxPerUs <= 0f) return null
        val left = xOf(startUs, playheadUs, widthPx / 2, pxPerUs)
        val right = left + widthPx(endUs - startUs, pxPerUs)
        val startTargetLeft = (left - handleTargetPx).coerceAtLeast(0f)
        val endTargetLeft = right.coerceAtMost(widthPx - handleTargetPx)
        val onStart = x >= startTargetLeft && x <= startTargetLeft + handleTargetPx
        val onEnd = x >= endTargetLeft && x <= endTargetLeft + handleTargetPx
        return when {
            onStart && onEnd -> if (x - left < right - x) TrimEdge.START else TrimEdge.END
            onStart -> TrimEdge.START
            onEnd -> TrimEdge.END
            else -> null
        }
    }

    /** The item drawn under [x] in [row] (the later one where two overlap, as it's drawn on top), or null. */
    fun itemAt(row: LaneRow, x: Float, playheadUs: Long, centerPx: Float, pxPerUs: Float): ItemUi? {
        if (pxPerUs <= 0f) return null
        val timeUs = timeAt(x, playheadUs, centerPx, pxPerUs)
        // An item thinner than its minimum width can be hit just after its end.
        val reachUs = (minItemWidthPx / pxPerUs).toLong() + 1
        var hit: ItemUi? = null
        row.track.forEachItemBetween(timeUs - reachUs, timeUs) { item ->
            val left = xOf(item.startUs, playheadUs, centerPx, pxPerUs)
            if (x >= left && x <= left + itemWidthPx(item, pxPerUs)) hit = item
        }
        return hit
    }

    private fun DrawScope.drawItemBody(row: LaneRow, left: Float, right: Float, color: Color) {
        drawRoundRect(color, Offset(left, row.itemTopPx), Size(right - left, row.itemHeightPx), CornerRadius(cornerPx))
    }

    /**
     * The bars of a sound clip (spec P3-09 → Waveforms on the timeline): one every 4 dp, centered on the clip's midline, in `on-track`
     * at `waveform-clip-opacity`, as tall as the loudest peak of the stretch the bar covers times the clip's volume and its fades.
     * [trimInUs] is where the drawn clip starts in the file, so a trim being dragged moves the bars with its edge. Only the bars in
     * view are drawn, each a few reads of the peaks; nothing is allocated. Returns whether it drew (the peaks have arrived), so the
     * label knows to sit on its patch. They fade in over 120 ms when the peaks arrive.
     */
    private fun DrawScope.drawWaveform(row: LaneRow, item: ItemUi, startUs: Long, endUs: Long, trimInUs: Long, left: Float, right: Float, place: ItemPlace, skipPatch: Boolean): Boolean {
        val sound = item.sound ?: return false
        val waveforms = place.waveforms ?: return false
        val peaks = waveforms.peaksOf(sound.source) ?: return false
        val arrival = waveforms.arrivedAt(sound.source)?.let { (it.elapsedNow().inWholeMilliseconds.toFloat() / MemixMotion.durationPress).coerceIn(0f, 1f) } ?: 1f
        val visibleLeft = max(left, 0f)
        val visibleRight = min(right, size.width)
        if (visibleRight <= visibleLeft) return true
        val firstBar = floor((visibleLeft - left) / barPitchPx).toInt().coerceAtLeast(0)
        val lastBar = ceil((visibleRight - left) / barPitchPx).toInt()
        val color = MemixColors.onTrack.copy(alpha = MemixSize.waveformClipOpacity * arrival)
        val maxHeightPx = row.itemHeightPx - 2 * barInsetPx
        val midY = row.itemTopPx + row.itemHeightPx / 2
        val usPerBar = barPitchPx / place.pxPerUs
        val clipLengthUs = endUs - startUs
        // The fades a slider is dragging to, before they are committed (P3-09).
        val live = waveforms.liveFades?.takeIf { it.itemId == item.id }
        val fadeInUs = live?.fadeInUs ?: sound.fadeInUs
        val fadeOutUs = live?.fadeOutUs ?: sound.fadeOutUs
        for (bar in firstBar until lastBar) {
            val x = left + bar * barPitchPx
            if (x >= right) break
            if (skipPatch && x + barWidthPx > patchLeft && x < patchRight) continue
            val relativeUs = (bar * usPerBar).toLong()
            // The stretch of the file this bar covers: the timeline's time at the clip's speed.
            val fromUs = trimInUs + (relativeUs * sound.speed).toLong()
            val toUs = trimInUs + ((relativeUs + usPerBar) * sound.speed).toLong()
            val level = waveformDisplayLevel(peaks.peakBetween(fromUs, toUs))
            val fade = fadeGain(relativeUs + (usPerBar / 2).toLong(), clipLengthUs, fadeInUs, fadeOutUs)
            val height = (level * sound.volume * fade * maxHeightPx).coerceIn(barWidthPx, maxHeightPx)
            drawRoundRect(color, Offset(x, midY - height / 2), Size(barWidthPx, height), CornerRadius(barWidthPx / 2))
        }
        return true
    }

    // Where the label's patch goes, measured into the fields below (no allocation per frame); false when the item has no label that fits.
    private var patchLeft = 0f
    private var patchRight = 0f
    private var patchTop = 0f
    private var patchHeight = 0f

    private fun measureLabelPatch(item: ItemUi, row: LaneRow, left: Float, right: Float): Boolean {
        val text = labelOf(item) ?: return false
        val labelLeft = max(left, 0f) + labelPaddingPx
        val layout = labelLayout(item.id, text, right - labelPaddingPx - labelLeft) ?: return false
        patchLeft = labelLeft - labelPatchPx
        patchRight = labelLeft + layout.size.width + labelPatchPx
        patchHeight = layout.size.height.toFloat()
        patchTop = row.itemTopPx + (row.itemHeightPx - patchHeight) / 2
        return true
    }

    /** 0 to 1: how loud a clip [clipLengthUs] long is [relativeUs] after its start, under a fade in and a fade out (a fade shortens the bars toward the edge). */
    private fun fadeGain(relativeUs: Long, clipLengthUs: Long, fadeInUs: Long, fadeOutUs: Long): Float {
        val fadingIn = if (fadeInUs > 0 && relativeUs < fadeInUs) relativeUs.toFloat() / fadeInUs else 1f
        val untilEndUs = clipLengthUs - relativeUs
        val fadingOut = if (fadeOutUs > 0 && untilEndUs < fadeOutUs) untilEndUs.coerceAtLeast(0).toFloat() / fadeOutUs else 1f
        return min(fadingIn, fadingOut)
    }

    /** The part after the end of the video, washed with `scrim`: it doesn't play or export. */
    private fun DrawScope.drawPastEndWash(row: LaneRow, left: Float, right: Float, endX: Float) {
        val washLeft = max(left, endX)
        if (washLeft >= right) return
        clipPath(itemShape(left, row.itemTopPx, right, row.itemTopPx + row.itemHeightPx)) {
            drawRect(MemixColors.scrim, Offset(washLeft, row.itemTopPx), Size(right - washLeft, row.itemHeightPx))
        }
    }

    /**
     * A main clip: `track-video` with its thumbnail tiles, or "File missing" when its file is gone. Each tile shows
     * the frame at its own start (see [tileSourceTimeUs]); until it arrives, the nearest tile already in memory
     * stands in, and the exact one fades in over it in 120 ms.
     */
    private fun DrawScope.drawStrip(item: ItemUi, row: LaneRow, left: Float, right: Float, trimInUs: Long, trimOutUs: Long, place: ItemPlace, tileEdgePx: Int) {
        val top = row.itemTopPx
        val media = item.media
        val thumbnails = place.thumbnails
        val pxPerUs = place.pxPerUs
        if (media != null && media in place.missingSources) {
            drawItemBody(row, left, right, MemixColors.trackVideo)
            drawItemLabel(item.id, missingFileLabel, row, left, right, endX = Float.MAX_VALUE, MemixColors.text)
            return
        }
        clipPath(itemShape(left, top, right, top + row.itemHeightPx)) {
            drawRect(MemixColors.trackVideo, Offset(left, top), Size(right - left, row.itemHeightPx))
            if (media == null || thumbnails == null) return@clipPath
            val tilePx = tileEdgePx.toFloat()
            val tileDurationUs = (tilePx / pxPerUs).toLong()
            val firstTile = max(0, floor(-left / tilePx).toInt())
            val lastTile = min(ceil((right - left) / tilePx).toInt() - 1, floor((size.width - left) / tilePx).toInt())
            for (tileIndex in firstTile..lastTile) {
                val timeUs = if (item.isPhoto) 0L else tileSourceTimeUs(trimInUs, trimOutUs, tileIndex, tileDurationUs, item.speed, item.reversed, item.retime)
                val tile = thumbnails.tileAt(media, item.geometry, timeUs) ?: continue
                val x = left + tileIndex * tilePx
                val alpha = if (tile.timeUs == timeUs) fadeInAlpha(tile) else 1f
                if (alpha < 1f) thumbnails.standInFor(media, item.geometry, timeUs)?.let { drawTile(it, x, top, alpha = 1f, tileEdgePx) }
                drawTile(tile, x, top, alpha, tileEdgePx)
            }
        }
    }

    private fun DrawScope.drawTile(tile: ThumbnailTile, x: Float, top: Float, alpha: Float, edgePx: Int = tileSizePx) {
        drawImage(
            tile.image,
            dstOffset = IntOffset(x.roundToInt(), top.roundToInt()),
            dstSize = IntSize(edgePx, edgePx),
            alpha = alpha,
        )
    }

    private fun fadeInAlpha(tile: ThumbnailTile): Float =
        (tile.arrivedAt.elapsedNow().inWholeMilliseconds.toFloat() / MemixMotion.durationPress).coerceIn(0f, 1f)

    /**
     * A one-line label, `space-2` in from the item's visible left edge, so it stays readable while the item's start
     * is scrolled off screen. Past [endX] (the end of the video) it switches to `text`, readable on the wash.
     */
    private fun DrawScope.drawItemLabel(itemId: String, text: String, row: LaneRow, left: Float, right: Float, endX: Float, color: Color) {
        val labelLeft = max(left, 0f) + labelPaddingPx
        val availablePx = right - labelPaddingPx - labelLeft
        val layout = labelLayout(itemId, text, availablePx) ?: return
        val top = row.itemTopPx + (row.itemHeightPx - layout.size.height) / 2
        val topLeft = Offset(labelLeft, top)
        when {
            endX >= labelLeft + layout.size.width -> drawText(layout, color = color, topLeft = topLeft)
            endX <= labelLeft -> drawText(layout, color = MemixColors.text, topLeft = topLeft)
            else -> {
                clipRect(right = endX) { drawText(layout, color = color, topLeft = topLeft) }
                clipRect(left = endX) { drawText(layout, color = MemixColors.text, topLeft = topLeft) }
            }
        }
    }

    /**
     * The label measured once at its own width; only when it doesn't fit is it measured again with an ellipsis, at
     * the available width rounded down to `space-2`, so a label being cut by the screen edge is re-measured every
     * 8 dp rather than every frame. Null when not even `space-2` is free.
     */
    private fun labelLayout(itemId: String, text: String, availablePx: Float): TextLayoutResult? {
        if (availablePx < labelPaddingPx) return null
        if (itemLabels.size > MAX_CACHED_ITEM_LABELS) itemLabels.clear()
        val cached = itemLabels[itemId]?.takeIf { it.text == text }
            ?: CachedLabel(text, textMeasurer.measure(text, labelStyle, softWrap = false, maxLines = 1)).also { itemLabels[itemId] = it }
        if (cached.natural.size.width <= availablePx) return cached.natural
        val widthPx = (floor(availablePx / labelPaddingPx) * labelPaddingPx).toInt()
        if (cached.cutWidthPx != widthPx) {
            cached.cut = textMeasurer.measure(
                text,
                labelStyle,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
                maxLines = 1,
                constraints = Constraints(maxWidth = widthPx),
            )
            cached.cutWidthPx = widthPx
        }
        return cached.cut
    }

    private fun labelOf(item: ItemUi): String? = when (val label = item.label) {
        is ItemLabel.Written -> label.text
        ItemLabel.OriginalAudio -> originalAudioLabel
        ItemLabel.Voiceover -> voiceoverLabel
        ItemLabel.UnnamedMySound -> unnamedMySoundLabel
        is ItemLabel.Effect -> effectNames[label.effectId]
        is ItemLabel.SoundTitle -> label.title.inLanguage(languageCode)
        ItemLabel.Sticker -> stickerLabel
        ItemLabel.None -> null
    }

    // ---- Selection ----------------------------------------------------------------------------------------------

    /**
     * The selected item's outline (`stroke-selection`, a `stroke-hairline` gap outside the item from [startUs] to
     * [endUs]), its two handles outside the outline, and for a main clip the duration [badge]. [alpha] runs the 120 ms
     * fade-in.
     */
    fun DrawScope.drawSelection(
        startUs: Long,
        endUs: Long,
        row: LaneRow,
        playheadUs: Long,
        pxPerUs: Float,
        badge: TextLayoutResult?,
        alpha: Float,
        withHandles: Boolean = true,
    ) {
        if (pxPerUs <= 0f || alpha <= 0f) return
        val centerPx = size.width / 2
        val left = xOf(startUs, playheadUs, centerPx, pxPerUs)
        val right = left + widthPx(endUs - startUs, pxPerUs)
        val top = row.itemTopPx
        val bottom = top + row.itemHeightPx
        if (right < -handleWidthPx * 2 || left > size.width + handleWidthPx * 2) return
        if (badge != null) drawDurationBadge(badge, left, right, top, alpha)
        val outlineInset = outlineGapPx + outlineWidthPx / 2
        drawRoundRect(
            MemixColors.selection,
            Offset(left - outlineInset, top - outlineInset),
            Size(right - left + 2 * outlineInset, bottom - top + 2 * outlineInset),
            CornerRadius(cornerPx + outlineInset),
            style = outlineStroke,
            alpha = alpha,
        )
        // A moved item has the outline alone: its handles would say it can be trimmed while it's carried.
        if (!withHandles) return
        val handleInset = outlineGapPx + outlineWidthPx
        drawHandle(left - handleInset - handleWidthPx, top - handleInset, bottom + handleInset, roundedOnLeft = true, alpha)
        drawHandle(right + handleInset, top - handleInset, bottom + handleInset, roundedOnLeft = false, alpha)
    }

    /** A white trim handle with its outer corners rounded and an `on-primary` grip line down its middle (P1-06 drags it). */
    private fun DrawScope.drawHandle(left: Float, top: Float, bottom: Float, roundedOnLeft: Boolean, alpha: Float) {
        val corner = CornerRadius(cornerPx)
        val shape = RoundRect(
            left,
            top,
            left + handleWidthPx,
            bottom,
            topLeftCornerRadius = if (roundedOnLeft) corner else CornerRadius.Zero,
            topRightCornerRadius = if (roundedOnLeft) CornerRadius.Zero else corner,
            bottomRightCornerRadius = if (roundedOnLeft) CornerRadius.Zero else corner,
            bottomLeftCornerRadius = if (roundedOnLeft) corner else CornerRadius.Zero,
        )
        itemPath.rewind()
        itemPath.addRoundRect(shape)
        drawPath(itemPath, MemixColors.selection, alpha = alpha)
        val gripX = left + handleWidthPx / 2
        val gripHalfHeight = (bottom - top) / 4
        val middle = (top + bottom) / 2
        drawLine(MemixColors.onPrimary, Offset(gripX, middle - gripHalfHeight), Offset(gripX, middle + gripHalfHeight), outlineWidthPx, alpha = alpha)
    }

    /**
     * "00:03.20" on `scrim`, `space-1` inside the top-left corner of the clip's visible part, only when that part has
     * room for it. Like labels, it sticks to the screen's left edge while the clip's start is scrolled off, so a long
     * selected clip stays measured, and it slides off the right edge with the clip.
     */
    private fun DrawScope.drawDurationBadge(badge: TextLayoutResult, left: Float, right: Float, top: Float, alpha: Float) {
        val badgeWidth = badge.size.width + 2 * badgeInsetPx
        val visibleLeft = max(left, 0f)
        if (right - visibleLeft < badgeWidth + badgeMinMarginPx) return
        val topLeft = Offset(visibleLeft + badgeInsetPx, top + badgeInsetPx)
        drawRoundRect(MemixColors.scrim, topLeft, Size(badgeWidth, badge.size.height.toFloat()), CornerRadius(cornerPx), alpha = alpha)
        drawText(badge, color = MemixColors.text, topLeft = Offset(topLeft.x + badgeInsetPx, topLeft.y), alpha = alpha)
    }

    /**
     * Reorder mode (spec P1-06 → Reorder): a `scrim` wash over the whole timeline, then each main clip on its way
     * between its place in time and its tile ([ReorderStrip.collapse] 0 → 1), showing its first frame, with the moving
     * one drawn last and outlined in `selection`. [itemTopPx] is the main clips' top in this layer.
     */
    fun DrawScope.drawReorder(strip: ReorderStrip, itemTopPx: Float, playheadUs: Long, pxPerUs: Float, thumbnails: TimelineThumbnails?, missingSources: Set<MediaRef>) {
        if (pxPerUs <= 0f) return
        val progress = strip.collapse.value
        drawRect(MemixColors.scrim, alpha = progress)
        val centerPx = size.width / 2
        for (index in strip.order.indices) {
            val id = strip.order[index]
            if (id != strip.movingId) drawReorderClip(strip, id, itemTopPx, playheadUs, centerPx, pxPerUs, progress, thumbnails, missingSources)
        }
        drawReorderClip(strip, strip.movingId, itemTopPx, playheadUs, centerPx, pxPerUs, progress, thumbnails, missingSources)
    }

    private fun DrawScope.drawReorderClip(
        strip: ReorderStrip,
        id: String,
        top: Float,
        playheadUs: Long,
        centerPx: Float,
        pxPerUs: Float,
        progress: Float,
        thumbnails: TimelineThumbnails?,
        missingSources: Set<MediaRef>,
    ) {
        val clip = strip.clips[id] ?: return
        val timeLeft = xOf(clip.startUs, playheadUs, centerPx, pxPerUs)
        val left = timeLeft + (strip.tileLeftPx(id) - timeLeft) * progress
        val width = itemWidthPx(clip, pxPerUs).let { it + (strip.tileSizePx - it) * progress }
        val bottom = top + tileSizePx
        val media = clip.media
        clipPath(itemShape(left, top, left + width, bottom)) {
            drawRect(MemixColors.trackVideo, Offset(left, top), Size(width, tileSizePx.toFloat()))
            if (media != null && media !in missingSources) {
                thumbnails?.tileAt(media, clip.geometry, if (clip.isPhoto) 0L else tileSourceTimeUs(clip.trimInUs, clip.trimOutUs, 0, 0L, reversed = clip.reversed))?.let { drawTile(it, left, top, alpha = 1f) }
            }
        }
        if (id != strip.movingId) return
        val outlineInset = outlineGapPx + outlineWidthPx / 2
        drawRoundRect(
            MemixColors.selection,
            Offset(left - outlineInset, top - outlineInset),
            Size(width + 2 * outlineInset, bottom - top + 2 * outlineInset),
            CornerRadius(cornerPx + outlineInset),
            style = outlineStroke,
        )
    }

    /** While a trim is snapped: a `stroke-hairline` line in `text-secondary` across the lanes at [x], [top] to [bottom]. */
    fun DrawScope.drawSnapGuide(x: Float, top: Float, bottom: Float) {
        drawLine(MemixColors.textSecondary, Offset(x, top), Offset(x, bottom), tickWidthPx)
    }

    // ---- Playhead -----------------------------------------------------------------------------------------------

    /**
     * The fixed playhead: a white line down the center to [bottomPx], with its round head at the top of the ruler.
     * [alpha] fades it out in reorder mode, where tiles aren't laid out in time.
     */
    fun DrawScope.drawPlayhead(bottomPx: Float, alpha: Float) {
        if (alpha <= 0f) return
        val x = size.width / 2
        drawRect(MemixColors.selection, Offset(x - playheadWidthPx / 2, 0f), Size(playheadWidthPx, bottomPx), alpha = alpha)
        drawCircle(MemixColors.selection, radius = playheadHeadPx / 2, center = Offset(x, playheadHeadPx / 2), alpha = alpha)
    }

    // ---- Keyframes (P4-02b) ---------------------------------------------------------------------------------------

    /**
     * The marker row under the selected item (spec P4-02b → Markers on the timeline): a `surface-raised` band over the item's time range,
     * a 1 dp `text-muted` line from the first diamond to the last, and the diamonds: `text-secondary` at `keyframe-marker-size`, the one at the
     * playhead (or selected, or being dragged) white and larger. The part past the end of the video is washed with `scrim`. Nothing is allocated.
     */
    fun DrawScope.drawKeyframeMarkers(row: LaneRow, bar: KeyframeBarUi, drag: KeyframeDrag?, playheadUs: Long, pxPerUs: Float, lengthUs: Long) {
        if (row.markerHeightPx <= 0f || pxPerUs <= 0f) return
        val centerPx = size.width / 2
        val left = xOf(bar.startUs, playheadUs, centerPx, pxPerUs)
        val right = left + widthPx(bar.endUs - bar.startUs, pxPerUs)
        val top = row.markerTopPx + (row.markerHeightPx - markerBandPx) / 2
        drawRoundRect(MemixColors.surfaceRaised, Offset(left, top), Size(right - left, markerBandPx), CornerRadius(cornerPx))
        val endX = xOf(lengthUs, playheadUs, centerPx, pxPerUs)
        if (bar.endUs > lengthUs && endX < right) {
            clipPath(itemShape(left, top, right, top + markerBandPx)) { drawRect(MemixColors.scrim, Offset(max(left, endX), top), Size(right - max(left, endX), markerBandPx)) }
        }
        val middle = top + markerBandPx / 2
        val first = bar.markers.firstOrNull() ?: return
        val last = bar.markers.last()
        drawLine(MemixColors.textMuted, Offset(xOf(timeOf(first, drag), playheadUs, centerPx, pxPerUs), middle), Offset(xOf(timeOf(last, drag), playheadUs, centerPx, pxPerUs), middle), markerLinePx)
        for (index in bar.markers.indices) {
            val marker = bar.markers[index]
            val timeUs = timeOf(marker, drag)
            val x = xOf(timeUs, playheadUs, centerPx, pxPerUs)
            if (x < -markerSelectedSizePx || x > size.width + markerSelectedSizePx) continue
            val selected = drag?.marker === marker || abs(timeUs - playheadUs) <= KeyframeCatalog.ON_KEYFRAME_US || marker.timeUs == bar.selectedUs
            fillDiamond(x, middle, if (selected) markerSelectedSizePx else markerSizePx, if (selected) MemixColors.selection else MemixColors.textSecondary)
        }
    }

    private fun timeOf(marker: KeyframeMarkerUi, drag: KeyframeDrag?): Long = if (drag?.marker === marker) drag.timeUs else marker.timeUs

    // A square turned 45°, [sideDp] on a side.
    private fun DrawScope.fillDiamond(centerX: Float, centerY: Float, side: Float, color: Color) {
        val half = side * HALF_DIAGONAL
        diamondPath.reset()
        diamondPath.moveTo(centerX, centerY - half)
        diamondPath.lineTo(centerX + half, centerY)
        diamondPath.lineTo(centerX, centerY + half)
        diamondPath.lineTo(centerX - half, centerY)
        diamondPath.close()
        drawPath(diamondPath, color)
    }

    /**
     * The retime chip (spec P4-09 → The retime chip, P4-10): the speed ("2×", "0.5×") in `text` on `scrim` at the clip's bottom-left, `space-1` inside, on every clip
     * that plays at another speed, selected or not, with the `reverse` icon first when it plays backward; a frozen frame wears the `freeze` icon alone. Only on a clip
     * 56 dp wide or more, since the duration badge takes the top-left and the keyframe badge the top-right. A cue, not a control. A clip with a speed curve wears the `speed` icon alone, after the reverse icon.
     */
    private fun DrawScope.drawRetimeChip(row: LaneRow, item: ItemUi, left: Float, right: Float) {
        val hasCurve = item.retime != null
        val hasSpeed = item.speed != 1f && !hasCurve
        if (!hasSpeed && !hasCurve && !item.reversed && !item.frozen || right - left < retimeMinClipWidthPx) return
        val label = if (hasSpeed) retimeLabels.getOrPut(item.speed) { textMeasurer.measure(speedText(item.speed) + SPEED_SIGN, rulerStyle, softWrap = false, maxLines = 1) } else null
        val iconCount = (if (item.reversed) 1 else 0) + (if (hasCurve) 1 else 0) + (if (item.frozen) 1 else 0)
        val contentWidth = iconCount * (retimeIconPx + badgeInsetPx) + (label?.size?.width ?: 0) - if (label == null && iconCount > 0) badgeInsetPx else 0f
        val height = max(label?.size?.height?.toFloat() ?: 0f, retimeIconPx)
        val chipWidth = contentWidth + 2 * badgeInsetPx
        // Clear of the trim handle of a selected clip before this one, which sits over this clip's first handle-width.
        val topLeft = Offset(max(left, 0f) + handleWidthPx + badgeInsetPx, row.itemTopPx + row.itemHeightPx - badgeInsetPx - height)
        if (right - topLeft.x < chipWidth) return
        drawRoundRect(MemixColors.scrim, topLeft, Size(chipWidth, height), CornerRadius(cornerPx))
        var x = topLeft.x + badgeInsetPx
        val iconTop = topLeft.y + (height - retimeIconPx) / 2
        val iconSize = Size(retimeIconPx, retimeIconPx)
        if (item.reversed) {
            translate(x, iconTop) { with(retimeIcons.reverse) { draw(iconSize, colorFilter = textIconTint) } }
            x += retimeIconPx + badgeInsetPx
        }
        if (hasCurve) {
            translate(x, iconTop) { with(retimeIcons.speed) { draw(iconSize, colorFilter = textIconTint) } }
            x += retimeIconPx + badgeInsetPx
        }
        if (item.frozen) {
            translate(x, iconTop) { with(retimeIcons.freeze) { draw(iconSize, colorFilter = textIconTint) } }
            x += retimeIconPx + badgeInsetPx
        }
        if (label != null) drawText(label, color = MemixColors.text, topLeft = Offset(x, topLeft.y + (height - label.size.height) / 2))
    }

    /**
     * The cue on a clip with a removed background (spec P4-13 → The cue on the clip): the `cutout` icon in `text` on `scrim` at the clip's bottom-right, `space-1` inside,
     * on a clip 56 dp wide or more (the retime chip takes the bottom-left). A cue, not a control. 13a draws the icon only; the percent while the work runs is shown by the panel and the stage banner.
     */
    private fun DrawScope.drawCutOutChip(row: LaneRow, item: ItemUi, left: Float, right: Float) {
        // A body effect alone (L-54) shows its percent while the person is looked for, and nothing after.
        if ((!item.cutOut && item.id !in cutOutPercents) || right - left < retimeMinClipWidthPx) return
        // While the cut runs the chip reads its percent instead of the icon (spec P4-13 amendments); the text is measured once per whole percent.
        val label = cutOutPercents[item.id]?.let { percent -> percentLabels.getOrPut(percent) { textMeasurer.measure("$percent%", rulerStyle, softWrap = false, maxLines = 1) } }
        val chipWidth = (label?.size?.width?.toFloat() ?: retimeIconPx) + 2 * badgeInsetPx
        val chipHeight = max(label?.size?.height?.toFloat() ?: 0f, retimeIconPx) + 2 * badgeInsetPx
        val topLeft = Offset(right - badgeInsetPx - chipWidth, row.itemTopPx + row.itemHeightPx - badgeInsetPx - chipHeight)
        // Clear of the trim handle of a selected clip after this one, and of the retime chip.
        if (topLeft.x < max(left, 0f) + handleWidthPx + badgeInsetPx) return
        drawRoundRect(MemixColors.scrim, topLeft, Size(chipWidth, chipHeight), CornerRadius(cornerPx))
        if (label != null) {
            drawText(label, color = MemixColors.text, topLeft = Offset(topLeft.x + badgeInsetPx, topLeft.y + (chipHeight - label.size.height) / 2))
            return
        }
        translate(topLeft.x + badgeInsetPx, topLeft.y + (chipHeight - retimeIconPx) / 2) { with(retimeIcons.cutOut) { draw(Size(retimeIconPx, retimeIconPx), colorFilter = textIconTint) } }
    }

    /** The percent of each clip whose cut is running, set before each draw (a chip reads it instead of the icon). */
    var cutOutPercents: Map<String, Int> = emptyMap()
    private val percentLabels = HashMap<Int, TextLayoutResult>()

    /** The cue on an animated caption or sticker (spec P4-11, L-43): the `animate` glyph in `on-track`, centered in the item's height, ending [rightEdge] minus a gap. Output only. */
    private fun DrawScope.drawAnimationCue(row: LaneRow, rightEdge: Float) {
        translate(rightEdge - badgeInsetPx - cueIconPx, row.itemTopPx + (row.itemHeightPx - cueIconPx) / 2) {
            with(animateIcon) { draw(Size(cueIconPx, cueIconPx), colorFilter = animationCueTint) }
        }
    }

    /** The cue on a keyed clip (spec P4-02b → A keyed item's badge): a `text` diamond with an `on-primary` edge, 2 dp from the top-right corner; only on a clip 32 dp wide or more. */
    private fun DrawScope.drawKeyframeBadge(row: LaneRow, item: ItemUi, left: Float, right: Float) {
        if (item.keyframeCount <= 0 || right - left < badgeMinClipWidthPx) return
        val half = (markerSizePx + 2 * markerLinePx) * HALF_DIAGONAL
        val centerX = right - badgeInsetPx - half
        val centerY = row.itemTopPx + badgeInsetPx + half
        fillDiamond(centerX, centerY, markerSizePx + 2 * markerLinePx, MemixColors.onPrimary)
        fillDiamond(centerX, centerY, markerSizePx, MemixColors.text)
    }

    /**
     * The cue on every cut that has a transition (spec P4-08 → The cut's cue): a `badge-size` `scrim` chip with the `transition` icon in `text`,
     * centered on the cut in the main row. It is output only. Hidden while either neighbour is the selected clip (its handle sits on the cut),
     * and when either neighbour is narrower than the touch target at this zoom; the caller leaves it out in Reorder mode and during a trim or move.
     */
    fun DrawScope.drawTransitionCues(lanes: LaneLayout, selectedItemId: String?, playheadUs: Long, pxPerUs: Float, icon: Painter) {
        if (pxPerUs <= 0f) return
        val row = lanes.rows.firstOrNull { it.track.kind == TrackKind.MAIN_VIDEO } ?: return
        val items = row.track.items
        val centerPx = size.width / 2
        for (i in 0 until items.size - 1) {
            val item = items[i]
            if (item.transitionId == null) continue
            val next = items[i + 1]
            if (item.id == selectedItemId || next.id == selectedItemId) continue
            if (widthPx(item.durationUs, pxPerUs) < handleTargetPx || widthPx(next.durationUs, pxPerUs) < handleTargetPx) continue
            // The cut is the middle of the gap between the two clips.
            val cutX = xOf(next.startUs, playheadUs, centerPx, pxPerUs) - gapPx / 2
            if (cutX < -cueSizePx || cutX > size.width + cueSizePx) continue
            val top = row.itemTopPx + (row.itemHeightPx - cueSizePx) / 2
            drawRoundRect(MemixColors.scrim, Offset(cutX - cueSizePx / 2, top), Size(cueSizePx, cueSizePx), cueCorner)
            translate(cutX - cueIconPx / 2, top + (cueSizePx - cueIconPx) / 2) {
                with(icon) { draw(Size(cueIconPx, cueIconPx), colorFilter = textIconTint) }
            }
        }
    }

    private fun itemShape(left: Float, top: Float, right: Float, bottom: Float): Path {
        itemPath.rewind()
        itemPath.addRoundRect(RoundRect(left, top, right, bottom, CornerRadius(cornerPx)))
        return itemPath
    }

    /** One item's label layouts: [natural] at its own width, [cut] with an ellipsis at [cutWidthPx]. */
    private class CachedLabel(val text: String, val natural: TextLayoutResult) {
        var cut: TextLayoutResult? = null
        var cutWidthPx = -1
    }
}

/** The painters of the retime chip's icons (P4-10; the speed dial is a curve's, P4-09b). */
@Stable
internal class RetimeIcons(val reverse: Painter, val freeze: Painter, val speed: Painter, val cutOut: Painter)

/** Well above what fits on one screen, so scrolling never re-measures, yet a long project's labels aren't all kept. */
private const val MAX_CACHED_RULER_LABELS = 64

// A beat marker's triangle is 8 wide and 6 tall, 12 and 9 when selected (design/tokens.json).
private const val BEAT_MARKER_HEIGHT_SHARE = 0.75f
private const val MAX_CACHED_ITEM_LABELS = 256

internal fun trackColorOf(kind: TrackKind): Color = when (kind) {
    TrackKind.MAIN_VIDEO, TrackKind.OVERLAY -> MemixColors.trackVideo
    TrackKind.TEXT -> MemixColors.trackText
    TrackKind.STICKER -> MemixColors.trackSticker
    TrackKind.MEME_SOUND -> MemixColors.trackMemeSound
    TrackKind.AUDIO -> MemixColors.trackAudio
    TrackKind.EFFECT -> MemixColors.trackEffect
}

/** Half the diagonal of a square with side 1: a diamond of side `s` reaches `s` × this from its center. */
private const val HALF_DIAGONAL = 0.70710677f

/** The multiplication sign the speed is written with in every language (spec P4-09 → Copy). */
private const val SPEED_SIGN = "×"
