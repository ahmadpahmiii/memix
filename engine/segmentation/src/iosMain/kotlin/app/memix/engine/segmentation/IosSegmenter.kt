package app.memix.engine.segmentation

import app.memix.core.domain.segmentation.ModelPreparation
import app.memix.core.domain.segmentation.ModelState
import app.memix.core.domain.segmentation.SegmentationOutcome
import app.memix.core.domain.segmentation.Segmenter
import app.memix.core.domain.segmentation.VideoCutOutCoverage
import app.memix.core.domain.segmentation.VideoCutOutEvent
import app.memix.core.domain.segmentation.VideoCutOutRequest
import kotlinx.coroutines.flow.Flow

/**
 * [Segmenter] on Apple Vision (P7-07a): photos through [VisionPhotoSegmenter], people in video through [IosPersonVideoCutter]. The models are part of iOS 17 (our deployment target),
 * so the model is always on the phone and there is nothing to prepare.
 */
internal class IosSegmenter(
    private val photos: VisionPhotoSegmenter,
    private val videoCutter: IosPersonVideoCutter,
) : Segmenter {
    init {
        // Starts following the app's state now, so a cut begun while the app is in the background pauses.
        AppForeground.isActive
    }

    override suspend fun modelState(): ModelState = ModelState.Ready

    override suspend fun prepareModel(onProgress: (Float?) -> Unit): ModelPreparation = ModelPreparation.Ready

    override suspend fun segmentImage(sourcePath: String): SegmentationOutcome = photos.segment(sourcePath)

    override fun cutOutVideo(request: VideoCutOutRequest): Flow<VideoCutOutEvent> = videoCutter.cut(request)

    override suspend fun videoCutOutCoverage(request: VideoCutOutRequest): VideoCutOutCoverage = videoCutter.coverage(request)

    override suspend fun trimVideoCutOutCache(keepSourcePaths: Set<String>) = videoCutter.trim(keepSourcePaths)
}
