package app.memix.engine.video.compositor

import app.memix.core.model.project.PixelSize
import app.memix.engine.video.CompositionPlan
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage

/**
 * Everything the compositor needs to draw one composition's frames, shared by its instructions: the renderer with its photo and sticker caches, and the frame size.
 * Made by [CompositorFraming] with the composition and released with it ([close]), which empties the caches on the render queue.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CompositorRecipe(plan: CompositionPlan, val frame: PixelSize, live: LiveFrameState?, mark: CIImage?) {
    val renderer = FrameRenderer(plan, frame, live, mark)

    fun close() = CompositorQueue.run { renderer.clear() }
}
