package app.memix.engine.video.compositor

import app.memix.core.domain.image.EffectMath
import app.memix.core.domain.image.ImagePipelineRules
import app.memix.core.domain.image.RetroMath
import app.memix.core.domain.image.SharedEffects
import app.memix.engine.video.SharedKernels
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIKernel

/**
 * The Core Image kernels of the video effects (P4-06; the twins of `EffectShaders`, `GlitchShaders`, `BlurShaders` and `RetroShaders`). Source is in
 * `engine/video/kernels/effect_*.cikernel`; the rules are those of [PictureKernels] (made once on first use, a refusal is null and the effect then draws as the
 * picture untouched, said once). The effects that Core Image has a filter for with the same maths (the motion, the colour matrix, the Gaussian blur) are not here.
 */
@OptIn(ExperimentalForeignApi::class)
internal object EffectKernels {
    val spotlight: CIKernel? by lazy { made(KernelSources.EFFECT_SPOTLIGHT) }
    val sunLeak: CIKernel? by lazy { made(KernelSources.EFFECT_SUN_LEAK) }
    val poster: CIKernel? by lazy { made(KernelSources.EFFECT_POSTER) }
    val glowDown: CIKernel? by lazy { made(KernelSources.EFFECT_GLOW_DOWN.withTokens("GLOW_THRESHOLD_LUMA" to EffectMath.GLOW_THRESHOLD_LUMA)) }
    val screenAdd: CIKernel? by lazy { made(KernelSources.EFFECT_SCREEN_ADD) }
    val fryColour: CIKernel? by lazy {
        made(
            KernelSources.EFFECT_FRY_COLOUR.withTokens(
                "DEEP_FRY_SATURATION" to ImagePipelineRules.DEEP_FRY_SATURATION,
                "DEEP_FRY_CONTRAST" to ImagePipelineRules.DEEP_FRY_CONTRAST,
                "DEEP_FRY_TINT" to ImagePipelineRules.DEEP_FRY_TINT,
                "DEEP_FRY_GRAIN" to ImagePipelineRules.DEEP_FRY_GRAIN,
            ),
        )
    }
    val shift: CIKernel? by lazy { made(KernelSources.EFFECT_SHIFT) }
    val pixelate: CIKernel? by lazy { made(KernelSources.EFFECT_PIXELATE) }
    val noise: CIKernel? by lazy { made(KernelSources.EFFECT_NOISE) }
    val blurDown: CIKernel? by lazy { made(KernelSources.EFFECT_BLUR_DOWN) }
    val blurMix: CIKernel? by lazy { made(KernelSources.EFFECT_BLUR_MIX) }
    val tiltMix: CIKernel? by lazy { made(KernelSources.EFFECT_TILT_MIX) }
    val radial: CIKernel? by lazy { made(KernelSources.EFFECT_RADIAL) }
    val smear: CIKernel? by lazy { made(KernelSources.EFFECT_SMEAR) }
    val vhs: CIKernel? by lazy { made(KernelSources.EFFECT_VHS) }
    val oldScreen: CIKernel? by lazy {
        made(
            KernelSources.EFFECT_OLD_SCREEN.withTokens(
                "SCREEN_VIGNETTE_NEAR" to RetroMath.SCREEN_VIGNETTE_NEAR,
                "SCREEN_VIGNETTE_FAR" to RetroMath.SCREEN_VIGNETTE_FAR,
            ),
        )
    }
    val fisheye: CIKernel? by lazy { made(KernelSources.EFFECT_FISHEYE) }
    val mirror: CIKernel? by lazy { made(KernelSources.EFFECT_MIRROR) }

    // The texts both phones share (L-47), by their name.
    private val shared: Map<String, Lazy<CIKernel?>> = SharedKernels.effects.mapValues { (_, text) -> lazy { made(text) } }

    /** The kernel of the shared effect text [name] (`SharedEffects.drawnBy`); null when there is none or Core Image refused it. */
    fun sharedOf(name: String): CIKernel? = shared[name]?.value

    /** Makes the kernels the effects [ids] draw with, off the render queue, so the first frame of an effect doesn't parse source. */
    fun prepare(ids: Collection<String>) {
        for (id in ids) when (id) {
            "spotlight" -> spotlight
            "sun_leak" -> sunLeak
            "poster" -> poster
            "glow" -> {
                glowDown
                screenAdd
            }
            "deep_fry" -> fryColour
            "glitch", "rgb_split", "tear" -> shift
            "pixelate" -> pixelate
            "static", "film_grain" -> noise
            "blur", "soft_focus" -> {
                blurDown
                blurMix
            }
            "tilt_blur" -> {
                blurDown
                tiltMix
            }
            "radial_blur" -> radial
            "smear" -> smear
            "vhs" -> vhs
            "old_screen" -> oldScreen
            "fisheye" -> fisheye
            "mirror" -> mirror
            else -> SharedEffects.drawnBy(id)?.let(::sharedOf)
        }
    }

    /** Makes the noise table the random effects read (Static, Film grain, VHS). Deep-fry's grain depends on the frame size and is made by its stage on first use. */
    fun prepareTables(ids: Collection<String>) {
        if (ids.any { it == "static" || it == "film_grain" || it == "vhs" }) EffectTables.noise
    }

    private fun made(source: String): CIKernel? = PictureKernels.general(source)
}
