package app.memix.engine.video.voice

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import platform.Accelerate.vDSP_vsma

@OptIn(ExperimentalForeignApi::class)
internal actual fun addWeighted(to: FloatArray, toAt: Int, from: FloatArray, at: IntArray, weights: FloatArray, terms: Int, count: Int) {
    to.usePinned { sums ->
        val sum = sums.addressOf(toAt)
        from.usePinned { source ->
            for (term in 0 until terms) vDSP_vsma(source.addressOf(at[term]), 1, weights.refTo(term), sum, 1, sum, 1, count.convert())
        }
    }
}
