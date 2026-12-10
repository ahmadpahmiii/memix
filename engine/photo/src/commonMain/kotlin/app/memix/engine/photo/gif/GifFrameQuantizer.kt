package app.memix.engine.photo.gif

/** One frame ready to write: the rectangle that changed since the frame before, its palette indices, and whether some of them are [TRANSPARENT_INDEX]. */
internal class QuantizedFrame(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val indices: ByteArray,
    val hasTransparency: Boolean,
)

/**
 * Turns frames of ARGB pixels into palette indices with Floyd-Steinberg error diffusion and keeps only what changed. A pixel equal to the one in the frame
 * before keeps its old index and is written as transparent, so a still photo with a small moving sticker costs the sticker's rectangle, not the whole picture,
 * and the still part never shimmers from frame to frame. One instance per file, frames in order. Not thread-safe.
 */
internal class GifFrameQuantizer(private val width: Int, private val height: Int, private val palette: GifPalette) {
    private val pixelCount = width * height
    private val previousRgb = IntArray(pixelCount)
    private val indices = ByteArray(pixelCount)
    private var hasPrevious = false
    private val changed = BooleanArray(pixelCount)

    // Error carried to the next pixel of this row and to the next row, in 1/16ths of a level, one set per channel.
    private var errorHere = IntArray((width + 2) * 3)
    private var errorBelow = IntArray((width + 2) * 3)

    /** The frame [argb] (`width * height` pixels, alpha ignored) as indices. Callers keep [argb] untouched until this returns. */
    fun quantize(argb: IntArray): QuantizedFrame {
        require(argb.size >= pixelCount) { "A frame needs $pixelCount pixels, got ${argb.size}" }
        errorHere.fill(0)
        errorBelow.fill(0)
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        changed.fill(false)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val at = y * width + x
                val rgb = argb[at] and 0xFFFFFF
                if (hasPrevious && rgb == previousRgb[at]) continue
                val index = indexFor(rgb, x)
                diffuseRemainder(x, index, rgb)
                if (hasPrevious && index == indices[at].toInt() and 0xFF) {
                    previousRgb[at] = rgb
                    continue
                }
                indices[at] = index.toByte()
                previousRgb[at] = rgb
                changed[at] = true
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            val finished = errorHere
            errorHere = errorBelow
            errorBelow = finished
            errorBelow.fill(0)
        }
        val first = !hasPrevious
        hasPrevious = true
        // Nothing changed: a 1 x 1 transparent pixel keeps the frame's delay in the file.
        if (maxX < 0) return QuantizedFrame(0, 0, 1, 1, byteArrayOf(TRANSPARENT_INDEX.toByte()), hasTransparency = true)
        return cut(minX, minY, maxX, maxY, first)
    }

    // The pixel's palette index once the error from its neighbors is added.
    private fun indexFor(rgb: Int, x: Int): Int {
        val slot = (x + 1) * 3
        val red = clamp(((rgb shr 16) and 0xFF) + errorHere[slot] / ERROR_SCALE)
        val green = clamp(((rgb shr 8) and 0xFF) + errorHere[slot + 1] / ERROR_SCALE)
        val blue = clamp((rgb and 0xFF) + errorHere[slot + 2] / ERROR_SCALE)
        return palette.indexOf(red, green, blue)
    }

    // What the chosen color missed by, spread right and below (7, 3, 5, 1 sixteenths).
    private fun diffuseRemainder(x: Int, index: Int, rgb: Int) {
        val chosen = palette.colors[index]
        val slot = (x + 1) * 3
        for (channel in 0..2) {
            val shift = 16 - 8 * channel
            val wanted = ((rgb shr shift) and 0xFF) * ERROR_SCALE + errorHere[slot + channel]
            val miss = (wanted - ((chosen shr shift) and 0xFF) * ERROR_SCALE) * DITHER_PERCENT / 100
            errorHere[slot + 3 + channel] += miss * 7 / 16
            errorBelow[slot - 3 + channel] += miss * 3 / 16
            errorBelow[slot + channel] += miss * 5 / 16
            errorBelow[slot + 3 + channel] += miss / 16
        }
    }

    private fun cut(minX: Int, minY: Int, maxX: Int, maxY: Int, first: Boolean): QuantizedFrame {
        val cutWidth = maxX - minX + 1
        val cutHeight = maxY - minY + 1
        val out = ByteArray(cutWidth * cutHeight)
        var transparent = false
        for (row in 0 until cutHeight) {
            for (column in 0 until cutWidth) {
                val at = (minY + row) * width + minX + column
                if (first || changed[at]) {
                    out[row * cutWidth + column] = indices[at]
                } else {
                    out[row * cutWidth + column] = TRANSPARENT_INDEX.toByte()
                    transparent = true
                }
            }
        }
        return QuantizedFrame(minX, minY, cutWidth, cutHeight, out, transparent)
    }

    private fun clamp(value: Int): Int = if (value < 0) 0 else if (value > 255) 255 else value

    private companion object {
        const val ERROR_SCALE = 16

        /** How much of each pixel's miss is passed on: full strength shows worms on soft gradients and costs bytes, none shows bands. */
        const val DITHER_PERCENT = 75
    }
}
