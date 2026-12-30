package app.memix.engine.video.compositor

import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.Retime
import app.memix.engine.video.BLACK_ARGB
import app.memix.engine.video.CensorPatch
import app.memix.engine.video.ClipCensors
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGAffineTransformMake
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIImage

/**
 * What a clip hides (L-46), drawn on the file's upright picture before anything but the eyes (L-68), the twin of Android's `CensorEffect` with the same numbers ([CensorPatch]). A kernel that can't be made
 * leaves a black square: what someone chose to hide is never shown. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CensorStage(private val once: OnceLog) {
    /** [picture], [width] x [height] and starting at (0, 0), with [censors] over it, [offsetUs] after its clip starts. */
    fun apply(picture: CIImage, censors: ClipCensors, retime: Retime, offsetUs: Long, width: Int, height: Int): CIImage {
        var drawn = picture
        val endless = picture.imageByClampingToExtent()
        censors.forEachAt(retime, offsetUs, width, height) { patch ->
            val covered = CGRectMake(patch.left.toDouble(), (height - patch.bottom).toDouble(), (patch.right - patch.left).toDouble(), (patch.bottom - patch.top).toDouble())
            val hidden = if (patch.mode == CensorMode.BAR) null else hiddenPicture(patch, endless, width, height)
            drawn = (hidden ?: solidColour(BLACK_ARGB)).imageByCroppingToRect(covered).imageByCompositingOverImage(drawn)
        }
        return drawn
    }

    private fun hiddenPicture(patch: CensorPatch, picture: CIImage, width: Int, height: Int): CIImage? {
        val kernel = PictureKernels.censorAverage
        if (kernel == null) {
            once.say("censor-kernel", "The censor kernel was refused: black squares are drawn instead")
            return null
        }
        val cells = patch.cells.toDouble()
        val side = cells * patch.cellPx
        val bottom = height - patch.originY - side
        val read: CValue<CGRect> = CGRectMake(patch.originX.toDouble(), bottom, side, side)
        val small = CGRectMake(0.0, 0.0, cells, cells)
        val arguments = listOf<Any?>(picture, vector2(width.toFloat(), height.toFloat()), vector4(patch.originX, patch.originY, patch.cellPx, patch.cells.toFloat()))
        val averaged = kernel.applyWithExtent(small, { _, _ -> read }, arguments)
        if (averaged == null) {
            once.say("apply-censor", "The censor kernel returned no image: black squares are drawn instead")
            return null
        }
        val shown = if (patch.blurSigmaCells > 0f) {
            averaged.imageByClampingToExtent().imageByApplyingGaussianBlurWithSigma(patch.blurSigmaCells.toDouble()).imageByCroppingToRect(small)
        } else {
            averaged.imageBySamplingNearest()
        }
        return shown.imageByApplyingTransform(CGAffineTransformMake(patch.cellPx.toDouble(), 0.0, 0.0, patch.cellPx.toDouble(), patch.originX.toDouble(), bottom))
    }
}
