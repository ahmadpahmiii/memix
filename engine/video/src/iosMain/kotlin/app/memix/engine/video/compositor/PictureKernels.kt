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
 * mask's signed-distance shapes and the removed background's ramp. Written in the Core Image Kernel Language (`CIColorKernel(source:)`, `CIKernel(source:)`),
 * the one way to make a kernel from source at run time: a Metal kernel needs a library compiled by Xcode, which this module's Linux build can't make. The
 * language is deprecated since iOS 12 (Apple's API reference) but still runs; if a build ever refuses it, [colour] and [general] return null and each stage
 * draws the clip without its effect and says so once (hand check P7-04b 20). Each kernel is made once, on first use.
 *
 * The kernels work on Core Image's premultiplied pictures: colour kernels take the pixel through `unpremultiply` and give it back through `premultiply`, so
 * they do what Android's shaders do on straight alpha. Positions are `destCoord()` (the pixel's centre, y up from the picture's bottom edge); every picture a
 * kernel gets starts at (0, 0), which the stages make sure of.
 */
@OptIn(ExperimentalForeignApi::class)
internal object PictureKernels {
    /** The green screen: [ChromaKeyCatalog]'s numbers, the shader of `ChromaKeyEffect` line by line (BT.601 full-range chroma, smoothstep, spill along the key). */
    val chromaKey: CIColorKernel? by lazy {
        colour(
            """
kernel vec4 memixChromaKey(__sample s, vec2 keyChroma, vec2 keyDirection, vec2 toleranceAndFeather)
{
  vec4 src = unpremultiply(s);
  vec2 chroma = vec2(
      -0.168736 * src.r - 0.331264 * src.g + 0.5 * src.b,
      0.5 * src.r - 0.418688 * src.g - 0.081312 * src.b);
  float keyAlpha = smoothstep(toleranceAndFeather.x, toleranceAndFeather.x + toleranceAndFeather.y, distance(chroma, keyChroma));
  float along = dot(chroma, keyDirection);
  float share = mix(1.0, ${ChromaKeyCatalog.SPILL_REDUCTION}, min(keyAlpha / ${ChromaKeyCatalog.BLEED_GUARD_ALPHA}, 1.0)) * (1.0 - keyAlpha);
  chroma = chroma - keyDirection * (max(along, 0.0) * share);
  float luma = 0.299 * src.r + 0.587 * src.g + 0.114 * src.b;
  vec3 rgb = vec3(luma + 1.402 * chroma.y, luma - 0.344136 * chroma.x - 0.714136 * chroma.y, luma + 1.772 * chroma.x);
  return premultiply(vec4(clamp(rgb, 0.0, 1.0), src.a * keyAlpha));
}
""",
        )
    }

    /** The look's first pass without the table: brightness, contrast, saturation, warmth, each clamped (`VideoLookMath.pointwise`, `LookColorEffect`). */
    val lookColour: CIColorKernel? by lazy {
        colour(
            """
kernel vec4 memixLookColour(__sample s, float brightness, float contrast, float saturation, float redGain, float blueGain)
{
  vec4 src = unpremultiply(s);
  vec3 c = clamp(src.rgb + brightness, 0.0, 1.0);
  c = clamp((c - 0.5) * contrast + 0.5, 0.0, 1.0);
  float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
  c = clamp(vec3(luma) + (c - vec3(luma)) * saturation, 0.0, 1.0);
  c = clamp(c * vec3(redGain, 1.0, blueGain), 0.0, 1.0);
  return premultiply(vec4(c, src.a));
}
""",
        )
    }

    /** A shape mask: `MaskEffect`'s fragment shader, with the texture's first row at the top (the picture is [heightPx] tall, y up). */
    val mask: CIKernel? by lazy {
        general(
            """
kernel vec4 memixMask(sampler image, vec2 center, vec2 halfSize, vec2 turn, float shape, float cornerRadius, float edgeWidth, float invert, float heightPx)
{
  vec4 src = sample(image, samplerCoord(image));
  vec2 pos = destCoord();
  vec2 d = vec2(pos.x, heightPx - pos.y) - center;
  vec2 local = vec2(turn.x * d.x + turn.y * d.y, -turn.y * d.x + turn.x * d.y);
  float across = turn.y * d.x - turn.x * d.y;
  float sd = 0.0;
  if (shape < 0.5) {
    vec2 q = abs(local) - (halfSize - cornerRadius);
    sd = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cornerRadius;
  } else if (shape < 1.5) {
    sd = (length(local / halfSize) - 1.0) * min(halfSize.x, halfSize.y);
  } else if (shape < 2.5) {
    sd = -across;
  } else {
    sd = abs(across) - halfSize.x;
  }
  float inside = 1.0 - smoothstep(-edgeWidth * 0.5, edgeWidth * 0.5, sd);
  float keep = mix(inside, 1.0 - inside, invert);
  return src * keep;
}
""",
        )
    }

    /**
     * The removed background's ramp (`CutOutEffect` without the guided step and the brush): the field is a distance in texels (one byte, `CutOutField`), the ramp
     * and the edge shift are shares of the shorter side. [image] and [field] are the same size and both y up, the field already scaled to the picture.
     */
    val cutOut: CIKernel? by lazy {
        general(
            """
kernel vec4 memixCutOut(sampler image, sampler field, vec4 ramp)
{
  vec4 src = sample(image, samplerCoord(image));
  float v = sample(field, samplerCoord(field)).r;
  float texels = (v * 2.0 - 1.0) * ramp.w;
  float shifted = texels * ramp.z + ramp.y;
  float t = clamp((shifted + ramp.x) / (2.0 * ramp.x), 0.0, 1.0);
  float kept = t * t * (3.0 - 2.0 * t);
  return src * kept;
}
""",
        )
    }

    /**
     * The look's second pass for the blur [taps]: sharpen (the unsharp mask with `VideoLookMath`'s one separable kernel, read through the
     * sampler's linear filtering in merged taps, written out tap by tap as `LookDetailEffect` does) and vignette. The taps depend on the picture's size, so the
     * source does and a size gets its own kernel ([LookStage] keeps a few).
     */
    fun lookDetail(taps: SharpenTaps): CIKernel? {
        val reads = StringBuilder()
        for (j in 0 until taps.count) for (i in 0 until taps.count) {
            val weight = taps.weights[i] * taps.weights[j]
            reads.append("    blur = blur + $weight * unpremultiply(sample(image, samplerTransform(image, pos + vec2(${taps.offsets[i]}, ${taps.offsets[j]})))).rgb;\n")
        }
        return general(
            """
kernel vec4 memixLookDetail(sampler image, vec2 size, float halfDiagonal, float amount, float vignette)
{
  vec2 pos = destCoord();
  vec4 src = unpremultiply(sample(image, samplerCoord(image)));
  vec3 c = src.rgb;
  if (amount > 0.0) {
    vec3 blur = vec3(0.0);
$reads    c = clamp(c + amount * (c - blur), 0.0, 1.0);
  }
  if (vignette > 0.0) {
    vec2 d = pos - size * 0.5;
    float r = length(d) / halfDiagonal;
    float t = clamp((r - ${ImagePipelineRules.VIGNETTE_START}) / ${1f - ImagePipelineRules.VIGNETTE_START}, 0.0, 1.0);
    c = c * (1.0 - vignette * (t * t * (3.0 - 2.0 * t)));
  }
  return premultiply(vec4(c, src.a));
}
""",
        )
    }

    private fun colour(source: String): CIColorKernel? = CIColorKernel.kernelWithString(source)

    private fun general(source: String): CIKernel? = CIKernel.kernelWithString(source)
}

/** A colour kernel's output over [extent] (the extent of its input picture), or null when the kernel isn't there. */
@OptIn(ExperimentalForeignApi::class)
internal fun CIColorKernel.applied(extent: CValue<CGRect>, vararg arguments: Any?): CIImage? = applyWithExtent(extent, arguments.asList())

/** A general kernel's output over [extent]; [reach] is how far past a pixel the kernel reads the sampler pictures (0 for a per-pixel kernel). */
@OptIn(ExperimentalForeignApi::class)
internal fun CIKernel.applied(extent: CValue<CGRect>, reach: Double, vararg arguments: Any?): CIImage? =
    applyWithExtent(extent, { _, rect -> if (reach == 0.0) rect else CGRectInset(rect, -reach, -reach) }, arguments.asList())

internal fun vector2(x: Float, y: Float): CIVector = CIVector.vectorWithX(x.toDouble(), y.toDouble())

internal fun vector4(x: Float, y: Float, z: Float, w: Float): CIVector = CIVector.vectorWithX(x.toDouble(), y.toDouble(), z.toDouble(), w.toDouble())
