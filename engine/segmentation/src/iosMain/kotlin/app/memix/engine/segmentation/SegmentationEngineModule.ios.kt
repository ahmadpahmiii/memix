package app.memix.engine.segmentation

import app.memix.core.domain.segmentation.ModelPreparation
import app.memix.core.domain.segmentation.ModelState
import app.memix.core.domain.segmentation.SegmentationFailure
import app.memix.core.domain.segmentation.SegmentationOutcome
import app.memix.core.domain.segmentation.Segmenter
import app.memix.core.domain.segmentation.VideoCutOutCoverage
import app.memix.core.domain.segmentation.VideoCutOutEvent
import app.memix.core.domain.segmentation.VideoCutOutFailure
import app.memix.core.domain.segmentation.VideoCutOutRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.koin.dsl.module

actual val segmentationEngineModule = module {
    single<Segmenter> { UnsupportedSegmenter }
}

// TODO(P7-07): VNGenerateForegroundInstanceMaskRequest (iOS 17+), the same mask contract as the Android segmenter.
private object UnsupportedSegmenter : Segmenter {
    override suspend fun modelState() = ModelState.Unavailable(SegmentationFailure.UNSUPPORTED)

    override suspend fun prepareModel(onProgress: (Float?) -> Unit) = ModelPreparation.Failed(SegmentationFailure.UNSUPPORTED)

    override suspend fun segmentImage(sourcePath: String) = SegmentationOutcome.Failed(SegmentationFailure.UNSUPPORTED)

    // TODO(P7-07): VNGeneratePersonSegmentationRequest with one VNSequenceRequestHandler per clip, writing the same cache (CutOutCacheLayout).
    override fun cutOutVideo(request: VideoCutOutRequest): Flow<VideoCutOutEvent> = flowOf(VideoCutOutEvent.Failed(VideoCutOutFailure.UNAVAILABLE))

    override suspend fun videoCutOutCoverage(request: VideoCutOutRequest) = VideoCutOutCoverage(cutFrames = 0, totalFrames = 0)

    override suspend fun trimVideoCutOutCache(keepSourcePaths: Set<String>) = Unit
}
