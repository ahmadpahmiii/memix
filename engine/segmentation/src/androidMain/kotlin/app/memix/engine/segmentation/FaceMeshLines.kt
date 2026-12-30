package app.memix.engine.segmentation

import app.memix.core.model.project.FaceShape

/** The lines Memix keeps of a face, from the 478 points of MediaPipe's Face Mesh: [pointOf] gives a point by its number in the mesh as shares of the photo's sides. */
internal fun faceShapeOf(pointOf: (Int) -> Pair<Float, Float>): FaceShape {
    fun line(numbers: IntArray) = numbers.flatMap { number -> pointOf(number).toList() }
    return FaceShape(line(OUTLINE), listOf(line(RIGHT_EYE), line(LEFT_EYE)), listOf(line(RIGHT_BROW), line(LEFT_BROW)), line(LIPS), line(MOUTH), line(NOSE))
}

// The point numbers of the mesh (canonical_face_model_uv_visualization in MediaPipe), as each line runs around; right and left are the person's own.
private val OUTLINE = intArrayOf(10, 297, 284, 389, 454, 361, 397, 379, 400, 152, 176, 150, 172, 132, 234, 162, 54, 67)
internal val RIGHT_EYE = intArrayOf(33, 7, 163, 144, 145, 153, 154, 155, 133, 173, 157, 158, 159, 160, 161, 246)
internal val LEFT_EYE = intArrayOf(263, 249, 390, 373, 374, 380, 381, 382, 362, 398, 384, 385, 386, 387, 388, 466)
private val RIGHT_BROW = intArrayOf(70, 63, 105, 66, 107, 55, 65, 52, 53, 46)
private val LEFT_BROW = intArrayOf(300, 293, 334, 296, 336, 285, 295, 282, 283, 276)
private val LIPS = intArrayOf(61, 146, 91, 181, 84, 17, 314, 405, 321, 375, 291, 409, 270, 269, 267, 0, 37, 39, 40, 185)
private val MOUTH = intArrayOf(78, 95, 88, 178, 87, 14, 317, 402, 318, 324, 308, 415, 310, 311, 312, 13, 82, 81, 80, 191)
private val NOSE = intArrayOf(129, 4, 358)

/** The middle of each iris. */
internal const val RIGHT_IRIS = 468
internal const val LEFT_IRIS = 473
