package app.memix.engine.video.compositor

import app.memix.core.domain.image.ColorGradeMath
import app.memix.core.domain.image.ImagePipelineRules
import app.memix.core.domain.image.Lut
import app.memix.core.domain.image.VideoLookMath
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.ColorGrade
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreImage.CIImage
import platform.CoreImage.CIKernel
import platform.Foundation.NSData
import platform.Foundation.create

/**
 * A clip's filter and adjustments (P4-07; spec docs/ux/specs/P4-07-video-filters-addendum.md → How it draws), in two passes over the clip's own picture, as on Android:
 *
 * 1. per pixel, `LookColorEffect`: brightness, contrast, saturation, warmth (each clamped, `look_colour.cikernel`), then the filter's table at its intensity;
 * 2. the neighbourhood, `LookDetailEffect`: sharpen, then vignette (`look_sharpen`, `look_vignette` or `look_sharpen_vignette`, whichever the look needs).
 *
 * The table goes through `CIColorCube`, which samples trilinearly as [Lut.sample] does. The intensity is folded into the cube: `mix(c, table(c), t)` is linear in the
 * table, so a cube of `(1 - t) x identity + t x table` gives the same colour with one lookup and no second pass; at 0% it is not applied at all, so the picture is the
 * input. The cube is made when the filter or its intensity changes (about 36,000 lattice points, in one reused array), never per frame. The adjustments' kernel is
 * skipped when they are all neutral and only a filter is set. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class LookStage(private val luts: LutLibrary, private val once: OnceLog) {
    private var lastColourLook: ClipLook? = null
    private var colourArguments: Array<Any?> = emptyArray()

    // The last few cubes by filter and intensity (the strip moves one intensity at a time), least recently used out; one array builds them all.
    private val cubes = ArrayList<Cube>()
    private val cubeScratch by lazy { FloatArray(Lut.SIZE * Lut.SIZE * Lut.SIZE * CHANNELS) }
    private var tick = 0L

    // The last few color grades' cubes, least recently used first: the clips of one frame share this stage, so one place would be made again on every frame.
    private val gradeCubes = LinkedHashMap<ColorGrade, NSData>()

    // One kernel per picture size and variant (the blur's taps depend on the size); a refused kernel is kept as null so it isn't parsed again every frame.
    private val detailKernels = LinkedHashMap<Long, DetailKernel>()
    private var lastDetailLook: ClipLook? = null
    private var detailAmount = 0f
    private var detailVignette = 0f

    /** [picture] (which starts at (0, 0) and is [widthPx] x [heightPx]) with [look] applied; [picture] itself when the look changes nothing. */
    fun apply(picture: CIImage, look: ClipLook, widthPx: Int, heightPx: Int): CIImage {
        var drawn = picture
        if (adjusts(look)) drawn = adjusted(drawn, look)
        gradeDataOf(look)?.let { drawn = drawn.throughCube(it) }
        if ((look.filter?.intensity ?: 0f) > 0f) drawn = withFilter(drawn, look)
        if (look.adjust.sharpen > 0f || look.adjust.vignette > 0f) drawn = detail(drawn, look, widthPx, heightPx)
        return drawn
    }

    fun clear() {
        cubes.clear()
        detailKernels.clear()
        lastColourLook = null
        lastDetailLook = null
        gradeCubes.clear()
    }

    private fun adjusts(look: ClipLook): Boolean {
        val adjust = look.adjust
        return adjust.brightness != 0f || adjust.contrast != 0f || adjust.saturation != 0f || adjust.warmth != 0f
    }

    private fun adjusted(picture: CIImage, look: ClipLook): CIImage {
        val kernel = PictureKernels.lookColour
        if (kernel == null) {
            once.say("look-kernel", "The look kernel was refused: clips are drawn without adjustments")
            return picture
        }
        if (look !== lastColourLook) {
            lastColourLook = look
            colourArguments = colourArgumentsOf(look)
        }
        return kernel.applied(once, "lookColour", picture, *colourArguments) ?: picture
    }

    // Each adjustment is the number the photo path's step multiplies or adds with; zero adjustments are the identity (shift 0, factors 1).
    private fun colourArgumentsOf(look: ClipLook): Array<Any?> {
        val adjust = look.adjust
        return arrayOf(
            adjust.brightness * ImagePipelineRules.BRIGHTNESS_SPAN,
            1f + adjust.contrast,
            1f + adjust.saturation,
            1f + ImagePipelineRules.WARMTH_SPAN * adjust.warmth,
            1f - ImagePipelineRules.WARMTH_SPAN * adjust.warmth,
        )
    }

    private fun withFilter(picture: CIImage, look: ClipLook): CIImage {
        val filter = look.filter ?: return picture
        val intensity = filter.intensity.coerceIn(0f, 1f)
        val table = luts.tableOf(filter.id)
        if (table == null) {
            once.say("lut-${filter.id}", "Filter '${filter.id}' is not loaded: drawn without it")
            return picture
        }
        val data = cubeFor(filter.id, table, intensity)
        return picture.throughCube(data)
    }

    private fun CIImage.throughCube(data: NSData): CIImage =
        imageByApplyingFilter("CIColorCube", mapOf<Any?, Any?>("inputCubeDimension" to Lut.SIZE, "inputCubeData" to data))

    // The color grade's cube (L-19); null when it changes nothing.
    private fun gradeDataOf(look: ClipLook): NSData? {
        val grade = look.adjust.grade
        val data = gradeCubes.remove(grade) ?: ColorGradeMath.tableOf(grade)?.let { cubeData(it, intensity = 1f) } ?: return null
        gradeCubes[grade] = data
        if (gradeCubes.size > MAX_CUBES) gradeCubes.remove(gradeCubes.keys.first())
        return data
    }

    private fun cubeFor(id: String, table: Lut, intensity: Float): NSData {
        val bits = intensity.toRawBits()
        val kept = cubes.firstOrNull { it.id == id && it.table === table && it.intensityBits == bits }
        if (kept != null) {
            kept.lastUsed = ++tick
            return kept.data
        }
        if (cubes.size >= MAX_CUBES) cubes.remove(cubes.minBy { it.lastUsed })
        return Cube(id, table, bits, cubeData(table, intensity), ++tick).also { cubes += it }.data
    }

    // The table's lattice, red fastest, then green, then blue (Lut's layout and CIColorCube's), as premultiplied RGBA floats of the identity mixed with the table.
    private fun cubeData(table: Lut, intensity: Float): NSData {
        val size = Lut.SIZE
        val last = (size - 1).toFloat()
        val values = cubeScratch
        var at = 0
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
            values[at++] = identityMix(r / last, table.at(r, g, b, 0) / BYTE_MAX, intensity)
            values[at++] = identityMix(g / last, table.at(r, g, b, 1) / BYTE_MAX, intensity)
            values[at++] = identityMix(b / last, table.at(r, g, b, 2) / BYTE_MAX, intensity)
            values[at++] = 1f
        }
        return values.usePinned { NSData.create(bytes = it.addressOf(0), length = (values.size * Float.SIZE_BYTES).toULong()) }
    }

    private fun identityMix(identity: Float, filtered: Float, intensity: Float): Float = identity + (filtered - identity) * intensity

    private fun detail(picture: CIImage, look: ClipLook, widthPx: Int, heightPx: Int): CIImage {
        if (look !== lastDetailLook) {
            lastDetailLook = look
            detailAmount = look.adjust.sharpen * ImagePipelineRules.SHARPEN_AMOUNT
            detailVignette = look.adjust.vignette
        }
        val sharpens = detailAmount > 0f
        val vignettes = detailVignette > 0f
        if (!sharpens && !vignettes) return picture
        val variant = when {
            sharpens && vignettes -> PictureKernels.Detail.BOTH
            sharpens -> PictureKernels.Detail.SHARPEN
            else -> PictureKernels.Detail.VIGNETTE
        }
        val width = max(widthPx, 1)
        val height = max(heightPx, 1)
        val made = detailKernelOf(variant, width, height)
        val kernel = made.kernel
        if (kernel == null) {
            once.say("detail-${variant.name}", "The $variant look kernel was refused: clips are drawn without it")
            return picture
        }
        val size = vector2(width.toFloat(), height.toFloat())
        val centerX = (width - 1) / 2f
        val centerY = (height - 1) / 2f
        val halfDiagonal = max(sqrt(centerX * centerX + centerY * centerY), 1f)
        // The blur reads past the picture's edge as the edge itself, like the shader's sampler (clamp to edge).
        val name = "look$variant"
        return when (variant) {
            PictureKernels.Detail.SHARPEN -> kernel.applied(once, name, picture.extent(), made.reach, picture.imageByClampingToExtent(), detailAmount)
            PictureKernels.Detail.VIGNETTE -> kernel.applied(once, name, picture.extent(), 0.0, picture, size, halfDiagonal, detailVignette)
            PictureKernels.Detail.BOTH -> kernel.applied(once, name, picture.extent(), made.reach, picture.imageByClampingToExtent(), detailAmount, size, halfDiagonal, detailVignette)
        } ?: picture
    }

    private fun detailKernelOf(variant: PictureKernels.Detail, width: Int, height: Int): DetailKernel {
        val key = ((width.toLong() shl SIZE_KEY_SHIFT) or height.toLong()) * VARIANTS + variant.ordinal
        detailKernels[key]?.let { return it }
        if (detailKernels.size >= MAX_DETAIL_KERNELS) detailKernels.remove(detailKernels.keys.first())
        val taps = VideoLookMath.sharpenTaps(VideoLookMath.sharpenKernel(VideoLookMath.sharpenRadiusPx(min(width, height).toFloat())))
        val reach = (taps.offsets.maxOf { abs(it) } + 1f).roundToInt().toDouble()
        return DetailKernel(PictureKernels.lookDetail(variant, taps), reach).also { detailKernels[key] = it }
    }

    private class Cube(val id: String, val table: Lut, val intensityBits: Int, val data: NSData, var lastUsed: Long)

    private class DetailKernel(val kernel: CIKernel?, val reach: Double)

    private companion object {
        const val CHANNELS = 4
        const val BYTE_MAX = 255f
        const val SIZE_KEY_SHIFT = 32
        const val VARIANTS = 3
        const val MAX_DETAIL_KERNELS = 6
        const val MAX_CUBES = 4
    }
}
