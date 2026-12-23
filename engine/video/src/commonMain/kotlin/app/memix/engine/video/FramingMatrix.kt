package app.memix.engine.video

import app.memix.core.model.project.Transform
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A main clip's framing (P4-16: its move, size and turn on top of its Fit or Fill) as the 4 x 4 matrix a GL effect multiplies the frame's corners by, in
 * normalized device coordinates (x right, y up, both -1 to 1). The clip's picture is already drawn at the frame's size by Fit or Fill, so the scale and the
 * turn are about the frame's center, which is the clip's own center; the move then puts that center at ([Transform.centerX], [Transform.centerY]), fractions
 * of the frame from its top-left. One function for the preview and the export, so they draw alike; written into [out] so a moving clip allocates nothing per frame.
 *
 * The turn is clockwise as the project says it (GL turns counterclockwise) and is done in pixel proportions, so a clip turned on a tall frame stays undistorted.
 */
internal object FramingMatrix {
    const val SIZE = 16

    fun write(out: FloatArray, frameWidthPx: Int, frameHeightPx: Int, framing: Transform) {
        val radians = -framing.rotationDegrees * PI / HALF_TURN_DEGREES
        val cosine = cos(radians).toFloat() * framing.scale
        val sine = sin(radians).toFloat() * framing.scale
        val aspect = frameWidthPx.toFloat() / frameHeightPx
        out.fill(0f)
        // Column-major: out[column * 4 + row].
        out[0] = cosine
        out[1] = sine * aspect
        out[4] = -sine / aspect
        out[5] = cosine
        out[10] = 1f
        out[12] = (framing.centerX - CENTER) * 2f
        out[13] = -(framing.centerY - CENTER) * 2f
        out[15] = 1f
    }

    private const val CENTER = 0.5f
    private const val HALF_TURN_DEGREES = 180.0
}
