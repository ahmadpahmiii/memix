package app.memix.engine.video.compositor

import app.memix.engine.video.EyePatches
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIImage

/**
 * A clip whose person looks at the camera (L-68), drawn on the file's upright picture before anything else, the twin of Android's `EyeContactEffect` with the same kernel text. A kernel that can't
 * be made leaves the eyes as filmed. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class EyeContactStage(private val once: OnceLog) {
    /** [picture], [width] x [height] and starting at (0, 0), with its eyes turned, [offsetUs] after its clip starts. */
    fun apply(picture: CIImage, eyes: EyePatches, offsetUs: Long, width: Int, height: Int): CIImage {
        val kernel = PictureKernels.eyeContact
        if (kernel == null) {
            once.say("eye-kernel", "The eye contact kernel was refused: the eyes stay as filmed")
            return picture
        }
        var drawn = picture
        val size = vector2(width.toFloat(), height.toFloat())
        eyes.forEachAt(offsetUs, width, height) { eye ->
            // Core Image counts rows from the bottom.
            val around = CGRectMake(eye.left.toDouble(), (height - eye.bottom).toDouble(), (eye.right - eye.left).toDouble(), (eye.bottom - eye.top).toDouble())
            fun four(numbers: FloatArray) = vector4(numbers[0], numbers[1], numbers[2], numbers[3])
            // The kernel never reads outside the part it draws.
            val turned = kernel.applyWithExtent(around, { _, _ -> around }, listOf<Any?>(picture, size, four(eye.corners), four(eye.lids), four(eye.look)))
            if (turned == null) once.say("apply-eyes", "The eye contact kernel returned no image: the eyes stay as filmed") else drawn = turned.imageByCompositingOverImage(drawn)
        }
        return drawn
    }
}
