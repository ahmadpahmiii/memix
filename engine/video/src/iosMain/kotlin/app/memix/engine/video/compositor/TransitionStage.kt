package app.memix.engine.video.compositor

import app.memix.core.domain.image.TransitionMath
import app.memix.core.model.project.PixelSize
import app.memix.engine.video.BLACK_ARGB
import app.memix.engine.video.TransitionWindow
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIImage
import platform.CoreImage.CIKernel
import platform.CoreImage.CIVector

/**
 * The transition drawn at a frame inside a window (P4-08), the twin of Android's `TransitionEffect`. Android draws the main layer and the partner layer through
 * the same shader and blends them in the compositor (`top * a + bottom * (1 - a)`); the transition is the one formula `mix(outgoing', incoming', m)` (`TransitionMath`),
 * so here one kernel pass makes it from the two pictures at once. The timing is the plan's own: the window ([TransitionWindow]) gives progress and the cut, and
 * `TransitionMath.eased` the eased progress, exactly as `TransitionProgram.drawFrame` reads them; nothing is recomputed from the clips.
 *
 * Before the cut the main picture is the outgoing one and the partner the incoming one; after it, the other way round. A side with no partner picture is black
 * (Android: "the picture fades toward black there"). Allocates only the few Core Image objects of the pass itself. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class TransitionStage(frame: PixelSize, private val once: OnceLog) {
    private val width = frame.widthPx
    private val height = frame.heightPx
    private val rect: CValue<CGRect> = CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble())
    private val size: CIVector = vector2(width.toFloat(), height.toFloat())
    private val black: CIImage = solidColour(BLACK_ARGB).imageByCroppingToRect(rect)

    // Every kernel reads its pictures anywhere in the frame (the edge repeats, then the kernel's own `inside` makes what is outside black).
    private val wholeFrame: (Int, CValue<CGRect>) -> CValue<CGRect> = { _, _ -> rect }

    // The six slices of a glitch burst, as the kernel's arguments, made once per burst (the bursts are fixed by their number).
    private val slices = FloatArray(TransitionMath.GLITCH_SLICES * TransitionMath.GLITCH_SLICE_FLOATS)
    private val burstSlices = arrayOfNulls<Array<CIVector>>(TransitionMath.GLITCH_BURST_CENTERS.size)
    private val noSlices: Array<CIVector> = Array(TransitionMath.GLITCH_SLICES) { vector3(0f, 0f, 0f) }

    /** The pictures of [window] at composition time [timeUs], from the [main] picture and the [partner] one (null: black), both frame-sized and opaque. */
    fun apply(window: TransitionWindow, timeUs: Long, main: CIImage, partner: CIImage?): CIImage {
        val kernel = TransitionKernels.of(window.id)
        if (kernel == null) {
            once.say("transition-${window.id}") { "The ${window.id} transition kernel was refused (or isn't built): the cut is drawn without it" }
            return main
        }
        val progress = window.progressAt(timeUs)
        val eased = TransitionMath.eased(progress)
        val beforeCut = timeUs < window.cutUs
        val beneath = partner ?: black
        val outgoing = if (beforeCut) main else beneath
        val incoming = if (beforeCut) beneath else main
        val drawn = if (window.id in TransitionKernels.SWAPPED) {
            swapped(window, kernel, progress, eased, outgoing, incoming)
        } else {
            kernel.applyWithExtent(rect, wholeFrame, listOf(outgoing.imageByClampingToExtent(), incoming.imageByClampingToExtent(), size, vector2(progress, eased)))
        }
        if (drawn == null) once.say("apply-transition-${window.id}") { "The ${window.id} transition kernel returned no image: the cut is drawn without it" }
        return drawn ?: main
    }

    // The one picture that shows: the outgoing one before the swap at progress 0.5, the incoming one after it.
    private fun swapped(window: TransitionWindow, kernel: CIKernel, progress: Float, eased: Float, outgoing: CIImage, incoming: CIImage): CIImage? {
        val showsIncoming = progress >= SWAP_AT
        val picture = (if (showsIncoming) incoming else outgoing).imageByClampingToExtent()
        if (window.id == GLITCH_CUT) return glitched(window, kernel, progress, picture)
        return kernel.applyWithExtent(rect, wholeFrame, listOf(picture, size, vector2(if (showsIncoming) 1f else 0f, eased)))
    }

    private fun glitched(window: TransitionWindow, kernel: CIKernel, progress: Float, picture: CIImage): CIImage? {
        val burst = TransitionMath.glitchBurstAt(progress, window.durationUs)
        val vectors = if (burst < 0) noSlices else burstSlices[burst] ?: makeSlices(burst).also { burstSlices[burst] = it }
        val arguments = ArrayList<Any?>(FIXED_GLITCH_ARGUMENTS + vectors.size)
        arguments.add(picture)
        arguments.add(size)
        arguments.add(vector2(if (burst >= 0) 1f else 0f, 0f))
        for (slice in vectors) arguments.add(slice)
        return kernel.applyWithExtent(rect, wholeFrame, arguments)
    }

    private fun makeSlices(burst: Int): Array<CIVector> {
        TransitionMath.glitchSlices(burst, width, height, slices)
        return Array(TransitionMath.GLITCH_SLICES) { i ->
            val at = i * TransitionMath.GLITCH_SLICE_FLOATS
            vector3(slices[at], slices[at + 1], slices[at + 2])
        }
    }

    private companion object {
        const val SWAP_AT = 0.5f
        const val GLITCH_CUT = "glitch_cut"
        const val FIXED_GLITCH_ARGUMENTS = 3
    }
}
