package app.memix.core.domain.template

import app.memix.core.domain.Outcome
import app.memix.core.domain.video.VideoEngine
import app.memix.core.model.project.MediaRef

/**
 * The first frame of a clip the user put into a slot, or the photo itself, cropped to a square of [sizePx] pixels, as encoded
 * picture bytes for the slot row's thumbnail. Null when it can't be read; the row then keeps its empty look. Reads the file: off the main thread.
 */
class ReadSlotThumbnailUseCase(private val videoEngine: VideoEngine) {
    suspend operator fun invoke(media: MediaRef, sizePx: Int): ByteArray? =
        videoEngine.openThumbnails().use { reader ->
            (reader.thumbnail(media, timeUs = 0L, sizePx = sizePx) as? Outcome.Success)?.value?.jpegBytes
        }
}
