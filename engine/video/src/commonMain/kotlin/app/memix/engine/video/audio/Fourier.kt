package app.memix.engine.video.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The Fourier transform of [size] complex numbers, a power of two, in place. Allocates nothing after construction. */
internal class Fourier(private val size: Int) {
    private val cosines = FloatArray(size / 2) { cos(2 * PI * it / size).toFloat() }
    private val sines = FloatArray(size / 2) { sin(2 * PI * it / size).toFloat() }
    private val swaps = IntArray(size).also { swaps ->
        for (i in 1 until size) swaps[i] = (swaps[i / 2] / 2) or (if (i % 2 == 1) size / 2 else 0)
    }

    fun forward(re: FloatArray, im: FloatArray) {
        for (i in 0 until size) {
            val j = swaps[i]
            if (j <= i) continue
            val r = re[i]
            re[i] = re[j]
            re[j] = r
            val m = im[i]
            im[i] = im[j]
            im[j] = m
        }
        var half = 1
        while (half < size) {
            val step = size / (2 * half)
            for (start in 0 until size step 2 * half) {
                for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val c = cosines[k * step]
                    val s = sines[k * step]
                    val r = re[b] * c + im[b] * s
                    val m = im[b] * c - re[b] * s
                    re[b] = re[a] - r
                    im[b] = im[a] - m
                    re[a] += r
                    im[a] += m
                }
            }
            half *= 2
        }
    }

    /** The way back; the result is [size] times too large. */
    fun backward(re: FloatArray, im: FloatArray) = forward(im, re)
}
