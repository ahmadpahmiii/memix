package app.memix.engine.video.compositor

import app.memix.core.domain.text.BentWords
import app.memix.core.domain.text.LaidCluster
import app.memix.core.domain.text.bendWords
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.CaptionAlign
import app.memix.core.model.project.CaptionBox
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.text.graphemeEnds
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cValue
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import platform.CoreFoundation.CFArrayGetCount
import platform.CoreFoundation.CFArrayGetValueAtIndex
import platform.CoreFoundation.CFAttributedStringCreateMutable
import platform.CoreFoundation.CFAttributedStringReplaceString
import platform.CoreFoundation.CFAttributedStringSetAttribute
import platform.CoreFoundation.CFIndexVar
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFRange
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFNumberDoubleType
import platform.CoreText.CTFontGetAscent
import platform.CoreText.CTFontGetBoundingBox
import platform.CoreText.CTFontGetDescent
import platform.CoreText.CTFontRef
import platform.CoreText.CTLineGetGlyphRuns
import platform.CoreText.CTLineGetOffsetForStringIndex
import platform.CoreText.CTLineGetTrailingWhitespaceWidth
import platform.CoreText.CTLineGetTypographicBounds
import platform.CoreText.CTLineRef
import platform.CoreText.CTRunGetGlyphCount
import platform.CoreText.CTRunGetStringIndices
import platform.CoreText.CTRunRef
import platform.CoreText.CTTypesetterCreateLine
import platform.CoreText.CTTypesetterCreateWithAttributedString
import platform.CoreText.CTTypesetterSuggestLineBreak
import platform.CoreText.kCTFontAttributeName
import platform.CoreText.kCTForegroundColorFromContextAttributeName
import platform.CoreText.kCTKernAttributeName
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
 * shaped (Core Text shapes Devanagari with the font's tables, or the system's Devanagari font when the glyphs aren't in the face). Letter spacing, line spacing, alignment and
 * the curve (L-44) follow the style, as on Android; the text takes its colour from the context (without that attribute Core Text draws it black).
 *
 * Line height is Core Text's ascent plus descent of the line (the tallest face on it, which is what Android's "use line spacing from fallbacks" gives), with no
 * leading. It owns Core Text lines: [close] releases them. Not thread-safe.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CoreTextCaptionLayout private constructor(
    private val text: String,
    val style: CaptionStyle,
    /** The caption's font size at scale 1, canvas pixels: the em of every shadow and box rule. */
    val emPx: Float,
    val lines: List<Line>,
    val wordsWidthPx: Float,
    val wordsHeightPx: Float,
    look: CaptionLook,
) {
    /** One line: its Core Text line, its size and its place in the words ([topPx] from the words' top), and the UTF-16 range of [text] it holds. */
    class Line(val ref: CTLineRef, val widthPx: Double, val ascentPx: Double, val topPx: Double, val heightPx: Double, val startIndex: Int, val length: Int)

    /** Some glyphs of a line that are drawn together: [count] glyphs of [run] from [first], all of cluster [cluster] (see [LaidCluster.index]). */
    class Glyphs(val run: CTRunRef, val first: Int, val count: Int, val cluster: Int)

    /**
     * What shows of the words while a reveal (Typewriter, Erase) is partway, in the words' own coordinates (origin at their top-left, canvas pixels at scale 1): everything above
     * [lineTop], and on the line between [lineTop] and [lineBottom] what lies from [left] to [right]. Android's `clipToRevealed`.
     */
    class Reveal(val lineTop: Float, val lineBottom: Float, val left: Float, val right: Float)

    // Where each user-perceived character ends in the text, so a reveal always cuts between whole clusters (P4-11).
    private val clusterEnds: IntArray = text.graphemeEnds().toIntArray()

    val box: CaptionBox? = style.box.takeIf { look.drawsBox }
    val boxPaddingXPx: Float = if (box != null) CaptionCatalog.BOX_PADDING_X_EM * emPx else 0f
    val boxPaddingYPx: Float = if (box != null) CaptionCatalog.BOX_PADDING_Y_EM * emPx else 0f

    /** The words bent along a circle (L-44), or null when they are straight. */
    val bent: BentWords? = if (style.curve == 0f) null else bendWords(laidClusters(), wordsWidthPx, wordsHeightPx, emPx, style.curve)

    /** The glyphs of each line, by cluster; only bent words are drawn that way. */
    val glyphs: List<List<Glyphs>> = if (bent == null) emptyList() else lines.map(::glyphsOf)

    /** Where the straight words' top-left sits in the block, canvas pixels at scale 1. */
    val wordsLeftPx: Float = boxPaddingXPx - (bent?.leftPx ?: 0f)
    val wordsTopPx: Float = boxPaddingYPx - (bent?.topPx ?: 0f)

    /** The block at scale 1, canvas pixels: the words (bent words fill the box round their arc) and the box's padding. The shadow is decoration and is not part of it. */
    val blockWidthPx: Float = (bent?.let { it.rightPx - it.leftPx } ?: wordsWidthPx) + 2f * boxPaddingXPx
    val blockHeightPx: Float = (bent?.let { it.bottomPx - it.topPx } ?: wordsHeightPx) + 2f * boxPaddingYPx

    /** The outline's stroke width at scale 1. */
    val strokeWidthPx: Float = emPx / CaptionCatalog.OUTLINE_WIDTH_DIVISOR

    fun close() = lines.forEach { it.ref.releaseIfSet() }

    /** Where [line] starts in the words' block, by the style's alignment. */
    fun lineX(line: Line): Double = when (style.align) {
        CaptionAlign.LEFT -> 0.0
        CaptionAlign.CENTER -> (wordsWidthPx - line.widthPx) / 2.0
        CaptionAlign.RIGHT -> wordsWidthPx - line.widthPx
    }

    // The straight words cluster by cluster, without the space a wrap leaves at a line's end (Android's `laidClusters`).
    private fun laidClusters(): List<LaidCluster> = clusterEnds.indices.mapNotNull { index ->
        val start = if (index == 0) 0 else clusterEnds[index - 1]
        val end = clusterEnds[index]
        val number = lineIndexOf(start)
        val line = lines[number]
        if (end > visibleEndOf(line)) return@mapNotNull null
        val x = lineX(line)
        val from = x + CTLineGetOffsetForStringIndex(line.ref, start.toLong(), null)
        val to = x + CTLineGetOffsetForStringIndex(line.ref, end.toLong(), null)
        val top = if (number == 0) 0f else line.topPx.toFloat()
        val bottom = if (number == lines.lastIndex) wordsHeightPx else (line.topPx + line.heightPx).toFloat()
        LaidCluster(index, number, start, end, min(from, to).toFloat(), top, max(from, to).toFloat(), bottom)
    }

    // The line's glyphs in the order they are drawn, cut where the cluster changes.
    private fun glyphsOf(line: Line): List<Glyphs> = memScoped {
        val runs = CTLineGetGlyphRuns(line.ref)
        val parts = ArrayList<Glyphs>()
        for (r in 0 until CFArrayGetCount(runs)) {
            val run: CTRunRef = CFArrayGetValueAtIndex(runs, r)?.reinterpret() ?: continue
            val count = CTRunGetGlyphCount(run).toInt()
            if (count == 0) continue
            val indices = allocArray<CFIndexVar>(count)
            CTRunGetStringIndices(run, range(0, 0), indices)
            var first = 0
            for (g in 1..count) {
                val cluster = clusterAt(indices[first].toInt())
                if (g < count && clusterAt(indices[g].toInt()) == cluster) continue
                parts += Glyphs(run, first, g - first, cluster)
                first = g
            }
        }
        parts
    }

    private fun clusterAt(offset: Int): Int = clusterEnds.indexOfFirst { offset < it }.let { if (it < 0) clusterEnds.lastIndex else it }

    /**
     * The part of the words the first [count] clusters show, for a count of 1 up to one less than the clusters (the caller draws nothing for 0 and everything for all of
     * them). The finished layout is kept, so a centred line never re-centres. [reach] is how far past the words the reveal extends where it shows everything (the shadow's
     * and outline's overhang). As Android: a cluster in a wrapped line's trailing space, or the last one, shows the whole line; a right-to-left paragraph reveals from its
     * right edge, so what shows is from the cluster's edge to the right. Right-to-left reveal is unverified on Android as well (hand check P4-11), and so here.
     */
    fun reveal(count: Int, reach: Float): Reveal {
        val endOffset = clusterEnds[count.coerceIn(1, clusterEnds.size) - 1]
        val index = lineIndexOf(endOffset - 1)
        val line = lines[index]
        val whole = endOffset >= visibleEndOf(line)
        val lineTop = if (index == 0) 0f else line.topPx.toFloat()
        val lineBottom = (line.topPx + line.heightPx).toFloat() + if (index == lines.lastIndex) reach else 0f
        val edgeX = (lineX(line) + CTLineGetOffsetForStringIndex(line.ref, endOffset.toLong(), null)).toFloat()
        return if (paragraphIsRightToLeft(line.startIndex)) {
            Reveal(lineTop, lineBottom, if (whole) -reach else edgeX, wordsWidthPx + reach)
        } else {
            Reveal(lineTop, lineBottom, -reach, if (whole) wordsWidthPx + reach else edgeX)
        }
    }

    /** How many clusters the words have. */
    val clusterCount: Int get() = clusterEnds.size

    private fun lineIndexOf(offset: Int): Int = lines.indexOfFirst { offset < it.startIndex + it.length }.let { if (it < 0) lines.lastIndex else it }

    // The line's end without the whitespace a wrap or a hard break leaves at its end (Android's getLineVisibleEnd).
    private fun visibleEndOf(line: Line): Int {
        var end = line.startIndex + line.length
        while (end > line.startIndex && text[end - 1].isWhitespace()) end--
        return end
    }

    // The direction of the paragraph (the text between hard breaks) holding [offset], by its first letter: Hebrew, Arabic and their neighbours are right to left, any other letter
    // left to right (StaticLayout's first-strong rule); a paragraph with no letter reads left to right.
    private fun paragraphIsRightToLeft(offset: Int): Boolean {
        var start = offset
        while (start > 0 && text[start - 1] != '\n') start--
        for (i in start until text.length) {
            val c = text[i]
            if (c == '\n') break
            // Digits (bidi AN and EN) and marks (NSM) are not strong: the Arabic-Indic digits and the harakat sit in the right-to-left blocks but decide nothing.
            if (c.isDigit() || c.category == CharCategory.NON_SPACING_MARK || c.category == CharCategory.ENCLOSING_MARK || c.category == CharCategory.COMBINING_SPACING_MARK) continue
            if (isRightToLeftLetter(c.code)) return true
            if (c.isLetter()) return false
        }
        return false
    }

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
                // Without this Core Text draws black, whatever the context's colour is.
                CFAttributedStringSetAttribute(attributed, range(0, text.length), kCTForegroundColorFromContextAttributeName, kCFBooleanTrue)
                val kern = style.letterSpacingFor(text) * emPx.toDouble()
                if (kern != 0.0) setKern(attributed, text.length, kern)
                if (devanagari != null) devanagariRuns(text).forEach { (start, length) -> CFAttributedStringSetAttribute(attributed, range(start, length), kCTFontAttributeName, devanagari) }
                val pads = paddingOf(base)
                return typeset(attributed, text, style, emPx, wrapWidthPx, look, pads.first, pads.second, kern)
            } finally {
                attributed.releaseIfSet()
                cfText.releaseIfSet()
                base.releaseIfSet()
                devanagari.releaseIfSet()
            }
        }

        private fun typeset(
            attributed: kotlinx.cinterop.CPointer<cnames.structs.__CFAttributedString>?,
            text: String,
            style: CaptionStyle,
            emPx: Float,
            wrapWidthPx: Double,
            look: CaptionLook,
            padTop: Double,
            padBottom: Double,
            kern: Double,
        ): CoreTextCaptionLayout? {
            val typesetter = CTTypesetterCreateWithAttributedString(attributed) ?: return null
            val length = text.length
            val lines = ArrayList<Line>()
            var start = 0
            var top = padTop
            while (start < length) {
                val count = CTTypesetterSuggestLineBreak(typesetter, start.toLong(), wrapWidthPx).toInt().coerceAtLeast(1)
                val lineLength = min(count, length - start)
                val ref = CTTypesetterCreateLine(typesetter, range(start, lineLength)) ?: break
                val line = measured(ref, top, start, lineLength, kern, withTrailingSpace = style.align == CaptionAlign.CENTER)
                lines += line
                top += line.heightPx
                start += count
                // Between the lines only: the last one gets none.
                if (start < length) top += style.lineSpacing * emPx
            }
            typesetter.releaseIfSet()
            if (lines.isEmpty()) return null
            return CoreTextCaptionLayout(text, style, emPx, lines, lines.maxOf { it.widthPx }.toFloat(), (top + padBottom).toFloat(), look)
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

        // The line's width and its height from ascent and descent. A centred line counts its trailing spaces, as StaticLayout.getLineWidth; at a side they would push the line in.
        // Core Text puts letter spacing after every letter, the last one too, where nothing follows.
        private fun measured(ref: CTLineRef, top: Double, startIndex: Int, length: Int, kern: Double, withTrailingSpace: Boolean): Line = memScoped {
            val ascent = alloc<DoubleVar>()
            val descent = alloc<DoubleVar>()
            val full = CTLineGetTypographicBounds(ref, ascent.ptr, descent.ptr, null)
            val width = (if (withTrailingSpace) full else full - CTLineGetTrailingWhitespaceWidth(ref)) - kern
            Line(ref, width, ascent.value, top, ascent.value + descent.value, startIndex, length)
        }

        private fun setKern(attributed: kotlinx.cinterop.CPointer<cnames.structs.__CFAttributedString>?, length: Int, kern: Double) = memScoped {
            val value = alloc<DoubleVar>().apply { value = kern }
            val number = CFNumberCreate(null, kCFNumberDoubleType, value.ptr)
            CFAttributedStringSetAttribute(attributed, range(0, length), kCTKernAttributeName, number)
            number.releaseIfSet()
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

        // Hebrew, Arabic, Syriac, Thaana, NKo and their presentation forms: the letters of a right-to-left paragraph.
        private fun isRightToLeftLetter(c: Int): Boolean = c in 0x0590..0x08FF || c in 0xFB1D..0xFDFF || c in 0xFE70..0xFEFF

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
