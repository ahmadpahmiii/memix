package app.memix.engine.video.compositor

import app.memix.core.domain.image.ImagePipelineRules
import app.memix.core.domain.image.SharpenTaps
import app.memix.core.model.project.ChromaKeyCatalog
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectInset
import platform.CoreImage.CIColorKernel
import platform.CoreImage.CIImage
import platform.CoreImage.CIKernel
import platform.CoreImage.CIVector

/**
 * The few Core Image kernels the compositor needs where no built-in filter has the same maths as Android's shaders: the key, the look's per-pixel pass, the
 * mask's signed-distance shapes and the removed background's ramp. Their source is in `engine/video/kernels/<name>.cikernel` (the single source of truth: Gradle makes
 * [KernelSources] from the files and CI's iOS job compiles the same files), written in the Core Image Kernel Language, the one way to make a kernel from source at
 * run time: a Metal kernel needs a library compiled by Xcode, which this module's Linux build can't make. The language is deprecated since iOS 12 (Apple's API
 * reference) but still runs; if a build ever refuses it, a kernel is null and its stage draws the clip without its effect and says so once (hand check P7-04b 11).
 * Each kernel is made once, on first use ([prepare] touches them off the render queue).
 *
 * The kernels work on Core Image's premultiplied pictures: colour kernels take the pixel through `unpremultiply` and give it back through `premultiply`, so they do
 * what Android's shaders do on straight alpha. Positions are `destCoord()` (the pixel's centre, y up from the picture's bottom edge); every picture a kernel gets
 * starts at (0, 0), which the stages make sure of. The language takes `if` and loops only on values known when the kernel is compiled, so no kernel branches on an
 * argument: the mask picks its shape by weights, the detail pass is one kernel per variant.
 */
@OptIn(ExperimentalForeignApi::class)
internal object PictureKernels {
    val chromaKey: CIColorKernel? by lazy {
        colour(
            KernelSources.CHROMA_KEY.withTokens(
                "SPILL_REDUCTION" to ChromaKeyCatalog.SPILL_REDUCTION,
                "BLEED_GUARD_ALPHA" to ChromaKeyCatalog.BLEED_GUARD_ALPHA,
            ),
        )
    }

    val lookColour: CIColorKernel? by lazy { colour(KernelSources.LOOK_COLOUR) }

    val mask: CIKernel? by lazy { general(KernelSources.MASK) }

    val cutOut: CIKernel? by lazy { general(KernelSources.CUT_OUT) }

    /** Which of the look's second-pass effects a kernel does. */
    enum class Detail { SHARPEN, VIGNETTE, BOTH }

    /** The look's second pass for the blur [taps] (sharpen reads them; a vignette alone doesn't need them). One per picture size and variant: [LookStage] keeps a few. */
    fun lookDetail(variant: Detail, taps: SharpenTaps): CIKernel? {
        val source = when (variant) {
            Detail.SHARPEN -> KernelSources.LOOK_SHARPEN
            Detail.VIGNETTE -> KernelSources.LOOK_VIGNETTE
            Detail.BOTH -> KernelSources.LOOK_SHARPEN_VIGNETTE
        }
        return general(
            source.withTokens(
                "VIGNETTE_START" to ImagePipelineRules.VIGNETTE_START,
                "VIGNETTE_SPAN" to 1f - ImagePipelineRules.VIGNETTE_START,
                "TAPS" to tapReads(taps),
            ),
        )
    }

    /** Makes the kernels a plan needs, off the render queue, so the first frame doesn't parse source. */
    fun prepare(keys: Boolean, looks: Boolean, masks: Boolean) {
        if (keys) chromaKey
        if (looks) lookColour
        if (masks) mask
    }

    // The blur is the sum over the taps of weight_x * weight_y * the picture at that offset, written out tap by tap (no loop, no uniform arrays), as
    // LookDetailEffect writes it. Offsets are in texels along each axis.
    private fun tapReads(taps: SharpenTaps): String {
        val reads = StringBuilder()
        for (j in 0 until taps.count) for (i in 0 until taps.count) {
            val weight = taps.weights[i] * taps.weights[j]
            reads.append("  blur = blur + $weight * unpremultiply(sample(image, samplerTransform(image, pos + vec2(${taps.offsets[i]}, ${taps.offsets[j]})))).rgb;\n")
        }
        return reads.toString()
    }

    private fun colour(source: String): CIColorKernel? = CIColorKernel.kernelWithString(source)

    /** A general kernel (one that samples pictures) made from [source], or null when Core Image refuses it. */
    internal fun general(source: String): CIKernel? = CIKernel.kernelWithString(source)
}

/** Fills the `@NAME@` tokens of a kernel file. */
internal fun String.withTokens(vararg tokens: Pair<String, Any>): String = tokens.fold(this) { text, (name, value) -> text.replace("@$name@", value.toString()) }

/** A colour kernel's output over [picture]'s extent ([picture] is its `__sample` input), or null, said once, when Core Image gives nothing. */
@OptIn(ExperimentalForeignApi::class)
internal fun CIColorKernel.applied(once: OnceLog, name: String, picture: CIImage, vararg arguments: Any?): CIImage? =
    applyWithExtent(picture.extent(), listOf<Any?>(picture) + arguments.asList()).also { if (it == null) once.say("apply-$name", "Kernel $name returned no image") }

/** A general kernel's output over [extent]; [reach] is how far past a pixel the kernel reads the sampler pictures (0 for a per-pixel kernel). Null is said once. */
@OptIn(ExperimentalForeignApi::class)
internal fun CIKernel.applied(once: OnceLog, name: String, extent: CValue<CGRect>, reach: Double, vararg arguments: Any?): CIImage? =
    applyWithExtent(extent, { _, rect -> if (reach == 0.0) rect else CGRectInset(rect, -reach, -reach) }, arguments.asList())
        .also { if (it == null) once.say("apply-$name", "Kernel $name returned no image") }

internal fun vector2(x: Float, y: Float): CIVector = CIVector.vectorWithX(x.toDouble(), y.toDouble())

internal fun vector3(x: Float, y: Float, z: Float): CIVector = CIVector.vectorWithX(x.toDouble(), y.toDouble(), z.toDouble())

internal fun vector4(x: Float, y: Float, z: Float, w: Float): CIVector = CIVector.vectorWithX(x.toDouble(), y.toDouble(), z.toDouble(), w.toDouble())
