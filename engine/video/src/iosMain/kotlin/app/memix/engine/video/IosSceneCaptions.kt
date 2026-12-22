package app.memix.engine.video

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.memix.core.domain.Logger
import app.memix.core.model.project.BoxSize
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.Transform
import app.memix.engine.video.compositor.CaptionPainter
import app.memix.engine.video.compositor.CaptionTypefaces
import app.memix.engine.video.compositor.CoreTextCaptionLayout
import kotlin.math.ceil
import kotlin.math.max
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSLock
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * Draws a photo text layer with the same Core Text layout and painter as the video compositor (spec P2-03 → How a caption draws; the twin of `AndroidSceneCaptions`), so a
 * style gives the same picture in both editors and in the video: the bundled fonts (Teko for Devanagari), outline, shadow and box of [CoreTextCaptionLayout] and
 * [CaptionPainter].
 *
 * Each caption is laid out once in canvas pixels and painted once into a transparent picture, kept by words, style, look and canvas size (the most recently used
 * [MAX_CAPTIONS], within [MAX_BYTES] of pictures); a drag only moves the picture. The picture is made at the pixels the scene draws it at (the scope's pixels per canvas
 * pixel times the layer's scale, rounded up to half a pixel with some headroom), so a caption stays sharp on the export and on the stage and is made again only when the
 * wanted size outgrows the one it has. Drawn at an opacity below 100% the picture is composited whole, so the outline never shows through the fill.
 *
 * Draws on whichever thread the scene is drawn on (the draw phase, or the export's): the cache is touched under a lock held for one caption at most. Typeface loading
 * is the caller's (`PrepareCaptionsUseCase`); before it finishes the system's bold face draws, as in the measurer.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosSceneCaptions(private val typefaces: CaptionTypefaces, private val logger: Logger) : app.memix.core.ui.scene.SceneCaptions {
    private data class Key(val text: String, val style: CaptionStyle, val look: CaptionLook, val canvasWidthPx: Int, val canvasHeightPx: Int)

    private class Painted(val bitmap: ImageBitmap, val marginPx: Float, val unitsWide: Float, val unitsHigh: Float, val steps: Int)

    private class Entry(val layout: CoreTextCaptionLayout, var painted: Painted?) {
        val bytes: Long get() = painted?.let { it.bitmap.width.toLong() * it.bitmap.height * BYTES_PER_PIXEL } ?: 0L
    }

    // Oldest first: an entry that is used is taken out and put back at the end (Kotlin/Native's LinkedHashMap has no access order).
    private val entries = LinkedHashMap<Key, Entry>()
    private val lock = NSLock()
    private val marks = HashMap<Pair<Int, Int>, ImageBitmap?>()

    override fun measure(text: String, style: CaptionStyle, canvasWidthPx: Int, canvasHeightPx: Int, look: CaptionLook): BoxSize {
        if (text.isBlank()) return BoxSize(0f, 0f)
        return locked {
            val layout = entryOf(Key(text, style, look, canvasWidthPx, canvasHeightPx))?.layout ?: return@locked BoxSize(0f, 0f)
            BoxSize(layout.blockWidthPx, layout.blockHeightPx)
        }
    }

    override fun draw(scope: DrawScope, text: String, style: CaptionStyle, transform: Transform, opacity: Float, canvasWidthPx: Int, canvasHeightPx: Int, look: CaptionLook) {
        if (text.isBlank() || opacity <= 0f) return
        // The scope's pixels per canvas pixel: the scene scales its scope to the output, and `size` is the output's.
        val pixelsPerUnit = scope.size.width / canvasWidthPx
        val painted = locked {
            val entry = entryOf(Key(text, style, look, canvasWidthPx, canvasHeightPx)) ?: return@locked null
            paintedFor(entry, pixelsPerUnit * transform.scale)
        } ?: return
        val layoutWidth = painted.unitsWide - 2f * painted.marginPx
        val layoutHeight = painted.unitsHigh - 2f * painted.marginPx
        scope.withTransform({
            translate(transform.centerX * canvasWidthPx, transform.centerY * canvasHeightPx)
            rotate(transform.rotationDegrees, Offset.Zero)
            scale(transform.scale, transform.scale, Offset.Zero)
            translate(-(layoutWidth / 2f + painted.marginPx), -(layoutHeight / 2f + painted.marginPx))
            scale(painted.unitsWide / painted.bitmap.width, painted.unitsHigh / painted.bitmap.height, Offset.Zero)
        }) {
            drawImage(painted.bitmap, alpha = opacity.coerceIn(0f, 1f), filterQuality = FilterQuality.Medium)
        }
    }

    override fun drawWatermark(scope: DrawScope, widthPx: Int, heightPx: Int) {
        val mark = locked {
            // Made once per picture size (an export draws one picture, a GIF draws every frame), as Android's `WatermarkOverlay` keeps its text. A size that failed is
            // remembered as failed, so a GIF doesn't try and log again on every frame.
            val key = widthPx to heightPx
            if (key in marks) return@locked marks[key]
            if (marks.size >= MAX_MARKS) marks.clear()
            SceneWatermark.make(typefaces, widthPx, heightPx).also { made ->
                marks[key] = made
                if (made == null) logger.error(TAG, "The mark couldn't be drawn on a $widthPx x $heightPx picture; the export goes out without it", null)
            }
        } ?: return
        scope.drawImage(mark, filterQuality = FilterQuality.None)
    }

    // The layout of [key], made when it isn't there (null when Core Text can't lay it out); the entry becomes the most recently used. Under the lock.
    private fun entryOf(key: Key): Entry? {
        entries.remove(key)?.let { entries[key] = it; return it }
        val layout = CoreTextCaptionLayout.make(key.text, key.style, key.canvasWidthPx, key.canvasHeightPx, key.look, typefaces) ?: return null
        val entry = Entry(layout, null)
        entries[key] = entry
        evictOverLimits(keep = key)
        return entry
    }

    // The picture at about [wantedPixelsPerUnit], made again only when it is too small or far too big for what is wanted. Under the lock.
    private fun paintedFor(entry: Entry, wantedPixelsPerUnit: Float): Painted? {
        val neededSteps = max(1, ceil(wantedPixelsPerUnit * STEPS_PER_PIXEL).toInt())
        val have = entry.painted
        if (have != null && have.steps >= neededSteps && have.steps <= neededSteps * TOO_BIG_FACTOR) return have
        val steps = max(1, ceil(neededSteps * HEADROOM).toInt())
        val picture = CaptionPainter.paint(entry.layout, steps.toDouble() / STEPS_PER_PIXEL, keepPixels = true) ?: return have
        val pixels = picture.pixels ?: return have
        val info = ImageInfo(picture.widthPx, picture.heightPx, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val bitmap = Image.makeRaster(info, pixels, picture.widthPx * BYTES_PER_PIXEL).toComposeImageBitmap()
        return Painted(bitmap, picture.marginPx, picture.unitsWide, picture.unitsHigh, steps).also { entry.painted = it }
    }

    private fun evictOverLimits(keep: Key) {
        var bytes = entries.values.sumOf { it.bytes }
        val iterator = entries.entries.iterator()
        while ((entries.size > MAX_CAPTIONS || bytes > MAX_BYTES) && iterator.hasNext()) {
            val oldest = iterator.next()
            if (oldest.key == keep) continue
            bytes -= oldest.value.bytes
            oldest.value.layout.close()
            iterator.remove()
        }
    }

    private inline fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    private companion object {
        const val TAG = "MemixPhotoCaptions"
        const val MAX_MARKS = 4
        const val MAX_CAPTIONS = 64
        const val MAX_BYTES = 96L * 1024 * 1024
        const val BYTES_PER_PIXEL = 4

        // Picture sizes are counted in half pixels per canvas pixel; made a quarter bigger than asked so a pinch doesn't repaint at every step, and made again when more
        // than three times too big.
        const val STEPS_PER_PIXEL = 2
        const val HEADROOM = 1.25
        const val TOO_BIG_FACTOR = 3
    }
}
