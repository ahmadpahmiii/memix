package app.memix.engine.photo

import app.memix.core.domain.photo.PhotoRenderer
import app.memix.core.domain.photo.ScenePictureBaker
import app.memix.core.domain.stickerpack.StickerPackEncoder
import app.memix.core.ui.scene.ImageToolRenderer
import app.memix.core.ui.scene.SavedPictureSource
import app.memix.core.ui.scene.SceneImageSource
import kotlinx.coroutines.Dispatchers
import org.koin.dsl.module

// P7-09a: the photo engine on ImageIO, Core Graphics and Skia (TECHNICAL_DESIGN -> Photo rendering, iOS). Work runs on the shared Default pool: `Dispatchers.IO` isn't public
// in Kotlin/Native, and every call here is a short decode, an encode or a file write.
actual val photoEngineModule = module {
    single<SceneImageSource> { IosSceneImageSource(Dispatchers.Default, logger = get()) }
    single<ImageToolRenderer> { IosImageToolRenderer(Dispatchers.Default, files = get(), logger = get()) }
    // One scene renderer for the export, the baker and the debug hooks, so the file equals what the editor drew.
    single { PhotoSceneRenderer(get(), get(), get(), get(), isFilePresent = { path -> ImageFiles.exists(path) }, drawDispatcher = Dispatchers.Default) }
    // The Photos save goes through the Sharer, the one door to PHPhotoLibrary (add-only), the same one the video export uses.
    single<PhotoRenderer> { IosPhotoRenderer(get(), gallery = get(), workDispatcher = Dispatchers.Default, logger = get()) }
    single<ScenePictureBaker> { IosScenePictureBaker(get(), Dispatchers.Default, get()) }
    single<StickerPackEncoder> { IosStickerPackEncoder(Dispatchers.Default, get()) }
    single<SavedPictureSource> { IosSavedPictureSource(Dispatchers.Default, get()) }
}
