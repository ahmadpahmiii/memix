package app.memix.engine.video

import androidx.annotation.OptIn
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlMatrixTransformation
import app.memix.core.model.project.Retime
import app.memix.core.model.project.SteadyMoves
import kotlin.math.max

/**
 * A clip without the camera's shake (L-58, [ClipByPicture]): each picture is moved, turned and enlarged by its own numbers. A matrix transformation, so Media3 folds it into one pass with the crop and
 * the scaling that follow and the picture is sampled once. A frame's time is the composition's; [clipStartUs] is where the clip starts in it.
 */
@OptIn(UnstableApi::class)
internal class SteadyEffect(private val steady: ClipByPicture, private val retime: Retime, private val clipStartUs: Long) : GlMatrixTransformation {
    // Written and read on the GL thread only, one frame at a time. The matrix is column by column; its z and w stay as they are.
    private val numbers = FloatArray(SteadyMoves.SIZE)
    private val matrix = FloatArray(16).also { for (i in 0..3) it[i * 5] = 1f }
    private var width = 1f
    private var height = 1f

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth.toFloat()
        height = inputHeight.toFloat()
        return Size(inputWidth, inputHeight)
    }

    override fun getGlMatrixArray(presentationTimeUs: Long): FloatArray {
        steady.at(retime, presentationTimeUs - clipStartUs, numbers)
        val (a, b, x, y) = numbers
        // The numbers lead from the steady picture to the filmed one, with rows counted down; here the filmed picture's corners go to their place in the steady one, in GL's -1 to 1 with y up.
        val size = a * a + b * b
        val side = 2 * max(width, height)
        matrix[0] = a / size
        matrix[1] = b * width / height / size
        matrix[4] = -b * height / width / size
        matrix[5] = a / size
        matrix[12] = -(a * x + b * y) * side / width / size
        matrix[13] = (a * y - b * x) * side / height / size
        return matrix
    }
}
