package app.memix.engine.video.compositor

import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.PixelSize
import app.memix.engine.video.CaptionClip
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.round
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage
import platform.Foundation.NSLock

/**
 * The captions of a composition (P1-10, P2-03, P2-11), the twin of Android's `CaptionOverlay`: each shown caption is laid out with Core Text and drawn once into a
 * transparent picture ([CaptionPainter]), kept in a small cache, and every frame only moves that picture: placed at the caption's centre, scaled and turned
 * clockwise about it (keyframes move it, `CaptionClip.transformAt`), and laid over the frame in caption order, after the stickers. Nothing is laid out or drawn
 * per frame once a caption is in the cache.
 *
 * - **Cache:** per caption, one layout and one picture, at most [MAX_CAPTIONS] captions and [MAX_BYTES] of pictures, least recently used out. A picture is made at
 *   the size it is shown at (pixels per canvas pixel rounded up to half a pixel), so a caption scaled up on the stage stays sharp and one at scale 1 isn't
 *   oversized; it is made again only when the caption, its style, the canvas or that size changes. A caption starting within [LOOK_AHEAD_US] is made a frame
 *   ahead, one per frame, so its first frame doesn't stall.
 * - **Hiding:** the caption the editor's stand-in draws ([LiveFrameState.hiddenCaption]) is left out.
 * - **Animations (P7-04a2):** the in, out and loop animations of `CaptionClip` change the picture's placement, opacity and reveal; they are not drawn yet, the picture
 *   is shown still.
 *
 * Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CaptionStage(
    private val typefaces: CaptionTypefaces,
    private val live: LiveFrameState?,
    private val canvas: PixelSize,
    private val frame: PixelSize,
) {
    private class Entry(val clip: CaptionClip, val layout: CoreTextCaptionLayout, var picture: CaptionPicture?, var scaleSteps: Int, var lastUsed: Long)

    // Each entry says when a frame last used it; the oldest goes first. A hash map, so reading one in a frame allocates nothing.
    private val entries = HashMap<String, Entry>()
    private var tick = 0L

    // The build thread makes the first captions while the render queue may already be drawing: the cache is touched under this lock, held for one caption at most.
    private val lock = NSLock()
    private var madeNew = false
    private var pictureBytes = 0L
    private var releasedBytes = 0L
    private val toFrame = frame.widthPx.toDouble() / canvas.widthPx

    /** [below] with the captions shown at composition time [timeUs] laid over it, in order. */
    fun draw(captions: List<CaptionClip>, timeUs: Long, below: CIImage): CIImage {
        var picture = below
        val hidden = live?.hiddenCaption?.itemId
        var preparedAhead = false
        for (clip in captions) {
            if (!clip.isShownAt(timeUs)) {
                if (!preparedAhead && clip.startUs > timeUs && clip.startUs - timeUs <= LOOK_AHEAD_US) preparedAhead = prepareAhead(clip)
                continue
            }
            if (clip.itemId == hidden) continue
            picture = drawCaption(clip, timeUs)?.imageByCompositingOverImage(picture) ?: picture
        }
        return picture
    }

    /**
     * Makes the first captions of the composition (those starting soonest, as many as the cache holds), on the building thread, so the first frames don't wait for
     * Core Text.
     */
    fun prepareFirst(captions: List<CaptionClip>) {
        for (clip in captions.sortedBy { it.startUs }.take(MAX_CAPTIONS)) entryOf(clip, toFrame * clip.transformAt(clip.startUs).scale)
    }

    // True when the caption had to be made (so the frame spent its one look-ahead on it); false when it was there already.
    private fun prepareAhead(clip: CaptionClip): Boolean {
        entryOf(clip, toFrame * clip.transformAt(clip.startUs).scale)
        return madeNew
    }

    /** Bytes of pictures let go since the last call: the collector can't see what a dropped Core Image wrapper holds, so the compositor adds this to its count. */
    fun takeReleasedBytes(): Long = locked { releasedBytes.also { releasedBytes = 0L } }

    fun clear() = locked {
        entries.values.forEach { it.layout.close() }
        entries.clear()
        releasedBytes += pictureBytes
        pictureBytes = 0L
    }

    private inline fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    private fun drawCaption(clip: CaptionClip, timeUs: Long): CIImage? {
        val transform = clip.transformAt(timeUs)
        val entry = entryOf(clip, toFrame * transform.scale) ?: return null
        val picture = entry.picture ?: return null
        // TODO(P7-04a2): the animations of `clip` (alpha, scale, turn, offset, reveal) go here, on this placement and on the picture's opacity.
        val unitsPerPixelX = picture.unitsWide / picture.widthPx
        val unitsPerPixelY = picture.unitsHigh / picture.heightPx
        val map = Affine.scale(unitsPerPixelX.toDouble(), unitsPerPixelY.toDouble())
            .then(Affine.translate(-(picture.marginPx + entry.layout.blockWidthPx / 2.0), -(picture.marginPx + entry.layout.blockHeightPx / 2.0)))
            .then(Affine.scale(transform.scale.toDouble(), transform.scale.toDouble()))
            .then(Affine.rotateClockwise(transform.rotationDegrees.toDouble()))
            .then(Affine.translate(transform.centerX * canvas.widthPx.toDouble(), transform.centerY * canvas.heightPx.toDouble()))
            .then(Affine.scale(toFrame, toFrame))
        // Unturned, the picture goes to whole pixels, so the glyphs aren't blurred by a half-pixel offset.
        val placed = if (transform.rotationDegrees == 0f) Affine(map.a, map.b, map.c, map.d, round(map.tx), round(map.ty)) else map
        return picture.image.placedBy(placed, picture.heightPx.toDouble(), frame.heightPx.toDouble())
    }

    // The caption's entry with a picture at least [pixelsPerUnit] sharp, made if it isn't there. A picture is made again only when it is too soft (the wanted
    // size grew) or twice as big as needed, so a keyframed zoom doesn't repaint on every step.
    private fun entryOf(clip: CaptionClip, pixelsPerUnit: Double): Entry? = locked {
        madeNew = false
        val steps = ceil(pixelsPerUnit.coerceIn(MIN_SCALE, MAX_SCALE) * STEPS_PER_PIXEL).toInt()
        val kept = entries[clip.itemId]
        var entry = kept?.takeIf { it.clip === clip || (it.clip.text == clip.text && it.clip.style == clip.style) }
        if (kept != null && entry == null) {
            entries.remove(clip.itemId)
            forget(kept)
        }
        if (entry == null) {
            val layout = CoreTextCaptionLayout.make(clip.text, clip.style, canvas.widthPx, canvas.heightPx, CaptionLook.Text, typefaces) ?: return@locked null
            entry = Entry(clip, layout, null, 0, tick)
            entries[clip.itemId] = entry
        }
        entry.lastUsed = ++tick
        if (steps > entry.scaleSteps || steps * 2 < entry.scaleSteps) {
            entry.picture?.let { pictureBytes -= it.bytes; releasedBytes += it.bytes }
            entry.picture = CaptionPainter.paint(entry.layout, steps.toDouble() / STEPS_PER_PIXEL)
            entry.scaleSteps = steps
            entry.picture?.let { pictureBytes += it.bytes }
            madeNew = true
        }
        trim()
        entry
    }

    private fun trim() {
        while (entries.size > MAX_CAPTIONS || (pictureBytes > MAX_BYTES && entries.size > 1)) {
            val oldest = entries.entries.minByOrNull { it.value.lastUsed } ?: return
            entries.remove(oldest.key)
            forget(oldest.value)
        }
    }

    private fun forget(entry: Entry) {
        entry.picture?.let { pictureBytes -= it.bytes; releasedBytes += it.bytes }
        entry.layout.close()
    }

    private companion object {
        const val MAX_CAPTIONS = 16
        const val MAX_BYTES = 48L * 1024 * 1024
        const val LOOK_AHEAD_US = 1_000_000L
        const val STEPS_PER_PIXEL = 2.0
        const val MIN_SCALE = 0.5
        const val MAX_SCALE = 8.0
    }
}
