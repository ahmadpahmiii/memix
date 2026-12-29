package app.memix.engine.video.steady

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Makes a small upright gray picture from the brightness a decoder gives (L-58). The coded picture is [codedWidth] x [codedHeight]; [a], [b], [c] and [d] are the file's turn, 0, 1 or -1 each, as in
 * `CGAffineTransform`: a coded place (x, y) is shown at (a x + c y, b x + d y). Every small pixel is the average of [taps] x [taps] places spread over what it covers: taking one place only would
 * make the edges jump by whole pixels, which looks like shake. A bigger picture has less to average and more to work out, and takes fewer.
 */
internal class GrayShrinker(private val codedWidth: Int, private val codedHeight: Int, private val a: Int, private val b: Int, private val c: Int, private val d: Int, longSidePx: Int) {
    private val taps = if (longSidePx > SMALL_PX) FEW_TAPS else TAPS
    private val scale = min(1f, longSidePx.toFloat() / max(codedWidth, codedHeight))
    private val smallWidth = max(1, (codedWidth * scale).roundToInt())
    private val smallHeight = max(1, (codedHeight * scale).roundToInt())
    private val columns = IntArray(smallWidth * taps) { placeOf(it, smallWidth, codedWidth) }

    val width: Int = if (a == 0) smallHeight else smallWidth
    val height: Int = if (a == 0) smallWidth else smallHeight

    /**
     * The picture, rows from the top. [readRow] fills an array of [rowBytes] with a coded row's bytes; the brightness of pixel x is its byte `x * pixelBytes`, plus one when a pixel has two (the
     * high byte of ten bits).
     */
    fun shrink(rowBytes: Int, pixelBytes: Int, readRow: (row: Int, into: ByteArray) -> Unit): FloatArray {
        val row = ByteArray(rowBytes)
        val sums = IntArray(smallWidth * smallHeight)
        for (tap in 0 until smallHeight * taps) {
            readRow(placeOf(tap, smallHeight, codedHeight), row)
            val line = tap / taps * smallWidth
            for (i in columns.indices) sums[line + i / taps] += row[columns[i] * pixelBytes + pixelBytes - 1].toInt() and BYTE
        }
        val out = FloatArray(width * height)
        for (y in 0 until height) for (x in 0 until width) {
            // From the middle, in halves, so that a turn needs no rounding; the turn undone is the turn with its two sides swapped.
            val u = 2 * x - width + 1
            val v = 2 * y - height + 1
            val i = (a * u + b * v + smallWidth - 1) / 2
            val j = (c * u + d * v + smallHeight - 1) / 2
            out[y * width + x] = sums[j * smallWidth + i] / (taps * taps).toFloat()
        }
        return out
    }

    private fun placeOf(tap: Int, small: Int, coded: Int): Int = ((tap + 0.5f) * coded / (small * taps)).toInt().coerceAtMost(coded - 1)

    private companion object {
        const val TAPS = 4
        const val FEW_TAPS = 2
        const val SMALL_PX = 480
        const val BYTE = 0xFF
    }
}
