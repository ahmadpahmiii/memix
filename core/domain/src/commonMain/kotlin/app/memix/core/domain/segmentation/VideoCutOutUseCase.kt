package app.memix.core.domain.segmentation

import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.MediaClip
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Cuts the people out of a video clip (P4-13) through the [Segmenter] and judges the result: a finished cut in which fewer than
 * [CutOutVideoCatalog.NOTHING_FOUND_SHARE] of the frames hold a person is "nothing found". Features call this, never the segmenter. Collecting runs the work;
 * cancelling the collection stops it and keeps the frames already cut.
 */
class VideoCutOutUseCase(private val segmenter: Segmenter) {
    /** The request that cuts the trimmed source range of [clip]; null when the clip has no copy in the app's files (nothing to read). */
    fun requestFor(clip: MediaClip): VideoCutOutRequest? =
        clip.source.cachedCopyPath?.let { VideoCutOutRequest(it, clip.trimInUs, clip.trimOutUs) }

    /** The cut of [request] as it goes: progress, a pause for heat, then [VideoCutOutProgress.Done] or [VideoCutOutProgress.Failed]. */
    fun run(request: VideoCutOutRequest): Flow<VideoCutOutProgress> = segmenter.cutOutVideo(request).map { event ->
        when (event) {
            is VideoCutOutEvent.Progress -> VideoCutOutProgress.Working(event.fraction)
            VideoCutOutEvent.CoolingDown -> VideoCutOutProgress.CoolingDown
            is VideoCutOutEvent.Finished ->
                if (event.personShare < CutOutVideoCatalog.NOTHING_FOUND_SHARE) VideoCutOutProgress.NothingFound else VideoCutOutProgress.Done
            is VideoCutOutEvent.Failed -> VideoCutOutProgress.Failed(event.failure)
        }
    }

    /** How much of [request] is cut already; a complete cut needs no work (the cache-lost rule asks this when a project opens). */
    suspend fun coverage(request: VideoCutOutRequest): VideoCutOutCoverage = segmenter.videoCutOutCoverage(request)

    /** Frees cache space: old cuts go, the ones of [keep] (the open project's clips) stay. */
    suspend fun trimCache(keep: Set<String>) = segmenter.trimVideoCutOutCache(keep)
}

/** What the editor shows while [VideoCutOutUseCase.run] goes on. */
sealed interface VideoCutOutProgress {
    /** [fraction] of the range is cut, 0 to 1. */
    data class Working(val fraction: Float) : VideoCutOutProgress

    data object CoolingDown : VideoCutOutProgress

    data object Done : VideoCutOutProgress

    /** Fewer than 10% of the frames hold a person. */
    data object NothingFound : VideoCutOutProgress

    data class Failed(val failure: VideoCutOutFailure) : VideoCutOutProgress
}
