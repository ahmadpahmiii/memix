package app.memix.engine.video

import app.memix.core.model.project.EyeMoves
import app.memix.core.model.project.Retime
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** The eyes of a clip that are turned to the camera (L-68), as the kernel `shared_body_eyes` draws them: its three rows of numbers and the part of the picture it changes. For one thread. */
internal class EyePatches(private val eyes: ClipByPicture, private val retime: Retime) {
    /** The eye's left and right corner, in pixels, rows counted from the top. */
    val corners = FloatArray(4)
    val lids = FloatArray(4)
    val look = FloatArray(4)

    // The part around the eye, in pixels, rows counted from the top.
    var left = 0
        private set
    var top = 0
        private set
    var right = 0
        private set
    var bottom = 0
        private set
    private val numbers = FloatArray(EyeMoves.SIZE)

    /** Calls [draw] for each eye that moves in the picture, [width] x [height], shown [offsetUs] after the clip starts, with this holding its numbers. */
    inline fun forEachAt(offsetUs: Long, width: Int, height: Int, draw: (EyePatches) -> Unit) {
        read(offsetUs)
        for (eye in 0..1) if (hold(eye, width, height)) draw(this)
    }

    fun read(offsetUs: Long) = eyes.at(retime, offsetUs, numbers)

    /** Takes up the numbers of [eye], 0 or 1; false when it stays as filmed. */
    fun hold(eye: Int, width: Int, height: Int): Boolean {
        val first = eye * EyeMoves.EACH
        val longSide = max(width, height)
        for (i in 0..3) {
            corners[i] = numbers[first + i] * longSide + (if (i % 2 == 0) width else height) / 2f
            lids[i] = numbers[first + 4 + i]
            look[i] = numbers[first + 8 + i]
        }
        val reach = hypot(corners[2] - corners[0], corners[3] - corners[1]) / 2 * REACH
        val middleX = (corners[0] + corners[2]) / 2
        val middleY = (corners[1] + corners[3]) / 2
        left = max(0, floor(middleX - reach).toInt())
        top = max(0, floor(middleY - reach).toInt())
        right = min(width, ceil(middleX + reach).toInt())
        bottom = min(height, ceil(middleY + reach).toInt())
        return abs(look[2]) + abs(look[3]) > LEAST_MOVE && left < right && top < bottom
    }

    private companion object {
        /** How far from the middle of the eye the kernel changes anything, in halves of its width: the skin over the upper lid. */
        const val REACH = 1.75f
        const val LEAST_MOVE = 0.002f
    }
}
