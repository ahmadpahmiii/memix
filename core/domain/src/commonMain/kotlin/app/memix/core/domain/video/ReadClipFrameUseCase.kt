package app.memix.core.domain.video

import app.memix.core.domain.Outcome
import app.memix.core.domain.project.sourceTimeOf
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind

/**
 * Reads the picture the Crop screen shows for [clip] (P4-16 D7): its frame at [atUs] on the timeline when the playhead is inside the clip, else its first frame,
 * in the file's own shape (the clip's crop, turns and mirrors are the screen's to draw), scaled to at most [CROP_LONG_SIDE_PX] on the long side and never above
 * the source. Reads the file: off the main thread; the engine's reader is opened and closed here. Fails with [app.memix.core.domain.AppError.NotFound]
 * when the file isn't on the phone and [app.memix.core.domain.AppError.Unexpected] when the frame can't be read.
 */
class ReadClipFrameUseCase(private val videoEngine: VideoEngine) {
    suspend operator fun invoke(clip: MediaClip, atUs: Long): Outcome<Thumbnail> {
        val insideClip = atUs >= clip.startUs && atUs < clip.startUs + clip.durationUs
        val sourceTimeUs = if (clip.source.kind == MediaKind.IMAGE) 0L else sourceTimeOf(clip, if (insideClip) atUs else clip.startUs)
        val longSidePx = clip.source.pixelSize?.let { maxOf(it.widthPx, it.heightPx) }?.takeIf { it > 0 }?.coerceAtMost(CROP_LONG_SIDE_PX) ?: CROP_LONG_SIDE_PX
        return videoEngine.openThumbnails().use { reader -> reader.frame(clip.source, sourceTimeUs, longSidePx) }
    }

    companion object {
        /** The Crop screen's stage is never bigger than this on its long side (spec P4-16 → The Crop screen for a clip). */
        const val CROP_LONG_SIDE_PX = 2048
    }
}
