package app.memix.engine.video.compositor

import app.memix.core.domain.image.ImagePipelineRules
import app.memix.core.domain.image.Lut
import app.memix.core.domain.image.VideoLookMath
import app.memix.core.model.project.ClipLook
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
 * 1. per pixel, `LookColorEffect`: brightness, contrast, saturation, warmth (each clamped, [PictureKernels.lookColour]), then the filter's table at its intensity;
 * 2. the neighbourhood, `LookDetailEffect`: sharpen, then vignette ([PictureKernels.lookDetail]).
 *
 * The table goes through `CIColorCube`, which samples trilinearly as [Lut.sample] does. The intensity is folded into the cube: `mix(c, table(c), t)` is linear in the
 * table, so a cube of `(1 - t) x identity + t x table` gives the same colour with one lookup and no second pass. The cube is made when the filter or its intensity
 * changes (about 36,000 lattice points), never per frame. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class LookStage(private val luts: LutLibrary, private val once: OnceLog) {
    private var lastColourLook: ClipLook? = null
    private var colourArguments: Array<Any?> = emptyArray()

    // The last cube of each filter, by id: one entry per filter in use is plenty (the strip moves one intensity at a time).
    private val cubes = HashMap<String, Cube>()

    // One kernel per picture size (the blur's taps depend on it); a project rarely has more than two or three.
    private val detailKernels = LinkedHashMap<Long, CIKernel?>()
    private var lastDetailLook: ClipLook? = null
    private var detailAmount = 0f
    private var detailVignette = 0f

    /**
     * [picture] (which starts at (0, 0) and is [widthPx] x [heightPx]) with [look] applied; [picture] itself when the look changes nothing. A pass the look
     * doesn't need costs nothing, as on Android.
     */
    fun apply(picture: CIImage, look: ClipLook, widthPx: Int, heightPx: Int): CIImage {
        var drawn = picture
        if (needsColour(look)) drawn = colour(drawn, look)
        if (look.adjust.sharpen != 0f || look.adjust.vignette != 0f) drawn = detail(drawn, look, widthPx, heightPx)
        return drawn
    }

    fun clear() {
        cubes.clear()
        detailKernels.clear()
        lastColourLook = null
        lastDetailLook = null
    }

    private fun needsColour(look: ClipLook): Boolean {
        val adjust = look.adjust
        return adjust.brightness != 0f || adjust.contrast != 0f || adjust.saturation != 0f || adjust.warmth != 0f || (look.filter?.intensity ?: 0f) > 0f
    }

    private fun colour(picture: CIImage, look: ClipLook): CIImage {
        val kernel = PictureKernels.lookColour
        if (kernel == null) {
            once.say("look-kernel", "The look kernel was refused: clips are drawn without filters and adjustments")
            return picture
        }
        if (look !== lastColourLook) {
            lastColourLook = look
            colourArguments = colourArgumentsOf(look)
        }
        val adjusted = kernel.applied(picture.extent(), *colourArguments) ?: return picture
        return withFilter(adjusted, look)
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
        if (intensity <= 0f) return picture
        val table = luts.tableOf(filter.id)
        if (table == null) {
            once.say("lut-${filter.id}", "Filter '${filter.id}' is not loaded: drawn without it")
            return picture
        }
        val cube = cubes[filter.id]?.takeIf { it.table === table && it.intensity == intensity } ?: Cube(table, intensity, cubeData(table, intensity)).also { cubes[filter.id] = it }
        return picture.imageByApplyingFilter(
            "CIColorCube",
            mapOf<Any?, Any?>("inputCubeDimension" to Lut.SIZE, "inputCubeData" to cube.data),
        )
    }

    // The table's lattice, red fastest, then green, then blue (Lut's layout and CIColorCube's), as premultiplied RGBA floats of the identity mixed with the table.
    private fun cubeData(table: Lut, intensity: Float): NSData {
        val size = Lut.SIZE
        val last = (size - 1).toFloat()
        val values = FloatArray(size * size * size * CHANNELS)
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
        val width = max(widthPx, 1)
        val height = max(heightPx, 1)
        val sharpenRadius = VideoLookMath.sharpenRadiusPx(min(width, height).toFloat())
        val taps = VideoLookMath.sharpenTaps(VideoLookMath.sharpenKernel(sharpenRadius))
        val key = (width.toLong() shl SIZE_KEY_SHIFT) or height.toLong()
        val kernel = detailKernels.getOrPut(key) {
            if (detailKernels.size >= MAX_DETAIL_KERNELS) detailKernels.remove(detailKernels.keys.first())
            PictureKernels.lookDetail(taps)
        }
        if (kernel == null) {
            once.say("detail-kernel", "The sharpen and vignette kernel was refused: clips are drawn without them")
            return picture
        }
        if (look !== lastDetailLook) {
            lastDetailLook = look
            detailAmount = look.adjust.sharpen * ImagePipelineRules.SHARPEN_AMOUNT
            detailVignette = look.adjust.vignette
        }
        val centerX = (width - 1) / 2f
        val centerY = (height - 1) / 2f
        val halfDiagonal = max(sqrt(centerX * centerX + centerY * centerY), 1f)
        // The blur reads past the picture's edge as the edge itself, like the shader's sampler (clamp to edge); the kernel reads up to the kernel's reach each side.
        val reach = (taps.offsets.maxOf { kotlin.math.abs(it) } + 1f).roundToInt().toDouble()
        val clamped = picture.imageByClampingToExtent()
        return kernel.applied(picture.extent(), reach, clamped, vector2(width.toFloat(), height.toFloat()), halfDiagonal, detailAmount, detailVignette) ?: picture
    }

    private class Cube(val table: Lut, val intensity: Float, val data: NSData)

    private companion object {
        const val CHANNELS = 4
        const val BYTE_MAX = 255f
        const val SIZE_KEY_SHIFT = 32
        const val MAX_DETAIL_KERNELS = 4
    }
}
