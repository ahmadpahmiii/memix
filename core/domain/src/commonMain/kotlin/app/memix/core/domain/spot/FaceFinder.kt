package app.memix.core.domain.spot

/** A part of a picture: its middle and size as shares of the picture's own width and height. */
data class PictureBox(val centerX: Float, val centerY: Float, val width: Float, val height: Float)

/** Finds faces on the device (L-30). `:engine:segmentation` implements it: MediaPipe on Android, Vision on iOS. Nothing leaves the phone. */
interface FaceFinder {
    /** The faces in an encoded picture, brow to chin, biggest first; empty when there are none or the picture can't be looked at. */
    suspend fun facesIn(jpegBytes: ByteArray): List<PictureBox>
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
