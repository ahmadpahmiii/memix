package app.memix.engine.photo.gif

/**
 * Collects the colors of some sample frames and makes the file's one [GifPalette] (median cut). The histogram has 5 bits a channel and keeps each bin's exact
 * color sums, so a palette entry is the true average of the pixels it stands for. While no more than [MAX_COLORS] distinct colors have been seen they are also
 * kept exactly, and the palette is then those colors, unchanged. Memory is fixed whatever the frames' size.
 */
internal class GifPaletteBuilder {
    private val counts = IntArray(binCount())
    private val sumRed = LongArray(binCount())
    private val sumGreen = LongArray(binCount())
    private val sumBlue = LongArray(binCount())
    private var distinct: ColorIndex? = ColorIndex()

    /** Counts every pixel of [argb] (alpha is ignored: frames are flattened onto the canvas). */
    fun addFrame(argb: IntArray) {
        for (pixel in argb) {
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            val bin = binOf(red, green, blue)
            counts[bin]++
            sumRed[bin] += red.toLong()
            sumGreen[bin] += green.toLong()
            sumBlue[bin] += blue.toLong()
            trackDistinct(pixel and 0xFFFFFF)
        }
    }

    private fun trackDistinct(rgb: Int) {
        val seen = distinct ?: return
        if (rgb in seen) return
        if (seen.size >= MAX_COLORS) {
            distinct = null
            return
        }
        seen.put(rgb, seen.size)
    }

    /** The palette for everything added so far; a single entry (black) when nothing was added. */
    fun build(): GifPalette {
        distinct?.let { seen ->
            // The seen colors, each with its own entry, so a flat image comes back unchanged.
            val table = seen.sortedColors().let { if (it.isEmpty()) intArrayOf(0) else it }
            val indexOfColor = ColorIndex()
            table.forEachIndexed { index, color -> indexOfColor.put(color, index) }
            return GifPalette(table, indexOfColor)
        }
        return GifPalette(medianCut(), null)
    }

    // Boxes of bins are split at the weighted median of their longest channel until there are MAX_COLORS boxes (or none can split).
    private fun medianCut(): IntArray {
        val boxes = ArrayList<Box>()
        val all = IntArray(binCount()).let { bins ->
            var size = 0
            for (bin in counts.indices) if (counts[bin] > 0) bins[size++] = bin
            bins.copyOf(size)
        }
        boxes += Box(all)
        while (boxes.size < MAX_COLORS) {
            val target = boxes.filter { it.bins.size > 1 }.maxByOrNull { it.priority() } ?: break
            boxes.remove(target)
            val (low, high) = target.split()
            boxes += low
            boxes += high
        }
        return IntArray(boxes.size) { boxes[it].average() }
    }

    private inner class Box(val bins: IntArray) {
        private fun channelOf(bin: Int, channel: Int): Int = when (channel) {
            0 -> bin shr 10
            1 -> (bin shr 5) and 0x1F
            else -> bin and 0x1F
        }

        private fun rangeOf(channel: Int): Int {
            var low = Int.MAX_VALUE
            var high = Int.MIN_VALUE
            for (bin in bins) {
                val level = channelOf(bin, channel)
                if (level < low) low = level
                if (level > high) high = level
            }
            return high - low
        }

        private fun longestChannel(): Int = (0..2).maxByOrNull { rangeOf(it) } ?: 0

        private fun population(): Long = bins.sumOf { counts[it].toLong() }

        /** Which box to split next: many pixels spread over a wide color range first, so busy photos keep their variety and flat areas don't hog entries. */
        fun priority(): Long = population() * (rangeOf(longestChannel()) + 1)

        fun split(): Pair<Box, Box> {
            val channel = longestChannel()
            val keys = LongArray(bins.size) { (channelOf(bins[it], channel).toLong() shl 32) or bins[it].toLong() }
            keys.sort()
            val half = population() / 2
            var running = 0L
            var cut = 1
            for (index in keys.indices) {
                running += counts[(keys[index] and 0xFFFFFFFFL).toInt()]
                if (running >= half) {
                    cut = (index + 1).coerceIn(1, keys.size - 1)
                    break
                }
            }
            val ordered = IntArray(keys.size) { (keys[it] and 0xFFFFFFFFL).toInt() }
            return Box(ordered.copyOfRange(0, cut)) to Box(ordered.copyOfRange(cut, ordered.size))
        }

        fun average(): Int {
            var count = 0L
            var red = 0L
            var green = 0L
            var blue = 0L
            for (bin in bins) {
                count += counts[bin]
                red += sumRed[bin]
                green += sumGreen[bin]
                blue += sumBlue[bin]
            }
            if (count == 0L) return 0
            fun mean(sum: Long) = ((sum + count / 2) / count).toInt()
            return (mean(red) shl 16) or (mean(green) shl 8) or mean(blue)
        }
    }
}
