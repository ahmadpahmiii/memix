package app.memix.engine.video.compositor

import app.memix.core.domain.image.EffectMath
import app.memix.core.domain.image.EffectNoise
import app.memix.core.model.project.PixelSize
import kotlin.math.min
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIImage
import platform.CoreImage.CIKernel
import platform.CoreImage.CIVector

/**
 * The frame's numbers and the one way the effect stages run a kernel (the stages are the twins of Android's `EffectsProgram`). Every effect works on the frame as a
 * picture of exactly `0, 0, width, height` in Core Image's y-up space; the kernels do the y flip themselves, so every number the stages hand over is Android's (rows
 * counted from the top). The quarter-size copy of the glow and the blurs has the size `EffectMath.glowSize` gives, as Android's targets do.
 *
 * The frame is opaque when the effects run (it is drawn over black), so a kernel can read a pixel's colour as it is. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class EffectRunner(frame: PixelSize, private val once: OnceLog) {
    val width = frame.widthPx
    val height = frame.heightPx
    val shortSide = min(width, height)
    val frameRect: CValue<CGRect> = CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble())
    val size: CIVector = vector2(width.toFloat(), height.toFloat())

    private val refused = HashSet<String>()
    private val lowWidth: Int
    private val lowHeight: Int
    val lowRect: CValue<CGRect>
    val lowSize: CIVector

    init {
        val (copyWidth, copyHeight) = EffectMath.glowSize(width, height)
        lowWidth = copyWidth
        lowHeight = copyHeight
        lowRect = CGRectMake(0.0, 0.0, copyWidth.toDouble(), copyHeight.toDouble())
        lowSize = vector2(copyWidth.toFloat(), copyHeight.toFloat())
    }

    /** The noise field's three numbers (`GlitchShaders.NOISE`'s uField): the cell's size in pixels and the frame's shift of the table in cells along x and y. */
    fun noiseField(seed: Int, frame: Int): CIVector =
        vector3(EffectNoise.cellPx(shortSide), EffectNoise.shift(seed, frame, 0).toFloat(), EffectNoise.shift(seed, frame, 1).toFloat())

    /** The noise table's field of frame [frame] and [seed] added at [amplitude] (Static and Film grain). */
    fun noised(amplitude: Float, seed: Int, frame: Int, source: CIImage): CIImage =
        withTable(EffectKernels.noise, "noise", source, EffectTables.noise, false, size, noiseField(seed, frame), amplitude)

    /** A picture a kernel samples; [area] is how much of it one output pixel's neighbourhood can need (null: just the pixel's own place, the destination rectangle). */
    class Sampler(val image: CIImage, val area: CValue<CGRect>? = null)

    /** [source] drawn through [kernel] over the whole frame, [source] being its only sampler and read at the pixel's own place. [arguments] follow the kernel's samplers. */
    fun perPixel(kernel: CIKernel?, name: String, source: CIImage, vararg arguments: Any?): CIImage =
        apply(kernel, name, frameRect, arrayOf(Sampler(source)), arguments) ?: source

    /** As [perPixel] (or [reading] when [wide]) for a kernel that also reads [table] (the noise or the grain), whole. */
    fun withTable(kernel: CIKernel?, name: String, source: CIImage, table: ByteTable, wide: Boolean, vararg arguments: Any?): CIImage {
        val image = if (wide) Sampler(source.imageByClampingToExtent(), frameRect) else Sampler(source)
        return apply(kernel, name, frameRect, arrayOf(image, Sampler(table.image, table.area)), arguments) ?: source
    }

    /** [source] drawn through [kernel] over the whole frame, for a kernel that reads [source] anywhere (the edge repeats, as the GL sampler's does). */
    fun reading(kernel: CIKernel?, name: String, source: CIImage, vararg arguments: Any?): CIImage =
        apply(kernel, name, frameRect, arrayOf(Sampler(source.imageByClampingToExtent(), frameRect)), arguments) ?: source

    /** The quarter-size copy [kernel] makes from [source] (read anywhere, edge repeating), as a picture of `lowRect`; null when the kernel is refused. */
    fun lowCopy(kernel: CIKernel?, name: String, source: CIImage, vararg arguments: Any?): CIImage? =
        apply(kernel, name, lowRect, arrayOf(Sampler(source.imageByClampingToExtent(), frameRect)), arguments)

    /** [source] with [low] (a quarter-size copy) mixed in by [kernel], which reads [low] scaled up by the linear filter; [low]'s edge repeats. [source] itself when refused. */
    fun mixingLow(kernel: CIKernel?, name: String, source: CIImage, low: CIImage, vararg arguments: Any?): CIImage =
        apply(kernel, name, frameRect, arrayOf(Sampler(source), Sampler(low.imageByClampingToExtent(), lowRect)), arguments) ?: source

    /** The quarter-size copy blurred by a Gaussian of [sigma] (in copy pixels), the edge repeating, as the GL passes along each axis are. */
    fun blurredLow(low: CIImage, sigma: Double): CIImage = low.imageByClampingToExtent().imageByApplyingGaussianBlurWithSigma(sigma).imageByCroppingToRect(lowRect)

    private fun apply(kernel: CIKernel?, name: String, extent: CValue<CGRect>, samplers: Array<Sampler>, arguments: Array<out Any?>): CIImage? {
        if (kernel == null) {
            // Said once per name, and the text is built only then: this runs every frame.
            if (refused.add(name)) once.say("effect-kernel-$name", "The $name effect kernel was refused: the effect draws the picture untouched")
            return null
        }
        val inputs = ArrayList<Any?>(samplers.size + arguments.size)
        for (sampler in samplers) inputs.add(sampler.image)
        for (argument in arguments) inputs.add(argument)
        // The callback's index counts the samplers, which come first in every effect kernel.
        return kernel.applyWithExtent(extent, { index, rect -> samplers[index].area ?: rect }, inputs)
            .also { if (it == null && refused.add("apply-$name")) once.say("apply-effect-$name", "Effect kernel $name returned no image") }
    }
}
