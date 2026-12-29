package app.memix.core.domain.spot

import app.memix.core.model.project.FaceShape

/** A part of a picture: its middle and size as shares of the picture's own width and height. */
data class PictureBox(val centerX: Float, val centerY: Float, val width: Float, val height: Float)

/** The most faces of a photo that can be changed: more than a slider for everyone can redraw in a moment. */
const val MOST_FACES = 12

/** Finds faces on the device (L-30). `:engine:segmentation` implements it: MediaPipe on Android, Vision on iOS. Nothing leaves the phone. */
interface FaceFinder {
    /** The faces in an encoded picture, brow to chin, biggest first; empty when there are none or the picture can't be looked at. */
    suspend fun facesIn(jpegBytes: ByteArray): List<PictureBox>

    /** The lines of the [MOST_FACES] biggest faces in an [encoded] picture, biggest first, in shares of that picture (L-60); empty as [facesIn] is. */
    suspend fun linesIn(encoded: ByteArray): List<FaceShape>
}

/** The faces of a photo, biggest first, with their lines as the photo's file has them (L-60). */
class FindFacesUseCase(private val finder: FaceFinder) {
    /** [encoded] is the whole photo turned clockwise by [quarterTurns]: faces are only found the right way up. */
    suspend operator fun invoke(encoded: ByteArray, quarterTurns: Int): List<FaceShape> = finder.linesIn(encoded).map { it.turnedBack(quarterTurns) }

    private fun FaceShape.turnedBack(quarterTurns: Int): FaceShape {
        fun back(line: List<Float>): List<Float> = (1..quarterTurns).fold(line) { points, _ -> points.chunked(2).flatMap { (x, y) -> listOf(y, 1f - x) } }
        return FaceShape(back(outline), eyes.map(::back), brows.map(::back), back(lips), back(mouth), back(nose))
    }
}

/** The heads in a picture, biggest first: what the square is proposed on (L-30). */
class FindHeadsUseCase(private val finder: FaceFinder) {
    suspend operator fun invoke(jpegBytes: ByteArray): List<PictureBox> = finder.facesIn(jpegBytes).map(::headOf)

    // A finder's box is the face alone; hair and ears make the head about half as big again, more of it above.
    private fun headOf(face: PictureBox): PictureBox =
        PictureBox(face.centerX, face.centerY - face.height * HEAD_RISE, face.width * HEAD_GROWTH, face.height * HEAD_GROWTH)

    private companion object {
        const val HEAD_GROWTH = 1.5f
        const val HEAD_RISE = 0.1f
    }
}
