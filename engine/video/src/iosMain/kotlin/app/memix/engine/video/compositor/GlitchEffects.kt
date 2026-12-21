package app.memix.engine.video.compositor

import app.memix.core.domain.image.EffectNoise
import app.memix.core.domain.image.GlitchMath
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage
import platform.CoreImage.CIVector

/** The Glitch tab (P4-06b): `GlitchShaders` on Core Image, every number from `GlitchMath` and `EffectNoise`. Render queue only. */
@OptIn(ExperimentalForeignApi::class)
internal class GlitchEffects(private val run: EffectRunner) {
    // Refilled in place each frame: a burst's slices and the tear band.
    private val slices = FloatArray(GlitchMath.MAX_SLICES * GlitchMath.SLICE_FLOATS)
    private val tear = FloatArray(TEAR_FLOATS)
    private val noSlice: CIVector = vector3(0f, 0f, 0f)

    /** Glitch, RGB split and Tear: one sideways-shift pass; what the effect doesn't use is zero. */
    fun shifted(effectId: String, strength: Float, tauSeconds: Float, source: CIImage, timeUs: Long): CIImage {
        var split = 0f
        slices.fill(0f)
        GlitchMath.noTear(run.height, tear)
        when (effectId) {
            // Outside a burst the slices stay empty and the split zero: the pass would copy the frame, so it isn't run.
            "glitch" -> {
                if (!GlitchMath.slices(EffectNoise.frameIndex(timeUs), strength, run.width, run.height, slices)) return source
                split = GlitchMath.glitchSplitPx(strength, run.width)
            }
            "rgb_split" -> split = GlitchMath.rgbSplitPx(strength, run.width)
            else -> GlitchMath.tearBand(tauSeconds, strength, run.width, run.height, tear)
        }
        val arguments = arrayOfNulls<Any?>(FIXED_ARGUMENTS + GlitchMath.MAX_SLICES)
        arguments[0] = run.size
        arguments[1] = vector3(tear[0], tear[1], tear[2])
        arguments[2] = split
        for (i in 0 until GlitchMath.MAX_SLICES) arguments[FIXED_ARGUMENTS + i] = sliceVector(i)
        return run.reading(EffectKernels.shift, "shift", source, *arguments)
    }

    fun pixelated(strength: Float, source: CIImage): CIImage = run.reading(
        EffectKernels.pixelate, "pixelate", source,
        run.size, GlitchMath.pixelBlockPx(strength, run.shortSide), GlitchMath.pixelMix(strength),
    )

    /** Static: the noise table's field of the frame's 1/30 s index added at 60% x strength. */
    fun staticNoise(strength: Float, source: CIImage, timeUs: Long): CIImage =
        noised(GlitchMath.STATIC_AMOUNT * strength, EffectNoise.STATIC_SEED, EffectNoise.frameIndex(timeUs), source)

    /** The table's field of frame [frame] and [seed] added at [amplitude] (Static, Film grain). */
    fun noised(amplitude: Float, seed: Int, frame: Int, source: CIImage): CIImage =
        run.withTable(EffectKernels.noise, "noise", source, EffectTables.noise, false, run.size, run.noiseField(seed, frame), amplitude)

    private fun sliceVector(index: Int): CIVector {
        val at = index * GlitchMath.SLICE_FLOATS
        return if (slices[at + 1] == 0f) noSlice else vector3(slices[at], slices[at + 1], slices[at + 2])
    }

    private companion object {
        const val TEAR_FLOATS = 3
        const val FIXED_ARGUMENTS = 3
    }
}
