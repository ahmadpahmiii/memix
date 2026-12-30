package app.memix.engine.video.compositor

import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.PixelSize
import app.memix.engine.video.CaptionClip
import app.memix.core.domain.project.TextAnimationFrame
import app.memix.core.model.project.TextAnimationCatalog
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage
import platform.CoreImage.CIVector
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
 * - **Animations (P4-11, P7-04a2b):** the in, out and loop animations of `CaptionClip` come from the shared `TextAnimationFrame` (one pure function of the caption's own
 *   time, the same one Android's `CaptionOverlay` asks) and are drawn on the cached picture: offset (a share of the canvas's shorter side), scale and turn are part of the
 *   placement, alpha is the picture's opacity as one group, and Typewriter and Erase crop the picture to the revealed part (`CoreTextCaptionLayout.reveal`) at a cluster
 *   boundary. Nothing is laid out or painted again per frame: the picture is made for the largest size the animation takes it to (Pop's overshoot, Pulse's peak), so the
 *   repaint hysteresis below doesn't trigger as it moves. A caption with a box and a reveal is two pictures (the box is never clipped, as on Android).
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
    private class Entry(
        val clip: CaptionClip,
        val layout: CoreTextCaptionLayout,
        var picture: CaptionPicture?,
        var scaleSteps: Int,
        var lastUsed: Long,
        /** The box alone, when the words are revealed bit by bit and the box mustn't be clipped with them; [picture] then holds everything else. */
        var box: CaptionPicture? = null,
        var splitsBox: Boolean = false,
        /** The first [bentCount] clusters of bent words (L-44), while a reveal shows them bit by bit. */
        var bentWords: CIImage? = null,
        var bentCount: Int = 0,
    )

    // Each entry says when a frame last used it; the oldest goes first. A hash map, so reading one in a frame allocates nothing.
    private val entries = HashMap<String, Entry>()
    private var tick = 0L

    // The build thread makes the first captions while the render queue may already be drawing: the cache is touched under this lock, held for one caption at most.
    private val lock = NSLock()
    private var madeNew = false
    private var pictureBytes = 0L
    private var releasedBytes = 0L
    private val toFrame = frame.widthPx.toDouble() / canvas.widthPx
    private val shortSidePx = min(canvas.widthPx, canvas.heightPx).toDouble()

    // Refilled in place every frame: the animation of the caption being drawn.
    private val animation = TextAnimationFrame()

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
        for (clip in captions.sortedBy { it.startUs }.take(MAX_CAPTIONS)) entryOf(clip, pixelsPerUnitOf(clip, clip.transformAt(clip.startUs).scale))
    }

    // True when the caption had to be made (so the frame spent its one look-ahead on it); false when it was there already.
    private fun prepareAhead(clip: CaptionClip): Boolean {
        entryOf(clip, pixelsPerUnitOf(clip, clip.transformAt(clip.startUs).scale))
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
        clip.animateInto(animation, timeUs)
        // As Android's `CaptionLayout.draw`: a caption faded out or shrunk to nothing is not drawn.
        if (animation.alpha <= 0f || animation.scale <= 0f) return null
        val entry = entryOf(clip, pixelsPerUnitOf(clip, transform.scale)) ?: return null
        val picture = entry.picture ?: return null
        val shown = shownImage(entry, picture) ?: return null
        val scale = transform.scale * animation.scale
        val rotation = transform.rotationDegrees + animation.rotationDegrees
        val unitsPerPixelX = picture.unitsWide / picture.widthPx
        val unitsPerPixelY = picture.unitsHigh / picture.heightPx
        val centerX = transform.centerX * canvas.widthPx.toDouble() + animation.offsetXShare * shortSidePx
        val centerY = transform.centerY * canvas.heightPx.toDouble() + animation.offsetYShare * shortSidePx
        val map = Affine.scale(unitsPerPixelX.toDouble(), unitsPerPixelY.toDouble())
            .then(Affine.translate(-(picture.marginPx + entry.layout.blockWidthPx / 2.0), -(picture.marginPx + entry.layout.blockHeightPx / 2.0)))
            .then(Affine.scale(scale.toDouble(), scale.toDouble()))
            .then(Affine.rotateClockwise(rotation.toDouble()))
            .then(Affine.translate(centerX, centerY))
            .then(Affine.scale(toFrame, toFrame))
        // Unturned and still, the picture goes to whole pixels, so the glyphs aren't blurred by a half-pixel offset; while an animation moves it, it doesn't snap (Android doesn't).
        val placed = if (rotation == 0f && animation.isIdentity) Affine(map.a, map.b, map.c, map.d, round(map.tx), round(map.ty)) else map
        return faded(shown.placedBy(placed, picture.heightPx.toDouble(), frame.heightPx.toDouble()), animation.alpha)
    }

    // The picture with the reveal applied: the whole picture, or its part up to the cluster the animation has reached (the box, which is never clipped, laid under it).
    // Null when nothing shows (a reveal at zero clusters of a caption with no box).
    private fun shownImage(entry: Entry, picture: CaptionPicture): CIImage? {
        val count = animation.revealCount
        val total = entry.layout.clusterCount
        val box = entry.box
        if (count == TextAnimationFrame.REVEAL_ALL || count >= total) return if (box == null) picture.image else picture.image.imageByCompositingOverImage(box.image)
        val words = if (count <= 0) null else revealed(entry, picture, count)
        return when {
            words == null -> box?.image
            box == null -> words
            else -> words.imageByCompositingOverImage(box.image)
        }
    }

    // The words' picture cut to what the first [count] clusters show: everything above the line that holds the last one, and that line up to the end of that cluster
    // (the two rectangles of Android's `clipToRevealed`, laid together; they never overlap).
    private fun revealed(entry: Entry, picture: CaptionPicture, count: Int): CIImage {
        val layout = entry.layout
        if (layout.bent != null) return revealedBent(entry, count) ?: picture.image
        val reach = max(picture.unitsWide, picture.unitsHigh)
        val reveal = layout.reveal(count, reach)
        val pixelsPerUnitX = picture.widthPx / picture.unitsWide.toDouble()
        val pixelsPerUnitY = picture.heightPx / picture.unitsHigh.toDouble()
        val wordsX = (picture.marginPx + layout.boxPaddingXPx).toDouble()
        val wordsY = (picture.marginPx + layout.boxPaddingYPx).toDouble()
        val height = picture.heightPx.toDouble()
        // Words' coordinates to picture pixels, top-left origin; the crop clamps whatever lies past the picture.
        fun rect(left: Float, top: Float, right: Float, bottom: Float) =
            PixelRect((wordsX + left) * pixelsPerUnitX, (wordsY + top) * pixelsPerUnitY, (right - left) * pixelsPerUnitX, (bottom - top) * pixelsPerUnitY).toCi(height)
        val above = picture.image.imageByCroppingToRect(rect(-reach, -reach, layout.wordsWidthPx + reach, reveal.lineTop))
        val line = picture.image.imageByCroppingToRect(rect(reveal.left, reveal.lineTop, reveal.right, reveal.lineBottom))
        return line.imageByCompositingOverImage(above)
    }

    // Bent words can't be cut by a rectangle, so they are drawn again whenever one more cluster shows.
    // shortcut: one Core Text drawing per revealed letter (about 25 a second), draw the clusters once each if a phone can't keep up.
    private fun revealedBent(entry: Entry, count: Int): CIImage? {
        if (entry.bentCount != count) {
            val part = if (entry.box != null) CaptionPainter.Part.WITHOUT_BOX else CaptionPainter.Part.ALL
            entry.bentWords = CaptionPainter.paint(entry.layout, entry.scaleSteps.toDouble() / STEPS_PER_PIXEL, part = part, shown = count)?.image
            entry.bentCount = count
        }
        return entry.bentWords
    }

    // The whole group at one opacity, in 255 steps as Android's layer alpha: box, shadow, outline and fill never darken each other where they overlap.
    private fun faded(picture: CIImage, alpha: Float): CIImage {
        val steps = (alpha * ALPHA_STEPS).roundToInt().coerceIn(0, ALPHA_STEPS)
        if (steps == ALPHA_STEPS) return picture
        val opacity = steps.toDouble() / ALPHA_STEPS
        return picture.imageByApplyingFilter("CIColorMatrix", mapOf<Any?, Any?>("inputAVector" to CIVector.vectorWithX(0.0, 0.0, 0.0, opacity)))
    }

    // Canvas-to-frame pixels the caption's picture must be sharp at: its scale, and the most an animation takes it to (Zoom starts big, Pop overshoots, Pulse peaks), so the picture is
    // made once for the whole animation and the hysteresis below never repaints as it moves.
    private fun pixelsPerUnitOf(clip: CaptionClip, scale: Float): Double = toFrame * scale * peakAnimationScale(clip)

    private fun peakAnimationScale(clip: CaptionClip): Double {
        val pop = when {
            clip.animIn?.id == TextAnimationCatalog.IN_ZOOM || clip.animOut?.id == TextAnimationCatalog.OUT_ZOOM -> TextAnimationCatalog.ZOOM_SCALE
            clip.animIn?.id == TextAnimationCatalog.IN_POP -> TextAnimationCatalog.POP_OVERSHOOT
            else -> 1f
        }
        val pulse = if (clip.animLoop?.id == TextAnimationCatalog.LOOP_PULSE) 1f + 2f * TextAnimationCatalog.PULSE_AMPLITUDE else 1f
        return (pop * pulse).toDouble()
    }

    // Typewriter and Erase clip the words but not the box.
    private fun revealsWords(clip: CaptionClip): Boolean =
        clip.animIn?.id == TextAnimationCatalog.IN_TYPEWRITER || clip.animOut?.id == TextAnimationCatalog.OUT_ERASE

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
        val splitsBox = entry.layout.box != null && revealsWords(clip)
        if (steps > entry.scaleSteps || steps * 2 < entry.scaleSteps || splitsBox != entry.splitsBox) {
            releasePictures(entry)
            val scale = steps.toDouble() / STEPS_PER_PIXEL
            entry.picture = CaptionPainter.paint(entry.layout, scale, part = if (splitsBox) CaptionPainter.Part.WITHOUT_BOX else CaptionPainter.Part.ALL)
            entry.box = if (splitsBox) CaptionPainter.paint(entry.layout, scale, part = CaptionPainter.Part.BOX_ONLY) else null
            entry.scaleSteps = steps
            entry.splitsBox = splitsBox
            entry.picture?.let { pictureBytes += it.bytes }
            entry.box?.let { pictureBytes += it.bytes }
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
        releasePictures(entry)
        entry.layout.close()
    }

    private fun releasePictures(entry: Entry) {
        entry.picture?.let { pictureBytes -= it.bytes; releasedBytes += it.bytes }
        entry.box?.let { pictureBytes -= it.bytes; releasedBytes += it.bytes }
        entry.picture = null
        entry.box = null
        entry.bentWords = null
        entry.bentCount = 0
    }

    private companion object {
        const val MAX_CAPTIONS = 16
        const val MAX_BYTES = 48L * 1024 * 1024
        const val LOOK_AHEAD_US = 1_000_000L
        const val STEPS_PER_PIXEL = 2.0
        const val MIN_SCALE = 0.5
        const val MAX_SCALE = 8.0
        const val ALPHA_STEPS = 255
    }
}
