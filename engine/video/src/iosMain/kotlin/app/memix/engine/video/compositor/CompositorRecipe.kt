package app.memix.engine.video.compositor

import app.memix.core.domain.Logger
import app.memix.core.model.project.PixelSize
import app.memix.engine.video.CompositionPlan
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage

/**
 * Everything the compositor needs to draw one composition's frames, shared by its instructions: the renderer with its photo and sticker caches, and the frame size.
 * Made by [CompositorFraming] with the composition and released with it ([close]), which empties the caches on the render queue.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CompositorRecipe(plan: CompositionPlan, val frame: PixelSize, live: LiveFrameState?, mark: CIImage?, assets: CompositorAssets, private val logger: Logger?) {
    val renderer = FrameRenderer(plan, frame, live, mark, assets, logger)

    /** Where the masks of removed backgrounds are read from (shared by every composition of the app). */
    val cutOuts: CutOutMaskSource = assets.cutOuts

    // Counted on the render queue, read when the recipe closes: a debug check that AVFoundation really asked this compositor for frames.
    @kotlin.concurrent.Volatile
    private var requests = 0

    init {
        // The context makes its GPU state on first use; do it now, off the first frame.
        SharedCoreImage.context
    }

    fun countRequest() {
        requests += 1
    }

    /** Makes the first captions on the calling (building) thread, off the render queue. */
    fun prepareCaptions() = renderer.prepareCaptions()

    /** Decodes the photos of the first stretch ahead of the first request, on the render queue (the caches belong to it). */
    fun prefetch(first: FrameSegment) = CompositorQueue.run { renderer.prefetch(first) }

    fun close() {
        // At once, so a request of the item being let go that is still queued decodes nothing; the caches are emptied on the queue.
        renderer.closed = true
        // The masks of this composition's clips leave memory with it; another composition showing the same clip reads them again.
        cutOuts.release(renderer.cutOutClips())
        logger?.debug(TAG, "Compositor closed after $requests frame request(s)")
        CompositorQueue.run { renderer.clear() }
    }

    private companion object {
        const val TAG = "IosCompositor"
    }
}
