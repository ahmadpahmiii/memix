package app.memix.engine.video

import android.annotation.SuppressLint
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.memix.core.domain.Logger
import app.memix.core.domain.project.TextAnimationFrame
import app.memix.core.domain.text.BentWords
import app.memix.core.domain.text.CaptionBlockSize
import app.memix.core.domain.text.CaptionFontSource
import app.memix.core.domain.text.CaptionMeasurer
import app.memix.core.domain.text.LaidCluster
import app.memix.core.domain.text.bendWords
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.CaptionAlign
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionFont
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionShadow
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.ShadowSoftness
import app.memix.core.model.project.Transform
import app.memix.core.model.text.graphemeEnds
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one caption renderer (spec P1-10 → Caption rendering; TECHNICAL_DESIGN → Captions): the preview's and the
 * export's overlay ([CaptionOverlay]) and the editor's stand-in ([CaptionStandIn]) all draw with it, so a caption looks
 * the same everywhere. Each caption is laid out once in canvas pixels ([layout]) and drawn scaled to whatever shows it.
 *
 * Fonts: the bundled caption fonts, each with the system font as its fallback (emoji, other scripts); Classic falls
 * back to Teko Bold first, so Devanagari keeps the heavy, condensed look. Android's per-cluster fallback
 * (Typeface.CustomFallbackBuilder) keeps every cluster in one font, so Devanagari shaping never breaks.
 */
internal class AndroidCaptionRenderer(
    private val fontSource: CaptionFontSource,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : CaptionMeasurer {
    private val loading = Mutex()

    // Written once, then only read, from any thread (the main thread, the GL thread of an overlay).
    @Volatile
    private var typefaces: Map<String, Typeface> = emptyMap()

    override suspend fun prepare() {
        if (typefaces.isNotEmpty()) return
        loading.withLock {
            if (typefaces.isNotEmpty()) return
            typefaces = withContext(ioDispatcher) { loadTypefaces() }
        }
    }

    override fun measure(text: String, style: CaptionStyle, canvasWidthPx: Int, canvasHeightPx: Int, look: CaptionLook): CaptionBlockSize {
        val layout = layout(text, style, canvasWidthPx, canvasHeightPx, look)
        return CaptionBlockSize(layout.blockWidthPx, layout.blockHeightPx)
    }

    /**
     * [text] in [style] laid out in canvas pixels for a canvas [canvasWidthPx] × [canvasHeightPx]; any thread. [look] is the
     * size and wrap of the words (a caption's, or a speech bubble's).
     */
    fun layout(text: String, style: CaptionStyle, canvasWidthPx: Int, canvasHeightPx: Int, look: CaptionLook = CaptionLook.Text): CaptionLayout {
        val shortSidePx = min(canvasWidthPx, canvasHeightPx).toFloat()
        val fontSizePx = shortSidePx * CaptionCatalog.FONT_SIZE_OF_SHORT_SIDE * look.sizeFactor
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaceOf(style.fontId)
            textSize = fontSizePx
            // Never on a script that joins its letters: tracking breaks the Devanagari headline bar (spec → Geometry, L-44).
            letterSpacing = style.letterSpacingFor(text)
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = fontSizePx / CaptionCatalog.OUTLINE_WIDTH_DIVISOR
        }
        val wrapWidthPx = ceil(shortSidePx * look.wrapOfShortSide).toInt()
        val staticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, wrapWidthPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(true)
            // A line with Devanagari from the fallback font gets that font's taller ascent and descent.
            .setUseLineSpacingFromFallbacks(true)
            // Between the lines only: the last one gets none.
            .setLineSpacing(style.lineSpacing * fontSizePx, 1f)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()
        return CaptionLayout(staticLayout, paint, style, canvasWidthPx, canvasHeightPx, look)
    }

    /** The bundled font [fontId] (Classic when unknown); call [prepare] first. Any thread. The watermark draws with it too. */
    fun typefaceOf(fontId: String): Typeface {
        val loaded = typefaces
        return loaded[fontId] ?: loaded[CaptionCatalog.classic.id] ?: Typeface.DEFAULT_BOLD
    }

    private suspend fun loadTypefaces(): Map<String, Typeface> {
        // Several fonts share a Devanagari file: each file is read once.
        val families = HashMap<String, FontFamily>()
        return CaptionCatalog.fonts.mapNotNull { font -> loaded(font, families) }.toMap()
    }

    private suspend fun loaded(font: CaptionFont, families: MutableMap<String, FontFamily>): Pair<String, Typeface>? =
        try {
            font.id to typefaceFor(font, families)
        } catch (e: IOException) {
            logger.error(TAG, "Caption font ${font.fileName} didn't load", e)
            null
        } catch (e: IllegalArgumentException) {
            logger.error(TAG, "Caption font ${font.fileName} isn't a font", e)
            null
        }

    private suspend fun typefaceFor(font: CaptionFont, families: MutableMap<String, FontFamily>): Typeface {
        val builder = Typeface.CustomFallbackBuilder(families.getOrPut(font.fileName) { familyOf(font.fileName) })
        font.devanagariFallbackFileName?.let { file -> builder.addCustomFallback(families.getOrPut(file) { familyOf(file) }) }
        return builder.setSystemFallback(SYSTEM_FALLBACK).build()
    }

    private suspend fun familyOf(fileName: String): FontFamily {
        val bytes = fontSource.read(fileName)
        // Font.Builder needs a direct buffer.
        val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { flip() }
        return FontFamily.Builder(Font.Builder(buffer).build()).build()
    }

    private companion object {
        const val TAG = "MemixCaptions"
        const val SYSTEM_FALLBACK = "sans-serif"
    }
}

/**
 * One caption laid out in canvas pixels. Not thread-safe: it owns its paints, so each user (an overlay, a stand-in)
 * makes its own.
 *
 * The block is what the editors select, hit-test and keep inside the frame: the words, plus the box around them when the
 * style has one (P2-11; a bubble's words never get one). Bent words (L-44) fill the box round their arc. The shadow is decoration and is not part of it.
 */
internal class CaptionLayout(
    private val layout: StaticLayout,
    private val paint: TextPaint,
    private val style: CaptionStyle,
    private val canvasWidthPx: Int,
    private val canvasHeightPx: Int,
    look: CaptionLook = CaptionLook.Text,
) {
    // The em of every shadow and box rule: the caption's font size at scale 1.
    private val emPx: Float = paint.textSize
    private val box: CaptionBox? = style.box.takeIf { look.drawsBox }
    private val boxPaddingX: Float = if (box != null) CaptionCatalog.BOX_PADDING_X_EM * emPx else 0f
    private val boxPaddingY: Float = if (box != null) CaptionCatalog.BOX_PADDING_Y_EM * emPx else 0f

    // Made once per layout, not per frame: the blur filter and the paint it sits on.
    private val shadow: ShadowLook? = style.shadow?.let { ShadowLook(it, paint, emPx, style.outlineColor != null) }
    private val boxPaint: Paint? = box?.let { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = it.color.opaqueArgb() } }

    /** The widest line, canvas pixels. */
    private val wordsWidthPx: Float = (0 until layout.lineCount).maxOfOrNull { lineWidth(it) } ?: 0f
    private val wordsHeightPx: Float = layout.height.toFloat()

    // Where each user-perceived character ends in the text, so a reveal (Typewriter, Erase) always cuts between whole clusters (P4-11).
    private val clusterEnds: IntArray = layout.text.toString().graphemeEnds().toIntArray()

    // The words bent along a circle (L-44), or null when they are straight.
    private val bent: BentWords? = if (style.curve == 0f) null else bendWords(laidClusters(), wordsWidthPx, wordsHeightPx, emPx, style.curve)

    // The words' box in their own pixels, whose origin is the top-left of the straight words.
    private val wordsBounds: RectF = bent?.let { RectF(it.leftPx, it.topPx, it.rightPx, it.bottomPx) } ?: RectF(0f, 0f, wordsWidthPx, wordsHeightPx)

    /** The block's width at scale 1, canvas pixels: the words and the box's padding. */
    val blockWidthPx: Float = wordsBounds.width() + 2f * boxPaddingX

    val blockHeightPx: Float = wordsBounds.height() + 2f * boxPaddingY

    // How far the group's shadow and outline reach past the block: the bounds of the layer an animated alpha draws into.
    private val groupPadPx: Float = max(shadow?.reachPx ?: 0f, paint.strokeWidth) + boxPaddingX + GROUP_MARGIN_PX
    private val groupBounds = RectF(-groupPadPx, -groupPadPx, blockWidthPx + groupPadPx, blockHeightPx + groupPadPx)

    // Made once and refilled by each reveal, so a frame allocates nothing.
    private val revealPath = Path()

    /**
     * Draws the caption on [canvas], whose units are canvas pixels: its block centered at [transform]'s center, scaled
     * and turned clockwise around it; bottom to top the box, the shadow of the words, the outline and the fill, each line
     * centered (spec P2-11 → How a shadow and a box draw). With an [animation] (P4-11) the finished block is moved, scaled, turned and faded
     * about its center and, for Typewriter and Erase, clipped at a cluster boundary: never laid out again. The whole group is drawn once, at the
     * animation's alpha.
     */
    // core-ktx's withTranslation isn't a declared dependency of this module; save and restore do the same.
    @SuppressLint("UseKtx")
    fun draw(canvas: Canvas, transform: Transform, animation: TextAnimationFrame? = null) {
        val alpha = animation?.alpha ?: 1f
        val animationScale = animation?.scale ?: 1f
        if (alpha <= 0f || animationScale <= 0f) return
        val shortSidePx = min(canvasWidthPx, canvasHeightPx).toFloat()
        canvas.save()
        canvas.translate(
            transform.centerX * canvasWidthPx + (animation?.offsetXShare ?: 0f) * shortSidePx,
            transform.centerY * canvasHeightPx + (animation?.offsetYShare ?: 0f) * shortSidePx,
        )
        canvas.rotate(transform.rotationDegrees + (animation?.rotationDegrees ?: 0f))
        canvas.scale(transform.scale * animationScale, transform.scale * animationScale)
        canvas.translate(-blockWidthPx / 2f, -blockHeightPx / 2f)
        // A group of several parts needs one layer so overlaps never darken; bare fill text is just drawn at the alpha (cheap, no offscreen buffer).
        val groupAlpha = (alpha * ALPHA_MAX).roundToInt().coerceIn(0, ALPHA_MAX)
        val needsLayer = alpha < 1f && (box != null || shadow != null || style.outlineColor != null)
        val layer = if (needsLayer) canvas.saveLayerAlpha(groupBounds, groupAlpha) else NO_LAYER
        drawBox(canvas)
        canvas.translate(boxPaddingX - wordsBounds.left, boxPaddingY - wordsBounds.top)
        val revealed = animation?.revealCount ?: TextAnimationFrame.REVEAL_ALL
        shownClusters = if (revealed == TextAnimationFrame.REVEAL_ALL) Int.MAX_VALUE else revealed
        // Bent words are drawn cluster by cluster, so a reveal just draws fewer of them.
        if (bent == null && revealed != TextAnimationFrame.REVEAL_ALL) clipToRevealed(canvas, revealed)
        shadow?.let { drawShadow(canvas, it) }
        style.outlineColor?.let { outline ->
            paint.style = Paint.Style.STROKE
            paint.color = outline.argb.toInt()
            drawLines(canvas, paint)
        }
        paint.style = Paint.Style.FILL
        val fill = style.color.argb.toInt()
        paint.color = if (alpha < 1f && !needsLayer) (fill and 0x00FFFFFF) or (((fill ushr 24) * groupAlpha / ALPHA_MAX) shl 24) else fill
        drawLines(canvas, paint)
        if (layer != NO_LAYER) canvas.restoreToCount(layer)
        canvas.restore()
    }

    // Clips the words (in the words' own coordinates) to the first [count] clusters in reading order: everything above the line that holds the last one, and
    // that line up to the end of that cluster. The finished layout is kept (no prefix is laid out again), so a centered line never re-centers.
    private fun clipToRevealed(canvas: Canvas, count: Int) {
        if (count >= clusterEnds.size) return
        if (count <= 0) {
            canvas.clipRect(0f, 0f, 0f, 0f)
            return
        }
        val endOffset = clusterEnds[count - 1]
        val line = layout.getLineForOffset(endOffset - 1)
        val reach = groupPadPx
        val visibleEnd = layout.getLineVisibleEnd(line)
        val isLastLine = line == layout.lineCount - 1
        val startX = lineX(line)
        // A cluster in the trailing space of a wrapped line, or the last one, shows the whole line.
        val rightX = if (endOffset >= visibleEnd) wordsWidthPx + reach else startX + layout.getPrimaryHorizontal(endOffset)
        // A right-to-left paragraph reveals from its right edge, so what shows is from the cluster's edge to the right.
        val rtl = layout.getParagraphDirection(line) == Layout.DIR_RIGHT_TO_LEFT
        val lineTop = layout.getLineTop(line).toFloat()
        val lineBottom = layout.getLineBottom(line) + (if (isLastLine) reach else 0f)
        revealPath.rewind()
        revealPath.addRect(-reach, -reach, wordsWidthPx + reach, lineTop, Path.Direction.CW)
        if (rtl) {
            val leftX = if (endOffset >= visibleEnd) -reach else startX + layout.getPrimaryHorizontal(endOffset)
            revealPath.addRect(leftX, lineTop, wordsWidthPx + reach, lineBottom, Path.Direction.CW)
        } else {
            revealPath.addRect(-reach, lineTop, rightX, lineBottom, Path.Direction.CW)
        }
        canvas.clipPath(revealPath)
    }

    private fun drawBox(canvas: Canvas) {
        val boxPaint = boxPaint ?: return
        val corners = box ?: return
        // Never rounder than half of the shorter side: a pill is as round as the box allows.
        val radius = min(CaptionCatalog.boxCornerEm(corners.corners) * emPx, min(blockWidthPx, blockHeightPx) / 2f)
        canvas.drawRoundRect(0f, 0f, blockWidthPx, blockHeightPx, radius, radius, boxPaint)
    }

    // The words' silhouette, outline included, in one color at the shadow opacity. Drawn into a group so overlapping glyphs
    // and the outline never darken each other; the group's bounds hold the offset and the blur's reach, so nothing clips.
    @SuppressLint("UseKtx")
    private fun drawShadow(canvas: Canvas, look: ShadowLook) {
        val bounds = RectF(wordsBounds).apply { inset(-look.reachPx, -look.reachPx) }
        val saved = canvas.saveLayerAlpha(bounds, look.alpha)
        canvas.translate(look.offsetXPx, look.offsetYPx)
        repeat(look.passes) { drawLines(canvas, look.paint) }
        canvas.restoreToCount(saved)
    }

    // Each line in the words' block (StaticLayout's own alignment would align in the wrap width instead).
    private fun drawLines(canvas: Canvas, linePaint: Paint) {
        if (bent != null) return drawBent(canvas, bent, linePaint)
        for (line in 0 until layout.lineCount) {
            val start = layout.getLineStart(line)
            val end = layout.getLineVisibleEnd(line)
            canvas.drawText(layout.text, start, end, lineX(line), layout.getLineBaseline(line).toFloat(), linePaint)
        }
    }

    // How many clusters of bent words the drawing that runs now shows.
    private var shownClusters = Int.MAX_VALUE

    @SuppressLint("UseKtx")
    private fun drawBent(canvas: Canvas, words: BentWords, linePaint: Paint) {
        for (piece in words.clusters) {
            val cluster = piece.cluster
            if (cluster.index >= shownClusters) continue
            canvas.save()
            canvas.rotate(piece.degrees, words.centerXPx, words.centerYPx)
            canvas.translate(piece.shiftPx, 0f)
            // The line is the context, so a letter that changes with its neighbours keeps its form.
            canvas.drawTextRun(
                layout.text, cluster.start, cluster.end, layout.getLineStart(cluster.line), layout.getLineVisibleEnd(cluster.line),
                cluster.leftPx, layout.getLineBaseline(cluster.line).toFloat(), layout.isRtlCharAt(cluster.start), linePaint,
            )
            canvas.restore()
        }
    }

    // The straight words cluster by cluster, without the space a wrap leaves at a line's end.
    private fun laidClusters(): List<LaidCluster> = clusterEnds.indices.mapNotNull { index ->
        val start = if (index == 0) 0 else clusterEnds[index - 1]
        val end = clusterEnds[index]
        val line = layout.getLineForOffset(start)
        if (end > layout.getLineVisibleEnd(line)) return@mapNotNull null
        val from = layout.getPrimaryHorizontal(start)
        // The place after a line's last character is on the next line, so that one ends where the line does.
        val to = if (end < layout.getLineVisibleEnd(line)) layout.getPrimaryHorizontal(end) else lineEndX(line)
        val x = lineX(line)
        // The room between lines belongs to no letter.
        val gap = if (line < layout.lineCount - 1) layout.spacingAdd else 0f
        LaidCluster(index, line, start, end, x + min(from, to), layout.getLineTop(line).toFloat(), x + max(from, to), layout.getLineBottom(line) - gap)
    }

    private fun lineEndX(line: Int): Float =
        if (layout.getParagraphDirection(line) == Layout.DIR_RIGHT_TO_LEFT) layout.getLineRight(line) - layout.getLineMax(line) else layout.getLineLeft(line) + layout.getLineMax(line)

    // Centered lines count the space a wrap leaves at their end, as they always did; at a side it would push the line in.
    private fun lineWidth(line: Int): Float = if (style.align == CaptionAlign.CENTER) layout.getLineWidth(line) else layout.getLineMax(line)

    // Where line [line]'s own x 0 goes in the words' block.
    private fun lineX(line: Int): Float = when (style.align) {
        CaptionAlign.LEFT -> 0f
        CaptionAlign.CENTER -> (wordsWidthPx - lineWidth(line)) / 2f
        CaptionAlign.RIGHT -> wordsWidthPx - lineWidth(line)
    } - layout.getLineLeft(line)

    private companion object {
        const val ALPHA_MAX = 255
        const val NO_LAYER = -1
        const val GROUP_MARGIN_PX = 2f
    }
}

/** A shadow ready to draw: its paint (with the blur) and offset in canvas pixels at scale 1, and how far it reaches past the words. */
private class ShadowLook(shadow: CaptionShadow, wordsPaint: TextPaint, emPx: Float, outlined: Boolean) {
    private val strokeReachPx = if (outlined) wordsPaint.strokeWidth else 0f
    val offsetXPx = CaptionCatalog.shadowOffsetXEm(shadow.softness) * emPx
    val offsetYPx = CaptionCatalog.shadowOffsetYEm(shadow.softness) * emPx
    val alpha = (CaptionCatalog.shadowOpacity(shadow.softness) * 255f).roundToInt()
    val passes = if (shadow.softness == ShadowSoftness.GLOW) CaptionCatalog.GLOW_PASSES else 1
    private val blurPx = CaptionCatalog.shadowBlurEm(shadow.softness) * emPx
    val reachPx = max(offsetXPx, offsetYPx) + CaptionCatalog.SHADOW_BLUR_REACH * blurPx + strokeReachPx
    val paint = TextPaint(wordsPaint).apply {
        // Fill and stroke in one draw is the silhouette of the words with their outline: one shadow of the outer edge.
        style = if (outlined) Paint.Style.FILL_AND_STROKE else Paint.Style.FILL
        color = shadow.color.opaqueArgb()
        if (blurPx > 0f) maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
    }
}

// Palette colors are opaque; the shadow's and box's opacity is the rules', never the color's own alpha.
private fun ArgbColor.opaqueArgb(): Int = (argb.toInt() or OPAQUE_ALPHA)

private const val OPAQUE_ALPHA = 0xFF000000.toInt()
