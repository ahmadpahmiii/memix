package app.memix.engine.video.compositor

import app.memix.core.domain.image.BlurMath
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage

/**
 * The Blur tab (P4-06b): `BlurShaders` on Core Image, every number from `BlurMath`. Blur, Tilt blur and Soft focus work on a quarter-size copy, as Android's do: the 4 x 4
 * average ([EffectKernels.blurDown]), a Gaussian of the copy's sigma, then the mix over the full frame, which reads the copy scaled up by the linear filter. Radial blur and
 * Smear are one pass of 16 taps on the full frame. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class BlurEffects(private val run: EffectRunner) {
    private val tiltBand = vector2((BlurMath.TILT_BAND - BlurMath.TILT_FEATHER) / 2f, (BlurMath.TILT_BAND + BlurMath.TILT_FEATHER) / 2f)

    fun blurred(effectId: String, strength: Float, source: CIImage): CIImage {
        val soft = effectId == "soft_focus"
        val share = when (effectId) {
            "blur" -> BlurMath.BLUR_SIGMA
            "tilt_blur" -> BlurMath.TILT_SIGMA
            else -> BlurMath.SOFT_SIGMA
        }
        // Soft focus's blur is always its full width; its strength is the mix.
        val sigmaPx = BlurMath.sigmaPx(share, if (soft) 1f else strength, run.shortSide)
        val low = run.lowCopy(EffectKernels.blurDown, "blurDown", source, run.size, run.lowSize) ?: return source
        val copy = run.blurredLow(low, BlurMath.copySigma(sigmaPx).toDouble())
        if (effectId == "tilt_blur") {
            return run.mixingLow(EffectKernels.tiltMix, "tiltMix", source, copy, run.size, run.lowSize, tiltBand, BlurMath.fadeIn(sigmaPx, run.shortSide))
        }
        val blend = if (soft) BlurMath.SOFT_MIX * strength else BlurMath.fadeIn(sigmaPx, run.shortSide)
        val brightness = if (soft) 1f + BlurMath.SOFT_BRIGHTNESS * strength else 1f
        return run.mixingLow(EffectKernels.blurMix, "blurMix", source, copy, run.size, run.lowSize, blend, brightness)
    }

    /** Radial blur: 16 taps from the pixel toward the centre, as far as 12% of the way x strength. */
    fun radial(strength: Float, source: CIImage): CIImage = run.reading(EffectKernels.radial, "radial", source, run.size, BlurMath.RADIAL_LENGTH * strength)

    /** Smear: 16 taps along the row over 8% of the width x strength, centred on the pixel. */
    fun smeared(strength: Float, source: CIImage): CIImage = run.reading(EffectKernels.smear, "smear", source, BlurMath.SMEAR_LENGTH * run.width * strength)
}
