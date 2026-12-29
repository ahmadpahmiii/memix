package app.memix.engine.video.compositor

import app.memix.core.domain.image.EffectMath
import app.memix.core.domain.image.ImagePipeline
import app.memix.core.domain.image.SharedEffects
import app.memix.core.domain.image.VideoLookMath
import app.memix.core.domain.project.effectStrength
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.PixelSize
import app.memix.engine.video.EffectSpan
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage
import platform.CoreImage.CIKernel
import platform.CoreImage.CIVector

/**
 * The video effects (P4-06, all 30), the twin of Android's composition-level `EffectsEffect`: over the whole composed frame, captions and stickers included, after the
 * captions and before the mark, so a Deep-fry fries the caption and the mark stays clean. Every frame it takes the effect items on at the frame's composition time (the
 * same time base as Android's presentation time), works out each one's strength from its envelope (`effectStrength`, shared), and draws the first [MAX_ACTIVE] with a
 * strength above 0 in lane order, each from the picture the one before made. With nothing active the picture is returned as it is.
 *
 * Every number comes from the shared `EffectMath`, `GlitchMath`, `BlurMath`, `RetroMath` and `EffectNoise` (commonMain, the same functions and hashes Android's shaders are
 * fed from), so a frame at a time has the same parameters. The pixels are Core Image's: the motion, the colour matrix and the Gaussian are built-in filters whose maths is the
 * shader's, the rest are kernels (`engine/video/kernels/effect_*.cikernel`). Heavy ones work at a quarter of the size, where Android does: the glow and the three Gaussian
 * blurs. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class EffectStage(frame: PixelSize, private val once: OnceLog) {
    private val run = EffectRunner(frame, once)
    private val glitches = GlitchEffects(run)
    private val blurs = BlurEffects(run)
    private val retros = RetroEffects(run)

    // What is active this frame, refilled in place: choosing the effects allocates nothing.
    private val activeIds = arrayOfNulls<String>(MAX_ACTIVE)
    private val activeStrengths = FloatArray(MAX_ACTIVE)
    private val activeTaus = FloatArray(MAX_ACTIVE)
    private val activeSpots = arrayOfNulls<EffectSpot>(MAX_ACTIVE)
    private val pose = EffectMath.MotionPose()
    private val matrix = FloatArray(MATRIX_FLOATS)
    private val numbers = FloatArray(SharedEffects.NUMBERS)
    private val sunColour = vector3(rgbShare(EffectMath.SUN_RGB shr RED_SHIFT), rgbShare(EffectMath.SUN_RGB shr GREEN_SHIFT), rgbShare(EffectMath.SUN_RGB))

    // Made on first use and kept for the frame size.
    @kotlin.concurrent.Volatile
    private var grain: ByteTable? = null
    private var fryDetail: FryDetail? = null

    /** [picture] with the effect items [spans] that are on at [timeUs] (composition time, µs) drawn over it; [picture] itself when none is. */
    fun apply(picture: CIImage, spans: List<EffectSpan>, timeUs: Long): CIImage {
        val active = collectActive(spans, timeUs)
        if (active == 0) return picture
        var drawn = picture.imageByCroppingToRect(run.frameRect)
        for (k in 0 until active) drawn = drawEffect(activeIds[k].orEmpty(), activeStrengths[k], activeTaus[k], activeSpots[k], drawn, timeUs)
        return drawn
    }

    /** Makes Deep-fry's grain when [spans] has the effect, on the building thread (it depends on the frame size, which the assets don't know). */
    fun prepare(spans: List<EffectSpan>) {
        if (grain == null && spans.any { it.effectId == "deep_fry" }) grain = EffectTables.grain(run.width, run.height, run.shortSide)
    }

    fun clear() {
        grain = null
        fryDetail = null
    }

    // The items in lane order that are on at [timeUs] with a strength above 0, up to MAX_ACTIVE; returns how many.
    private fun collectActive(spans: List<EffectSpan>, timeUs: Long): Int {
        var count = 0
        for (index in spans.indices) {
            if (count == MAX_ACTIVE) break
            val span = spans[index]
            val elapsedUs = timeUs - span.startUs
            val strength = effectStrength(span.envelope, span.intensity, span.durationUs, elapsedUs)
            if (strength <= 0f) continue
            activeIds[count] = span.effectId
            activeStrengths[count] = strength
            activeTaus[count] = elapsedUs / MICROS_PER_SECOND
            activeSpots[count] = span.spot
            count++
        }
        return count
    }

    private fun drawEffect(effectId: String, strength: Float, tau: Float, spot: EffectSpot?, source: CIImage, timeUs: Long): CIImage = when {
        EffectMath.motionPose(effectId, strength, tau, run.width, run.height, pose, spot) -> moved(source)
        EffectMath.colorTransform(effectId, strength, tau, matrix) -> colourMixed(source)
        effectId == "poster" -> poster(strength, source)
        effectId == "spotlight" -> spotlight(strength, source)
        effectId == "sun_leak" -> sunLeak(strength, tau, source)
        effectId == "glow" -> glow(strength, source)
        effectId == "deep_fry" -> deepFry(strength, source)
        SharedEffects.numbers(effectId, strength, tau, run.width, run.height, spot, numbers) -> shared(effectId, source)
        else -> drawSecondBatch(effectId, strength, tau, source, timeUs)
    }

    // The effects of L-47 with a drawing of their own: one text both phones share, with the eight numbers just filled.
    private fun shared(effectId: String, source: CIImage): CIImage {
        val name = SharedEffects.drawnBy(effectId).orEmpty()
        return run.reading(
            EffectKernels.sharedOf(name), name, source, run.size,
            vector4(numbers[0], numbers[1], numbers[2], numbers[3]), vector4(numbers[4], numbers[5], numbers[6], numbers[7]),
        )
    }

    // The effects of P4-06b.
    private fun drawSecondBatch(effectId: String, strength: Float, tau: Float, source: CIImage, timeUs: Long): CIImage = when (effectId) {
        "glitch", "rgb_split", "tear" -> glitches.shifted(effectId, strength, tau, source, timeUs)
        "pixelate" -> glitches.pixelated(strength, source)
        "static" -> glitches.staticNoise(strength, source, timeUs)
        "film_grain" -> retros.filmGrain(strength, source, timeUs)
        "blur", "tilt_blur", "soft_focus" -> blurs.blurred(effectId, strength, source)
        "radial_blur" -> blurs.radial(strength, source)
        "smear" -> blurs.smeared(strength, source)
        "vhs" -> retros.vhs(strength, tau, source, timeUs)
        "old_screen" -> retros.oldScreen(strength, source)
        "fisheye" -> retros.fisheye(strength, source)
        "mirror" -> retros.mirror(strength, source)
        // An id the catalog builds but this stage doesn't draw would be a bug: show the picture untouched rather than a hole.
        else -> source
    }

    // Motion: the output pixel looks up the picture scaled, turned and moved (EffectMath.motion): q = c + R(-turn) (p - c - shift) / scale, so the picture itself goes to
    // p = c + shift + scale R(turn) (q - c). The edge repeats, as the GL sampler's does; bilinear, as the shader's.
    private fun moved(source: CIImage): CIImage {
        val centerX = run.width / 2.0
        val centerY = run.height / 2.0
        val cosine = cos(pose.rotationRadians.toDouble()) * pose.scale
        val sine = sin(pose.rotationRadians.toDouble()) * pose.scale
        val map = Affine(
            a = cosine, b = sine, c = -sine, d = cosine,
            tx = centerX + pose.dx - (cosine * centerX - sine * centerY),
            ty = centerY + pose.dy - (sine * centerX + cosine * centerY),
        )
        return source.imageByClampingToExtent().placedBy(map, run.height.toDouble(), run.height.toDouble()).imageByCroppingToRect(run.frameRect)
    }

    // Flash, Light pulse, Negative, Mono and Duotone: out = clamp(M x rgb + shift), the rows of M in the first nine floats (EffectMath.colorTransform), the shift in the last three.
    private fun colourMixed(source: CIImage): CIImage = mixedByMatrix(source).imageByApplyingFilter("CIColorClamp", emptyMap<Any?, Any?>())

    // CIColorClamp (0 to 1 by default) after the matrix: Android clamps after every pass, which two stacked colour effects would otherwise differ by.
    private fun mixedByMatrix(source: CIImage): CIImage = source.imageByApplyingFilter(
        "CIColorMatrix",
        mapOf<Any?, Any?>(
            "inputRVector" to CIVector.vectorWithX(matrix[0].toDouble(), matrix[1].toDouble(), matrix[2].toDouble(), 0.0),
            "inputGVector" to CIVector.vectorWithX(matrix[3].toDouble(), matrix[4].toDouble(), matrix[5].toDouble(), 0.0),
            "inputBVector" to CIVector.vectorWithX(matrix[6].toDouble(), matrix[7].toDouble(), matrix[8].toDouble(), 0.0),
            "inputAVector" to CIVector.vectorWithX(0.0, 0.0, 0.0, 1.0),
            "inputBiasVector" to CIVector.vectorWithX(matrix[9].toDouble(), matrix[10].toDouble(), matrix[11].toDouble(), 0.0),
        ),
    )

    private fun poster(strength: Float, source: CIImage): CIImage = run.perPixel(EffectKernels.poster, "poster", source, EffectMath.posterLevels(strength) - 1f)

    private fun spotlight(strength: Float, source: CIImage): CIImage = run.perPixel(
        EffectKernels.spotlight, "spotlight", source,
        run.size, vector3(EffectMath.spotlightRadius(strength), EffectMath.SPOTLIGHT_DARKEN * strength, EffectMath.SPOTLIGHT_EDGE),
    )

    private fun sunLeak(strength: Float, tau: Float, source: CIImage): CIImage = run.perPixel(
        EffectKernels.sunLeak, "sunLeak", source,
        run.size, vector3(EffectMath.sunCenterX(tau, run.width), EffectMath.SUN_RADIUS * run.shortSide, EffectMath.SUN_AMOUNT * strength), sunColour,
    )

    // Four passes: the thresholded quarter-size copy, its blur (a Gaussian, rows then columns on Android, one filter here), the screen-add over the frame.
    private fun glow(strength: Float, source: CIImage): CIImage {
        val low = run.lowCopy(EffectKernels.glowDown, "glowDown", source, run.size, run.lowSize) ?: return source
        val blurred = run.blurredLow(low, EffectMath.glowSigma(run.shortSide).toDouble())
        return run.mixingLow(EffectKernels.screenAdd, "screenAdd", source, blurred, run.size, run.lowSize, EffectMath.GLOW_AMOUNT * strength)
    }

    // Two passes: the photo editor's colour recipe with its grain, then the hard sharpen (the video look's unsharp mask kernel).
    private fun deepFry(strength: Float, source: CIImage): CIImage {
        val table = grain ?: EffectTables.grain(run.width, run.height, run.shortSide).also { grain = it }
        val cell = ImagePipeline.grainCellPx(run.shortSide.toFloat())
        val coloured = run.withTable(
            EffectKernels.fryColour, "fryColour", source, table, false,
            run.size, vector3(table.widthCells.toFloat(), table.heightCells.toFloat(), cell), strength,
        )
        val detail = fryDetail ?: makeFryDetail().also { fryDetail = it }
        val kernel = detail.kernel
        if (kernel == null) {
            once.say("fry-detail", "The Deep-fry sharpen kernel was refused: the effect draws without it")
            return coloured
        }
        return kernel.applied(
            once, "fryDetail", run.frameRect, detail.reach, coloured.imageByClampingToExtent(), EffectMath.FRY_SHARPEN * strength,
        ) ?: coloured
    }

    private fun makeFryDetail(): FryDetail {
        val taps = VideoLookMath.sharpenTaps(VideoLookMath.sharpenKernel(VideoLookMath.sharpenRadiusPx(run.shortSide.toFloat())))
        val reach = (taps.offsets.maxOf { abs(it) } + 1f).roundToInt().toDouble()
        return FryDetail(PictureKernels.lookDetail(PictureKernels.Detail.SHARPEN, taps), reach)
    }

    private class FryDetail(val kernel: CIKernel?, val reach: Double)

    private fun rgbShare(channel: Int): Float = (channel and BYTE_MASK) / BYTE_MAX

    private companion object {
        const val MAX_ACTIVE = 3
        const val MATRIX_FLOATS = 12
        const val MICROS_PER_SECOND = 1_000_000f
        const val RED_SHIFT = 16
        const val GREEN_SHIFT = 8
        const val BYTE_MASK = 0xFF
        const val BYTE_MAX = 255f
    }
}
