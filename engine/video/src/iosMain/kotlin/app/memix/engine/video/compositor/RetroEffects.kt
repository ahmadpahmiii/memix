package app.memix.engine.video.compositor

import app.memix.core.domain.image.EffectNoise
import app.memix.core.domain.image.RetroMath
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage

/** The Retro tab (P4-06b): `RetroShaders` on Core Image, every number from `RetroMath` and `EffectNoise`. Film grain is Static's kernel. Render queue only. */
@OptIn(ExperimentalForeignApi::class)
internal class RetroEffects(private val run: EffectRunner) {
    private val noiseFloor = GlitchEffects(run)

    /** VHS in one pass: colour offset and softening, the tracking band, the scan rows and the noise table's field. */
    fun vhs(strength: Float, tauSeconds: Float, source: CIImage, timeUs: Long): CIImage {
        val frame = EffectNoise.frameIndex(timeUs)
        val band = FloatArray(BAND_FLOATS)
        RetroMath.vhsBand(tauSeconds, strength, frame, run.width, run.height, band)
        val look = vector4(
            RetroMath.VHS_CHROMA * run.width * strength,
            RetroMath.VHS_SOFT_PX * strength,
            RetroMath.VHS_SCAN_ROW_PX * RetroMath.patternUnitPx(run.height),
            RetroMath.VHS_SCAN_DARKEN * strength,
        )
        return run.withTable(
            EffectKernels.vhs, "vhs", source, EffectTables.noise, true,
            run.size, vector3(band[0], band[1], band[2]), look, run.noiseField(EffectNoise.VHS_SEED, frame), RetroMath.VHS_NOISE * strength,
        )
    }

    /** Film grain: the noise table's field of the 1/24 s step, at sigma 0.1 x strength (as a flat amplitude). */
    fun filmGrain(strength: Float, source: CIImage, timeUs: Long): CIImage =
        noiseFloor.noised(RetroMath.grainAmplitude(strength), EffectNoise.GRAIN_SEED, EffectNoise.grainFrameIndex(timeUs), source)

    fun oldScreen(strength: Float, source: CIImage): CIImage = run.reading(
        EffectKernels.oldScreen, "oldScreen", source,
        run.size,
        vector3(RetroMath.SCREEN_BEND * strength, 1f - RetroMath.SCREEN_MASK * strength, RetroMath.SCREEN_VIGNETTE * strength),
        RetroMath.patternUnitPx(run.height),
    )

    fun fisheye(strength: Float, source: CIImage): CIImage = run.reading(EffectKernels.fisheye, "fisheye", source, run.size, RetroMath.FISHEYE_K * strength)

    fun mirror(strength: Float, source: CIImage): CIImage = run.reading(EffectKernels.mirror, "mirror", source, RetroMath.mirrorFoldPx(strength, run.width))

    private companion object {
        const val BAND_FLOATS = 3
    }
}
