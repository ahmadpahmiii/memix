package app.memix.engine.photo.gif

/** The palette index a frame uses for "this pixel is as in the frame before"; the table always holds [PALETTE_SIZE] entries, so real colors stop at [MAX_COLORS]. */
internal const val TRANSPARENT_INDEX = 255

/** Real colors in a palette: one index is kept for [TRANSPARENT_INDEX]. */
internal const val MAX_COLORS = 255

/** A GIF's color table is always written with this many entries (the LZW code size is then always 8). */
internal const val PALETTE_SIZE = 256

private const val BIN_BITS = 5
private const val BIN_LEVELS = 1 shl BIN_BITS
private const val BINS = BIN_LEVELS * BIN_LEVELS * BIN_LEVELS
private const val BIN_SHIFT = 8 - BIN_BITS

/** The 15-bit bin (5 bits a channel) holding a color; the histogram and the nearest-color cache both use it. */
internal fun binOf(red: Int, green: Int, blue: Int): Int =
    ((red shr BIN_SHIFT) shl (2 * BIN_BITS)) or ((green shr BIN_SHIFT) shl BIN_BITS) or (blue shr BIN_SHIFT)

internal fun binCount(): Int = BINS

/**
 * The colors of one GIF file and the answer to "which entry is nearest this color". Written from the GIF89a description and the median-cut idea of
 * partitioning a color histogram; no third-party code. A palette made from at most [MAX_COLORS] distinct colors holds them exactly, so flat memes
 * (a few solid colors) round-trip without a single changed pixel. Not thread-safe: the nearest-color cache fills as pixels ask.
 */
internal class GifPalette(
    /** The entries as 0xRRGGBB, at most [MAX_COLORS]. */
    val colors: IntArray,
    /** Set when [colors] are all the colors there are: a color's own entry, found without a search. */
    private val exactIndexOf: ColorIndex?,
) {
    // The nearest entry by 15-bit bin, filled on first use; -1 = not yet known.
    private val nearestByBin = ShortArray(BINS) { -1 }

    /** The entry nearest the color (0 to 255 per channel). An exact palette answers a color it holds from its own table. */
    fun indexOf(red: Int, green: Int, blue: Int): Int {
        exactIndexOf?.get((red shl 16) or (green shl 8) or blue)?.let { if (it != ColorIndex.ABSENT) return it }
        val bin = binOf(red, green, blue)
        val known = nearestByBin[bin].toInt()
        if (known >= 0) return known
        val found = nearestSearch(centerOf(bin, 0), centerOf(bin, 1), centerOf(bin, 2))
        nearestByBin[bin] = found.toShort()
        return found
    }

    // The middle of a bin on one channel (0 red, 1 green, 2 blue), so a bin's answer is right for the color nearest its middle.
    private fun centerOf(bin: Int, channel: Int): Int {
        val level = when (channel) {
            0 -> bin shr (2 * BIN_BITS)
            1 -> (bin shr BIN_BITS) and (BIN_LEVELS - 1)
            else -> bin and (BIN_LEVELS - 1)
        }
        return (level shl BIN_SHIFT) or (1 shl (BIN_SHIFT - 1))
    }

    private fun nearestSearch(red: Int, green: Int, blue: Int): Int {
        var best = 0
        var bestDistance = Int.MAX_VALUE
        for (index in colors.indices) {
            val color = colors[index]
            val dr = red - ((color shr 16) and 0xFF)
            val dg = green - ((color shr 8) and 0xFF)
            val db = blue - (color and 0xFF)
            // Weighted toward green, which the eye resolves best (about the Rec. 601 ratios).
            val distance = dr * dr * RED_WEIGHT + dg * dg * GREEN_WEIGHT + db * db * BLUE_WEIGHT
            if (distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        return best
    }

    private companion object {
        const val RED_WEIGHT = 3
        const val GREEN_WEIGHT = 6
        const val BLUE_WEIGHT = 1
    }
}
