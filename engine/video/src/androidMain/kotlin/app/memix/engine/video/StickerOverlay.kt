package app.memix.engine.video

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import app.memix.core.model.project.ItemLook
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.stickerSizeAtScaleOne
import app.memix.engine.animation.StickerPicture
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * The stickers of a composition (P4-12a), drawn into one frame-sized overlay on the composited video, under the captions: a composition-level effect like
 * [CaptionOverlay], so it sees composition time and a sticker spans clip cuts. The picture shown is a pure function of the presentation time
 * ([StickerPicture.indexAt]: the item's start, its loop phase and the frame delays of the file), so a seek, a paused frame and the export show the same frame. The overlay is
 * redrawn only when the set of stickers shown, the frame of an animation or where a sticker is drawn changes; a still sticker costs nothing per frame.
 *
 * Memory is bounded by what is near the playhead: a sticker's picture is opened on a background thread about [OPEN_LEAD_US] before it shows (so the GL thread doesn't wait
 * for a decode, except on the first frame after [release], which Media3 also calls at clip cuts) and closed [CLOSE_MARGIN_US] after its time is over, so the project's own limit of four moving stickers at once is also, give or take that margin, the limit
 * of decoders held. A picture that isn't ready on its first frame is skipped for that frame and [onReady] asks for a redraw; with [waitsForPictures] (the export) the
 * frame waits for it instead, so no exported frame lacks a sticker. A file that can't be opened or decoded is skipped for good: a bad sticker never stops the preview
 * or the export.
 *
 * The preview hides the sticker being edited ([visibility], shared with the captions: item ids are unique), which the editor's stand-in draws instead.
 */
@OptIn(UnstableApi::class)
internal class StickerOverlay(
    stickers: List<StickerClip>,
    private val fileOf: (StickerClip) -> File?,
    private val canvasWidthPx: Int,
    private val canvasHeightPx: Int,
    private val visibility: CaptionVisibility = CaptionVisibility(),
    private val waitsForPictures: Boolean = false,
    /** Called from the opening thread when a picture became ready, so a paused preview can draw it (the main thread may be asked to redraw). */
    private val onReady: () -> Unit = {},
) : CanvasOverlay(/* useInputFrameSize= */ true) {
    /**
     * The stickers drawn, in lane order. The preview swaps the list when a sticker is edited (a move, a trim, an opacity), so such an edit needs no new composition: the list is
     * read at each frame. Set on the main thread, read on the GL thread.
     */
    @Volatile
    var stickers: List<StickerClip> = stickers

    /** The sticker the Opacity slider is moving, with the opacity it is drawn at meanwhile (like [OverlayVisibility.liveOpacity]); null when none. Set on the main thread, read on the GL thread. */
    @Volatile
    var liveOpacity: LiveOpacity? = null

    private val canvasSize = PixelSize(canvasWidthPx, canvasHeightPx)

    // One thread opens the pictures, one at a time; a daemon, so it never holds the process. Made when first needed, and again after release().
    private var opener: ExecutorService? = null

    // Set by release(): the next frame waits for its pictures, so a sticker doesn't blink out at a clip cut.
    private var reopening = false

    // The list the slots below belong to, one slot for each of its stickers.
    private var bound: List<StickerClip> = emptyList()
    private var slots: Array<Slot> = emptyArray()

    // What the last picture showed: each sticker drawn, with the frame and the look it was drawn with.
    private var drawn: List<Drawn> = emptyList()
    // A new canvas is blank: Media3 hands one over after releasing the overlay between clips, and when the frame size changes.
    private var drawnOn: Canvas? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()

    /** One sticker's picture: opened on the opener thread, used and closed on the GL thread. */
    private class Slot {
        @Volatile
        var picture: StickerPicture? = null

        @Volatile
        var failed = false

        @Volatile
        var opening: Future<*>? = null

        // Set when the slot was let go while its picture was still being opened: the opener closes the picture instead of keeping it.
        @Volatile
        var cancelled = false
    }

    // core-ktx's withScale isn't a declared dependency of this module; save and restore do the same.
    @SuppressLint("UseKtx")
    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val now = shownAt(presentationTimeUs)
        reopening = false
        if (canvas === drawnOn && now == drawn) return
        drawn = now
        drawnOn = canvas
        canvas.drawColor(0, PorterDuff.Mode.CLEAR)
        canvas.save()
        // The frame may be smaller than the canvas (a lower export resolution): the layout stays, only the scale changes.
        canvas.scale(canvas.width / canvasWidthPx.toFloat(), canvas.height / canvasHeightPx.toFloat())
        for (sticker in now) drawSticker(canvas, sticker)
        canvas.restore()
    }

    private fun drawSticker(canvas: Canvas, drawn: Drawn) {
        val clip = bound[drawn.index]
        val slot = slots[drawn.index]
        val picture = slot.picture ?: return
        val bitmap = try {
            picture.frame(drawn.frame)
        } catch (e: RuntimeException) {
            return giveUp(drawn.index)
        } catch (e: OutOfMemoryError) {
            return giveUp(drawn.index)
        } ?: return
        val size = stickerSizeAtScaleOne(clip.source.pixelSize, canvasSize)
        val look = drawn.look
        paint.alpha = (look.opacity.coerceIn(0f, 1f) * OPAQUE).toInt()
        box.set(-size.width / 2, -size.height / 2, size.width / 2, size.height / 2)
        canvas.save()
        canvas.translate(look.centerX * canvasWidthPx, look.centerY * canvasHeightPx)
        canvas.rotate(look.rotationDegrees)
        canvas.scale(look.scale, look.scale)
        canvas.drawBitmap(bitmap, null, box, paint)
        canvas.restore()
    }

    // A picture that failed while decoding: closed and never tried again, so the sticker is not drawn.
    private fun giveUp(index: Int) {
        slots[index].failed = true
        closeSlot(index)
    }

    // The stickers shown at [timeUs] with the frame and look each is drawn with, in lane order. Starts opening the pictures about to show and lets go of those long past.
    private fun shownAt(timeUs: Long): List<Drawn> {
        bind(stickers)
        val hidden = visibility.hiddenItemId
        var shown: ArrayList<Drawn>? = null
        for (index in bound.indices) {
            val clip = bound[index]
            when {
                timeUs >= clip.startUs - OPEN_LEAD_US && timeUs < clip.endUs + CLOSE_MARGIN_US -> requestOpen(index)
                timeUs < clip.startUs - OPEN_LEAD_US - CLOSE_MARGIN_US || timeUs >= clip.endUs + CLOSE_MARGIN_US -> closeSlot(index)
            }
            // Hidden for the editor's stand-in: the picture stays open, because it shows again on release.
            if (!clip.isShownAt(timeUs) || clip.itemId == hidden) continue
            val slot = slots[index]
            if (waitsForPictures || reopening) awaitOpening(slot)
            val picture = slot.picture ?: continue
            val frame = clip.frameAt(timeUs) { picture.indexAt(timeUs, clip.startUs, clip.trimInUs) }
            val look = clip.lookAt(timeUs)
            val live = liveOpacity?.takeIf { it.itemId == clip.itemId }
            (shown ?: ArrayList<Drawn>().also { shown = it }) += Drawn(index, clip.itemId, clip.source.cachedCopyPath, frame, if (live == null) look else look.copy(opacity = live.opacity))
        }
        return shown ?: emptyList()
    }

    private fun awaitOpening(slot: Slot) {
        try {
            slot.opening?.get()
        } catch (e: ExecutionException) {
            slot.failed = true
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    // Moves the slots onto a new list: a sticker that is still in it, with the same file, keeps its slot.
    private fun bind(list: List<StickerClip>) {
        if (list === bound) return
        val kept = BooleanArray(bound.size)
        val next = Array(list.size) { index ->
            val old = bound.indices.firstOrNull { !kept[it] && bound[it].itemId == list[index].itemId && bound[it].source.cachedCopyPath == list[index].source.cachedCopyPath }
            if (old == null) Slot() else slots[old].also { kept[old] = true }
        }
        for (old in bound.indices) if (!kept[old]) release(slots[old])
        bound = list
        slots = next
    }

    private fun requestOpen(index: Int) {
        val slot = slots[index]
        if (slot.picture != null || slot.failed || slot.opening != null) return
        val clip = bound[index]
        val file = fileOf(clip)
        val executor = opener ?: Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "MemixStickerOpen").apply { isDaemon = true } }
            .also { opener = it }
        slot.opening = executor.submit {
            val opened = try {
                file?.let { StickerPicture.open(it, maxStillLongSidePx = maxOf(canvasWidthPx, canvasHeightPx)) }
            } catch (e: RuntimeException) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
            synchronized(slot) {
                when {
                    opened == null -> slot.failed = true
                    slot.cancelled -> opened.close()
                    else -> slot.picture = opened
                }
            }
            onReady()
        }
    }

    private fun closeSlot(index: Int) {
        val slot = slots[index]
        if (slot.picture == null && slot.opening == null) return
        release(slot)
        // The slot is replaced, so a later open starts clean even if the old one is still finishing.
        slots[index] = Slot().also { it.failed = slot.failed }
    }

    private fun release(slot: Slot) {
        synchronized(slot) {
            slot.cancelled = true
            slot.picture?.close()
            slot.picture = null
        }
    }

    // Media3 calls this between the clips of a video as well as at the end, and goes on drawing with the same overlay:
    // everything held is let go here and opened again when a frame asks for it.
    override fun release() {
        for (index in slots.indices) closeSlot(index)
        opener?.shutdown()
        opener = null
        reopening = true
        super.release()
    }

    // One sticker as it was drawn: which one (by place in the bound list, id and file), at which frame and with which look.
    private data class Drawn(val index: Int, val itemId: String, val path: String?, val frame: Int, val look: ItemLook)

    private companion object {
        const val OPAQUE = 255

        /** A picture starts opening this long before its sticker shows. */
        const val OPEN_LEAD_US = 500_000L

        /** A picture is let go this long after its sticker's time is over (or before it is within reach), so a scrub back and forth over an edge doesn't reopen it each time. */
        const val CLOSE_MARGIN_US = 1_000_000L
    }
}
