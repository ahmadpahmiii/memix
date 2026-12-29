package app.memix.core.domain.image

import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Works out what a small, blurry or often saved picture looked like with more pixels, on the phone (L-69). */
interface PictureSharpener {
    /** [pixels] (ARGB, [width] by [height]; their alpha is not looked at) [factor] times as wide and as high, 2 or 4, and opaque. [onProgress] goes from 0 to 1. */
    suspend fun enlarge(pixels: IntArray, width: Int, height: Int, factor: Int, onProgress: (Float) -> Unit): IntArray
}

/** Pixels (ARGB) of a picture [width] by [height]. */
class HdPicture(val pixels: IntArray, val width: Int, val height: Int)

/** "Make HD" (L-69, docs/ux/specs/L-69-make-hd.md): a small picture becomes a big, sharp one. */
class MakeHdUseCase(private val sharpener: PictureSharpener) {
    /** [pixels] is a picture whose long side is at most [MOST_LONG_SIDE_PX]. Null when it couldn't be done. */
    suspend operator fun invoke(pixels: IntArray, width: Int, height: Int, onProgress: (Float) -> Unit): HdPicture? {
        val factor = if (max(width, height) * MOST_FACTOR <= MADE_LONG_SIDE_PX) MOST_FACTOR else MOST_FACTOR / 2
        val seeThrough = pixels.any { it ushr 24 != 255 }
        val colors = if (seeThrough) withContext(Dispatchers.Default) { spreadColors(pixels, width, height) } else pixels
        val made = try {
            sharpener.enlarge(colors, width, height, factor, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        if (seeThrough) withContext(Dispatchers.Default) { putAlpha(made, pixels, width, height, factor) }
        return HdPicture(made, width * factor, height * factor)
    }

    // A clear pixel has no color of its own (black, mostly), which would leave a dark line along the edge of the thing: it takes its neighbors'.
    private fun spreadColors(pixels: IntArray, width: Int, height: Int): IntArray {
        var now = pixels
        val known = BooleanArray(pixels.size) { pixels[it] ushr 24 != 0 }
        repeat(SPREAD_PX) {
            val next = now.copyOf()
            val reached = ArrayList<Int>()
            for (y in 0 until height) for (x in 0 until width) {
                val at = y * width + x
                if (known[at]) continue
                var red = 0
                var green = 0
                var blue = 0
                var count = 0
                for (ny in max(0, y - 1)..min(height - 1, y + 1)) for (nx in max(0, x - 1)..min(width - 1, x + 1)) {
                    val near = ny * width + nx
                    if (!known[near]) continue
                    red += now[near] shr 16 and 0xFF
                    green += now[near] shr 8 and 0xFF
                    blue += now[near] and 0xFF
                    count++
                }
                if (count == 0) continue
                next[at] = (red / count shl 16) or (green / count shl 8) or (blue / count)
                reached += at
            }
            reached.forEach { known[it] = true }
            now = next
        }
        return now
    }

    // The old picture's alpha, stretched smoothly over the new one.
    private fun putAlpha(made: IntArray, pixels: IntArray, width: Int, height: Int, factor: Int) {
        fun alpha(x: Int, y: Int) = pixels[y.coerceIn(0, height - 1) * width + x.coerceIn(0, width - 1)] ushr 24
        for (y in 0 until height * factor) for (x in 0 until width * factor) {
            val fromX = (x + 0.5f) / factor - 0.5f
            val fromY = (y + 0.5f) / factor - 0.5f
            val left = if (fromX < 0f) -1 else fromX.toInt()
            val top = if (fromY < 0f) -1 else fromY.toInt()
            val along = fromX - left
            val down = fromY - top
            val above = alpha(left, top) * (1f - along) + alpha(left + 1, top) * along
            val below = alpha(left, top + 1) * (1f - along) + alpha(left + 1, top + 1) * along
            val at = y * width * factor + x
            made[at] = (made[at] and 0xFFFFFF) or ((above * (1f - down) + below * down + 0.5f).toInt() shl 24)
        }
    }

    companion object {
        /** A picture longer than this has the pixels a post needs: there is nothing to win. */
        const val MOST_LONG_SIDE_PX = 1280

        private const val MADE_LONG_SIDE_PX = 2560
        private const val MOST_FACTOR = 4

        /** How far the network looks past a pixel. */
        private const val SPREAD_PX = 11
    }
}
