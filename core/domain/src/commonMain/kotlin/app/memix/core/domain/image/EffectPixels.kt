package app.memix.core.domain.image

import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The pixel helpers the CPU twins of the video effects share (`EffectMath`, `GlitchMath`, `BlurMath`, `RetroMath`): ARGB `Int`s, channels as 0 to 1 floats. */
internal object EffectPixels {
    const val OPAQUE = 0xFF000000.toInt()

    // The picture at the continuous point (x, y) (a pixel's center at +0.5) by bilinear filtering, the edge repeating: the sampler's linear filter and clamp-to-edge.
    fun bilinear(source: IntArray, width: Int, height: Int, x: Float, y: Float, out: FloatArray) {
        val fx = x - 0.5f
        val fy = y - 0.5f
        val x0 = floorOf(fx)
        val y0 = floorOf(fy)
        val tx = fx - x0
        val ty = fy - y0
        val left = x0.coerceIn(0, width - 1)
        val right = (x0 + 1).coerceIn(0, width - 1)
        val top = y0.coerceIn(0, height - 1) * width
        val bottom = (y0 + 1).coerceIn(0, height - 1) * width
        val a = source[top + left]
        val b = source[top + right]
        val c = source[bottom + left]
        val d = source[bottom + right]
        // A photo reads this many millions of times (L-62): the four shares once, then whole numbers.
        val shareD = tx * ty / 255f
        val shareB = tx / 255f - shareD
        val shareC = ty / 255f - shareD
        val shareA = 1f / 255f - shareB - ty / 255f
        out[0] = ((a shr 16) and 0xFF) * shareA + ((b shr 16) and 0xFF) * shareB + ((c shr 16) and 0xFF) * shareC + ((d shr 16) and 0xFF) * shareD
        out[1] = ((a shr 8) and 0xFF) * shareA + ((b shr 8) and 0xFF) * shareB + ((c shr 8) and 0xFF) * shareC + ((d shr 8) and 0xFF) * shareD
        out[2] = (a and 0xFF) * shareA + (b and 0xFF) * shareB + (c and 0xFF) * shareC + (d and 0xFF) * shareD
    }

    private fun floorOf(v: Float): Int = v.toInt().let { if (it > v) it - 1 else it }

    /**
     * Runs [band] over the rows of a picture [height] rows tall, in parts on all the cores: a whole photo is millions of pixels (L-62). A band has its
     * own scratch arrays.
     */
    suspend fun forRows(height: Int, band: (IntRange) -> Unit) = coroutineScope {
        for (from in 0 until height step BAND_ROWS) launch(Dispatchers.Default) { band(from until min(from + BAND_ROWS, height)) }
    }

    private const val BAND_ROWS = 64

    fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun red(p: Int): Float = ((p shr 16) and 0xFF) / 255f
    fun green(p: Int): Float = ((p shr 8) and 0xFF) / 255f
    fun blue(p: Int): Float = (p and 0xFF) / 255f

    fun pack(alphaFrom: Int, r: Float, g: Float, b: Float): Int = (alphaFrom and OPAQUE) or (to8(r) shl 16) or (to8(g) shl 8) or to8(b)

    fun to8(v: Float): Int = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

    fun rgbOf(rgb: Int): FloatArray = floatArrayOf(((rgb shr 16) and 0xFF) / 255f, ((rgb shr 8) and 0xFF) / 255f, (rgb and 0xFF) / 255f)
}
