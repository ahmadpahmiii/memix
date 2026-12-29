package app.memix.engine.video.compositor

import app.memix.core.domain.image.TransitionMath
import app.memix.engine.video.SharedKernels
import kotlin.math.PI
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIKernel

/**
 * The Core Image kernels of the 20 transitions of P4-08 (L-47's 12 are `SharedKernels`; the twins of `TransitionShaders`, which `TransitionMath` feeds with every constant: the same constants are filled
 * into the kernel files here). Source is in `engine/video/kernels/transition_<id>.cikernel`; the rules are those of [PictureKernels] (each made once on first use, a
 * refusal is null and the transition then draws the main picture untouched, said once). One kernel per transition (no branch on a run-time value), in two shapes:
 *
 * - **Blended** (14): two pictures, `mix(outgoing', incoming', m)`.
 * - **Hard swap at progress 0.5** (six: [SWAPPED]): one picture, the one that shows; the compositor passes the outgoing picture before the swap and the incoming one after.
 */
@OptIn(ExperimentalForeignApi::class)
internal object TransitionKernels {
    /** The transitions whose weight is a hard swap at progress 0.5 (`BY_SWAP` in `TransitionShaders`): their kernels take the one picture that shows. */
    val SWAPPED: Set<String> = setOf("dip_black", "dip_white", "blur_through", "flip", "glitch_cut", "pixel_swap")

    // The kernel files write out TransitionMath.BLUR_TAPS squared taps (7 x 7 = 49, blur through) and TransitionMath.GLITCH_SLICES slice arguments (6, glitch cut): change
    // either constant and those two files must be regenerated; TransitionStage passes GLITCH_SLICES vectors.
    private val sources: Map<String, String> = mapOf(
        "dissolve" to KernelSources.TRANSITION_DISSOLVE,
        "dip_black" to KernelSources.TRANSITION_DIP_BLACK,
        "dip_white" to KernelSources.TRANSITION_DIP_WHITE,
        "blur_through" to KernelSources.TRANSITION_BLUR_THROUGH,
        "push_left" to KernelSources.TRANSITION_PUSH_LEFT,
        "push_right" to KernelSources.TRANSITION_PUSH_RIGHT,
        "push_up" to KernelSources.TRANSITION_PUSH_UP,
        "push_down" to KernelSources.TRANSITION_PUSH_DOWN,
        "cover" to KernelSources.TRANSITION_COVER,
        "uncover" to KernelSources.TRANSITION_UNCOVER,
        "wipe_right" to KernelSources.TRANSITION_WIPE_RIGHT,
        "wipe_down" to KernelSources.TRANSITION_WIPE_DOWN,
        "iris" to KernelSources.TRANSITION_IRIS,
        "clock" to KernelSources.TRANSITION_CLOCK,
        "blinds" to KernelSources.TRANSITION_BLINDS,
        "zoom_through" to KernelSources.TRANSITION_ZOOM_THROUGH,
        "twirl" to KernelSources.TRANSITION_TWIRL,
        "flip" to KernelSources.TRANSITION_FLIP,
        "glitch_cut" to KernelSources.TRANSITION_GLITCH_CUT,
        "pixel_swap" to KernelSources.TRANSITION_PIXEL_SWAP,
    )

    // One lazy per id: made on first use (on the building thread by [prepare], else on the render queue), a refusal is kept as null.
    private val kernels: Map<String, Lazy<CIKernel?>> =
        (sources + SharedKernels.transitions).mapValues { (_, source) -> lazy { PictureKernels.general(source.withTokens(*TOKENS)) } }

    /** The kernel of transition [id]; null for an id this build doesn't draw, or when Core Image refused the kernel. */
    fun of(id: String): CIKernel? = kernels[id]?.value

    /** Makes the kernels of the transitions [ids], off the render queue, so the first frame of a window doesn't parse source. */
    fun prepare(ids: Collection<String>) {
        for (id in ids) of(id)
    }

    // Every number is TransitionMath's (or derived from it the way TransitionShaders derives it), written as a plain decimal.
    private val TOKENS: Array<Pair<String, Any>> = arrayOf(
        "SOFT_EDGE" to TransitionMath.SOFT_EDGE,
        "BLUR_SIGMA" to TransitionMath.BLUR_SIGMA,
        "BLUR_TAP_SPACING" to TransitionMath.BLUR_TAP_SPACING,
        "BLUR_TAP_SPACING_SQUARED" to TransitionMath.BLUR_TAP_SPACING * TransitionMath.BLUR_TAP_SPACING,
        "ZOOM_OUT_EXTRA" to (TransitionMath.ZOOM_OUT_SCALE - 1f),
        "ZOOM_IN_SCALE" to TransitionMath.ZOOM_IN_SCALE,
        "ZOOM_IN_REST" to (1f - TransitionMath.ZOOM_IN_SCALE),
        "TWIRL_DEGREES" to TransitionMath.TWIRL_DEGREES,
        "TWIRL_SMALL_SCALE" to TransitionMath.TWIRL_SMALL_SCALE,
        "TWIRL_SCALE_SPAN" to (1f - TransitionMath.TWIRL_SMALL_SCALE),
        "FLIP_MIN_WIDTH" to TransitionMath.FLIP_MIN_WIDTH,
        "PIXEL_CELL" to TransitionMath.PIXEL_CELL,
        "GLITCH_RGB_SPLIT" to TransitionMath.GLITCH_RGB_SPLIT,
        "BLINDS" to TransitionMath.BLINDS,
        "PI" to PI.toFloat(),
        "TWO_PI" to (2.0 * PI).toFloat(),
        "RADIANS_PER_DEGREE" to (PI / 180.0).toFloat(),
    )
}
