package app.memix.engine.video.compositor

import app.memix.core.domain.image.ImagePipelineRules
import app.memix.core.domain.image.SharpenTaps
import app.memix.core.model.project.ChromaKeyCatalog
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.engine.video.SharedKernels
import app.memix.engine.video.smooth.SmoothShading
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

    /** An overlay mixed with what is beneath it (P4-03a). */
    val blend: CIKernel? by lazy { general(KernelSources.BLEND) }

    /** A censor's averaged cells (L-46). */
    val censorAverage: CIKernel? by lazy { general(KernelSources.CENSOR_AVERAGE) }

    /** A picture between two of a file's (L-59), with the numbers the Android shader has. */
    val smoothBetween: CIKernel? by lazy { general(KernelSources.SMOOTH_BETWEEN.withTokens("NEAR_PX" to SmoothShading.NEAR_PX, "NEAR_SHARE" to SmoothShading.NEAR_SHARE)) }

    val cutOut: CIKernel? by lazy { general(KernelSources.CUT_OUT) }

    /** The ramp and the Refine brush's strokes (the preview of a clip that has strokes). */
    val cutOutStrokes: CIKernel? by lazy { general(KernelSources.CUT_OUT_STROKES) }

    /** The export's removed background: the ramp, the strokes and the guided step, with the guide's trust ramps from the catalog (the Android shader's numbers). */
    val cutOutGuided: CIKernel? by lazy {
        general(
            KernelSources.CUT_OUT_GUIDED.withTokens(
                "GUIDE_REACH_TEXELS" to CutOutVideoCatalog.GUIDE_REACH_TEXELS,
                "GUIDE_SPAN_FROM" to CutOutVideoCatalog.GUIDE_SPAN_FROM,
                "GUIDE_SPAN_TO" to CutOutVideoCatalog.GUIDE_SPAN_TO,
                "GUIDE_BAND_FROM_TEXELS" to CutOutVideoCatalog.GUIDE_BAND_FROM_TEXELS,
                "GUIDE_BAND_TO_TEXELS" to CutOutVideoCatalog.GUIDE_BAND_TO_TEXELS,
            ),
        )
    }

    /** A body effect around the cut person (L-54): its line, light and flames, and its copies. Their text is Android's, too. */
    val bodyLight: CIKernel? by lazy { general(SharedKernels.bodies.getValue("light")) }
    val bodyCopies: CIKernel? by lazy { general(SharedKernels.bodies.getValue("copies")) }

    /** One eye turned to the camera (L-68). Its text is Android's, too. */
    val eyeContact: CIKernel? by lazy { general(SharedKernels.bodies.getValue("eyes")) }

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
    fun prepare(keys: Boolean, looks: Boolean, masks: Boolean, cutOuts: Boolean = false, censors: Boolean = false, eyes: Boolean = false) {
        if (keys) chromaKey
        if (looks) lookColour
        if (masks) mask
        if (censors) censorAverage
        if (eyes) eyeContact
        if (cutOuts) {
            cutOut
            cutOutStrokes
            cutOutGuided
            bodyLight
            bodyCopies
        }
    }

    // The blur is the sum over the taps of weight_x * weight_y * the picture at that offset, written out tap by tap (no loop, no uniform arrays), as
    // LookDetailEffect writes it. Offsets are in texels along each axis.
    private fun tapReads(taps: SharpenTaps): String {
        val reads = StringBuilder()
        for (j in 0 until taps.count) for (i in 0 until taps.count) {
            val weight = taps.weights[i] * taps.weights[j]
            reads.append("  blur = blur + ${kernelNumber(weight)} * unpremultiply(sample(image, samplerTransform(image, pos + vec2(${kernelNumber(taps.offsets[i])}, ${kernelNumber(taps.offsets[j])})))).rgb;\n")
        }
        return reads.toString()
    }

    private fun colour(source: String): CIColorKernel? = CIColorKernel.kernelWithString(source)

    /** A general kernel (one that samples pictures) made from [source], or null when Core Image refuses it. */
    internal fun general(source: String): CIKernel? = CIKernel.kernelWithString(source)
}

/** Fills the `@NAME@` tokens of a kernel file. */
internal fun String.withTokens(vararg tokens: Pair<String, Any>): String = tokens.fold(this) { text, (name, value) -> text.replace("@$name@", kernelNumber(value)) }

/**
 * A number as kernel source: a plain decimal, never scientific notation (`7.4E-4` is not a Core Image Kernel Language literal, and a tiny sharpen weight prints that way).
 * Ten decimals keep a Float's digits down to weights of about 1e-6; anything else is written as it prints.
 */
internal fun kernelNumber(value: Any): String {
    val number = when (value) {
        is Float -> value.toDouble()
        is Double -> value
        else -> return value.toString()
    }
    val scaled = kotlin.math.round(kotlin.math.abs(number) * KERNEL_DECIMAL_SCALE).toLong()
    val fraction = (scaled % KERNEL_DECIMAL_SCALE.toLong()).toString().padStart(KERNEL_DECIMALS, '0').trimEnd('0').ifEmpty { "0" }
    return (if (number < 0 && scaled != 0L) "-" else "") + (scaled / KERNEL_DECIMAL_SCALE.toLong()) + "." + fraction
}

private const val KERNEL_DECIMALS = 10
private const val KERNEL_DECIMAL_SCALE = 1e10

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
