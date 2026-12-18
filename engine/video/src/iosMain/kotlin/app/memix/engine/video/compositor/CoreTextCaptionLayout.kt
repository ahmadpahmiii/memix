package app.memix.engine.video.compositor

import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cValue
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import platform.CoreFoundation.CFAttributedStringCreateMutable
import platform.CoreFoundation.CFAttributedStringReplaceString
import platform.CoreFoundation.CFAttributedStringSetAttribute
import platform.CoreFoundation.CFRange
import platform.CoreText.CTFontGetAscent
import platform.CoreText.CTFontGetBoundingBox
import platform.CoreText.CTFontGetDescent
import platform.CoreText.CTFontRef
import platform.CoreText.CTLineDraw
import platform.CoreText.CTLineGetTypographicBounds
import platform.CoreText.CTLineRef
import platform.CoreText.CTTypesetterCreateLine
import platform.CoreText.CTTypesetterCreateWithAttributedString
import platform.CoreText.CTTypesetterSuggestLineBreak
import platform.CoreText.kCTFontAttributeName
import platform.Foundation.CFBridgingRetain
import cnames.structs.__CFString

/**
 * One caption laid out with Core Text in canvas pixels, the twin of Android's `CaptionLayout` over `StaticLayout` (spec P1-10 → Caption rendering; the rules are
 * [CaptionCatalog]'s): the font is [CaptionCatalog.FONT_SIZE_OF_SHORT_SIDE] of the canvas's shorter side times the look's size factor, lines wrap greedily by word at
 * [CaptionLook.wrapOfShortSide] of the shorter side with no hyphenation (a hard break stays), each line is centred in the widest line, and the block is the
 * words plus the box's padding. The picture is drawn by [CaptionPainter].
 *
 * Fonts: the bundled one at that size; the Devanagari of a font that has a Devanagari face ([CaptionTypefaces.devanagariFontOf]) is set in it, cluster by cluster;
 * anything else a face lacks (emoji, other scripts) is Core Text's own per-glyph fallback, which keeps clusters whole so Devanagari conjuncts and vowel signs stay
 * shaped (Core Text shapes Devanagari with the font's tables, or the system's Devanagari font when the glyphs aren't in the face). Letter spacing is 0, as on Android.
 *
 * Line height is Core Text's ascent plus descent of the line (the tallest face on it, which is what Android's "use line spacing from fallbacks" gives), with no
 * leading. It owns Core Text lines: [close] releases them. Not thread-safe.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CoreTextCaptionLayout private constructor(
    val style: CaptionStyle,
    /** The caption's font size at scale 1, canvas pixels: the em of every shadow and box rule. */
    val emPx: Float,
    val lines: List<Line>,
    val wordsWidthPx: Float,
    val wordsHeightPx: Float,
    look: CaptionLook,
) {
    class Line(val ref: CTLineRef, val widthPx: Double, val ascentPx: Double, val topPx: Double, val heightPx: Double)

    val box: CaptionBox? = style.box.takeIf { look.drawsBox }
    val boxPaddingXPx: Float = if (box != null) CaptionCatalog.BOX_PADDING_X_EM * emPx else 0f
    val boxPaddingYPx: Float = if (box != null) CaptionCatalog.BOX_PADDING_Y_EM * emPx else 0f

    /** The block at scale 1, canvas pixels: the words and the box's padding. The shadow is decoration and is not part of it. */
    val blockWidthPx: Float = wordsWidthPx + 2f * boxPaddingXPx
    val blockHeightPx: Float = wordsHeightPx + 2f * boxPaddingYPx

    /** The outline's stroke width at scale 1. */
    val strokeWidthPx: Float = emPx / CaptionCatalog.OUTLINE_WIDTH_DIVISOR

    fun close() = lines.forEach { it.ref.releaseIfSet() }

    companion object {
        /** [text] in [style] on a canvas [canvasWidthPx] x [canvasHeightPx]; null when it can't be laid out (empty text, or Core Text refused it). */
        fun make(text: String, style: CaptionStyle, canvasWidthPx: Int, canvasHeightPx: Int, look: CaptionLook, fonts: CaptionTypefaces): CoreTextCaptionLayout? {
            if (text.isEmpty()) return null
            val shortSidePx = min(canvasWidthPx, canvasHeightPx).toFloat()
            val emPx = shortSidePx * CaptionCatalog.FONT_SIZE_OF_SHORT_SIDE * look.sizeFactor
            val wrapWidthPx = ceil(shortSidePx * look.wrapOfShortSide).toDouble()
            val base = fonts.fontOf(style.fontId, emPx.toDouble()) ?: return null
            val devanagari = fonts.devanagariFontOf(style.fontId, emPx.toDouble())
            val cfText = CFBridgingRetain(text)?.reinterpret<__CFString>()
            val attributed = CFAttributedStringCreateMutable(null, 0)
            try {
                CFAttributedStringReplaceString(attributed, range(0, 0), cfText)
                CFAttributedStringSetAttribute(attributed, range(0, text.length), kCTFontAttributeName, base)
                if (devanagari != null) devanagariRuns(text).forEach { (start, length) -> CFAttributedStringSetAttribute(attributed, range(start, length), kCTFontAttributeName, devanagari) }
                val pads = paddingOf(base)
                return typeset(attributed, text.length, style, emPx, wrapWidthPx, look, pads.first, pads.second)
            } finally {
                attributed.releaseIfSet()
                cfText.releaseIfSet()
                base.releaseIfSet()
                devanagari.releaseIfSet()
            }
        }

        private fun typeset(
            attributed: kotlinx.cinterop.CPointer<cnames.structs.__CFAttributedString>?,
            length: Int,
            style: CaptionStyle,
            emPx: Float,
            wrapWidthPx: Double,
            look: CaptionLook,
            padTop: Double,
            padBottom: Double,
        ): CoreTextCaptionLayout? {
            val typesetter = CTTypesetterCreateWithAttributedString(attributed) ?: return null
            val lines = ArrayList<Line>()
            var start = 0
            var top = padTop
            while (start < length) {
                val count = CTTypesetterSuggestLineBreak(typesetter, start.toLong(), wrapWidthPx).toInt().coerceAtLeast(1)
                val ref = CTTypesetterCreateLine(typesetter, range(start, min(count, length - start))) ?: break
                val line = measured(ref, top)
                lines += line
                top += line.heightPx
                start += count
            }
            typesetter.releaseIfSet()
            if (lines.isEmpty()) return null
            return CoreTextCaptionLayout(style, emPx, lines, lines.maxOf { it.widthPx }.toFloat(), (top + padBottom).toFloat(), look)
        }

        // Android's `setIncludePad(true)` makes the first line start at the font's `top` and the last end at its `bottom` (the bounding box), which can lie past
        // ascent and descent. Core Text has no such numbers; the font's bounding box gives the same: (above the first line, below the last).
        private fun paddingOf(font: CTFontRef?): Pair<Double, Double> {
            val ascent = CTFontGetAscent(font)
            val descent = CTFontGetDescent(font)
            val box = CTFontGetBoundingBox(font)
            val top = box.useContents { origin.y + size.height }
            val bottom = box.useContents { -origin.y }
            return max(0.0, top - ascent) to max(0.0, bottom - descent)
        }

        // The line's width (trailing spaces included, as StaticLayout.getLineWidth) and its height from ascent and descent.
        private fun measured(ref: CTLineRef, top: Double): Line = memScoped {
            val ascent = alloc<DoubleVar>()
            val descent = alloc<DoubleVar>()
            val width = CTLineGetTypographicBounds(ref, ascent.ptr, descent.ptr, null)
            Line(ref, width, ascent.value, top, ascent.value + descent.value)
        }

        // The UTF-16 ranges (start, length) of the text's Devanagari: its block, the extended and Vedic blocks, with the joiners between its letters.
        internal fun devanagariRuns(text: String): List<Pair<Int, Int>> {
            val runs = ArrayList<Pair<Int, Int>>()
            var runStart = -1
            for (i in text.indices) {
                val c = text[i].code
                val inRun = isDevanagari(c) || (runStart >= 0 && (c == ZWNJ || c == ZWJ))
                if (inRun && runStart < 0) runStart = i
                if (!inRun && runStart >= 0) {
                    runs += runStart to (i - runStart)
                    runStart = -1
                }
            }
            if (runStart >= 0) runs += runStart to (text.length - runStart)
            return runs
        }

        private fun isDevanagari(c: Int): Boolean = c in DEVANAGARI || c in DEVANAGARI_EXTENDED || c in VEDIC_EXTENSIONS

        private fun range(start: Int, length: Int) = cValue<CFRange> {
            location = start.toLong()
            this.length = length.toLong()
        }

        private val DEVANAGARI = 0x0900..0x097F
        private val DEVANAGARI_EXTENDED = 0xA8E0..0xA8FF
        private val VEDIC_EXTENSIONS = 0x1CD0..0x1CFF
        private const val ZWNJ = 0x200C
        private const val ZWJ = 0x200D
    }
}

internal fun ArgbColor.red(): Double = ((argb shr RED_SHIFT) and CHANNEL_MASK) / CHANNEL_MAX
internal fun ArgbColor.green(): Double = ((argb shr GREEN_SHIFT) and CHANNEL_MASK) / CHANNEL_MAX
internal fun ArgbColor.blue(): Double = (argb and CHANNEL_MASK) / CHANNEL_MAX

private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val CHANNEL_MASK = 0xFFL
private const val CHANNEL_MAX = 255.0
