package app.memix.engine.segmentation

import app.memix.core.domain.cutout.CutOutCacheLayout
import app.memix.core.domain.eyes.EyeFinder
import app.memix.core.domain.segmentation.Segmenter
import app.memix.core.domain.spot.FaceFinder
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

actual val segmentationEngineModule = module {
    single<FaceFinder> { MediaPipeFaceFinder(androidContext(), Dispatchers.Default, logger = get()) }
    single<EyeFinder> { MediaPipeEyeFinder(androidContext(), logger = get()) }
    single<Segmenter> {
        MlKitSegmenter(
            clients = SubjectSegmenterClients(androidContext()),
            installer = SubjectModelInstaller(androidContext()),
            filesDir = androidContext().filesDir,
            ioDispatcher = Dispatchers.IO,
            cpuDispatcher = Dispatchers.Default,
            logger = get(),
            videoCutter = PersonVideoCutter(
                context = androidContext(),
                filesDir = androidContext().filesDir,
                cacheRoot = File(androidContext().cacheDir, CutOutCacheLayout.ROOT_NAME),
                cpuDispatcher = Dispatchers.Default,
                cutDispatcher = Dispatchers.IO.limitedParallelism(1),
                logger = get(),
            ),
        )
    }
}
