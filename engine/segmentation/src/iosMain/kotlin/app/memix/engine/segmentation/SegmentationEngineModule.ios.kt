package app.memix.engine.segmentation

import app.memix.core.domain.eyes.EyeFinder
import app.memix.core.domain.segmentation.Segmenter
import app.memix.core.domain.spot.FaceFinder
import app.memix.core.domain.segmentation.SegmentationFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.flow.flowOf
import org.koin.dsl.module

@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
actual val segmentationEngineModule = module {
    single<FaceFinder> { VisionFaceFinder(Dispatchers.Default, logger = get()) }
    single<EyeFinder> { VisionEyeFinder(logger = get()) }
    single<Segmenter> {
        val filesDirectory = IosSegmentationPaths.filesDirectory()
        val cacheRoot = IosSegmentationPaths.cutOutCacheRoot()
        if (filesDirectory == null || cacheRoot == null) {
            // No app folders to read or write (never seen on a phone): every call says "can't" instead of crashing.
            NoFoldersSegmenter
        } else {
            IosSegmenter(
                photos = VisionPhotoSegmenter(filesDirectory, Dispatchers.Default, logger = get()),
                videoCutter = IosPersonVideoCutter(
                    filesDirectory = filesDirectory,
                    cacheRoot = cacheRoot,
                    cpuDispatcher = Dispatchers.Default,
                    // One thread for the cut, kept for the app's life: the cut blocks for minutes on a decoder and on Vision, so it must not hold a shared Default thread.
                    cutDispatcher = newSingleThreadContext("memix.cutout"),
                    logger = get(),
                ),
            )
        }
    }
}

private object NoFoldersSegmenter : Segmenter {
    override suspend fun modelState() = app.memix.core.domain.segmentation.ModelState.Unavailable(SegmentationFailure.UNSUPPORTED)

    override suspend fun prepareModel(onProgress: (Float?) -> Unit) = app.memix.core.domain.segmentation.ModelPreparation.Failed(SegmentationFailure.UNSUPPORTED)

    override suspend fun segmentImage(sourcePath: String) = app.memix.core.domain.segmentation.SegmentationOutcome.Failed(SegmentationFailure.UNSUPPORTED)

    override fun cutOutVideo(request: app.memix.core.domain.segmentation.VideoCutOutRequest) =
        flowOf<app.memix.core.domain.segmentation.VideoCutOutEvent>(app.memix.core.domain.segmentation.VideoCutOutEvent.Failed(app.memix.core.domain.segmentation.VideoCutOutFailure.UNAVAILABLE))

    override suspend fun videoCutOutCoverage(request: app.memix.core.domain.segmentation.VideoCutOutRequest) = app.memix.core.domain.segmentation.VideoCutOutCoverage(0, 0)

    override suspend fun trimVideoCutOutCache(keepSourcePaths: Set<String>) = Unit
}
