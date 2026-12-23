package app.memix.engine.photo.gif

import app.memix.core.domain.photo.gifPlan
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerAnimationCatalog
import app.memix.engine.photo.PhotoSceneRenderer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Makes the photo editor's animated GIF (spec docs/ux/specs/P4-12-stickers-in-video.md → Export: GIF): the scene drawn by [PhotoSceneRenderer] for each of the
 * [StickerAnimationCatalog.GIF_FPS] frames a second, at the same times the editor's clock would show, so the file matches the canvas. Two passes over the scene, one frame in
 * memory at a time: a few sample frames build the file's one palette, then every frame is drawn, reduced to it and written. Checks for cancellation between frames.
 */
internal class GifSceneEncoder(private val renderer: PhotoSceneRenderer, private val cpuDispatcher: CoroutineDispatcher) {
    /**
     * Writes [project]'s GIF at [output] pixels to [out], reporting 0 to 1 through [onProgress] (the sample pass is the first tenth). Throws
     * [IllegalArgumentException] when nothing is animated; cancellation and the renderer's errors pass through.
     */
    suspend fun encode(project: Project, output: PixelSize, watermark: Boolean, out: GifOutput, onProgress: (Float) -> Unit) {
        val plan = requireNotNull(project.gifPlan()) { "The scene has nothing animated to make a GIF of" }
        val session = renderer.open(project, output, watermark)
        try {
            val pixels = IntArray(output.widthPx * output.heightPx)
            val palette = paletteOf(session, plan.frameCount, pixels, onProgress)
            val encoder = GifEncoder(output.widthPx, output.heightPx, palette, StickerAnimationCatalog.GIF_FRAME_DELAY_CS, out)
            encoder.begin()
            for (index in 0 until plan.frameCount) {
                currentCoroutineContext().ensureActive()
                val frame = session.draw(StickerAnimationCatalog.gifFrameTimeUs(index))
                frame.readPixels(pixels)
                // Reducing a frame is the heavy part: on the compute pool, while the write stays on the caller's I/O thread.
                encoder.write(withContext(cpuDispatcher) { encoder.quantize(pixels) })
                onProgress(SAMPLE_SHARE + (1f - SAMPLE_SHARE) * (index + 1) / plan.frameCount)
            }
            encoder.finish()
        } finally {
            session.close()
        }
    }

    // The palette from frames spread evenly over the loop (the first always): the stickers' colors differ little from frame to frame.
    private suspend fun paletteOf(session: app.memix.engine.photo.SceneSession, frameCount: Int, pixels: IntArray, onProgress: (Float) -> Unit): GifPalette {
        val builder = GifPaletteBuilder()
        val samples = minOf(frameCount, MAX_SAMPLE_FRAMES)
        for (sample in 0 until samples) {
            currentCoroutineContext().ensureActive()
            val index = sample * frameCount / samples
            session.draw(StickerAnimationCatalog.gifFrameTimeUs(index)).readPixels(pixels)
            withContext(cpuDispatcher) { builder.addFrame(pixels) }
            onProgress(SAMPLE_SHARE * (sample + 1) / samples)
        }
        return builder.build()
    }

    private companion object {
        const val MAX_SAMPLE_FRAMES = 12
        const val SAMPLE_SHARE = 0.1f
    }
}
