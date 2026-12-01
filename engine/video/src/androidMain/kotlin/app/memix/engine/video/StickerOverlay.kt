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
import app.memix.engine.video.sticker.StickerPicture
import java.io.File

/**
 * The stickers of a composition (P4-12a), drawn into one frame-sized overlay on the composited video, under the captions: a composition-level effect like
 * [CaptionOverlay], so it sees composition time and a sticker spans clip cuts. The picture shown is a pure function of the presentation time
 * ([StickerPicture.frameAt]: the item's start, its loop phase and the frame delays of the file), so a seek, a paused frame and the export show the same frame. The overlay is
 * redrawn only when the set of stickers shown, the frame of an animation or where a sticker is drawn changes; a still sticker costs nothing per frame.
 *
 * Memory is bounded by what is on screen: a sticker's picture is opened when it first shows and closed once its time is over, so the project's own limit of four moving
 * stickers at once is also the limit of decoders held. A file that can't be opened is skipped for good (it is drawn like a missing clip: not at all).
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

    // The list the pictures below belong to, one slot for each of its stickers.
    private var bound: List<StickerClip> = emptyList()
    private var pictures = arrayOfNulls<StickerPicture>(0)
    private var failed = BooleanArray(0)

    // What the last picture showed: each sticker drawn, with the frame and the look it was drawn with.
    private var drawn: List<Drawn> = emptyList()
    private var hasDrawn = false
    private var drawnWidth = 0
    private var drawnHeight = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()

    // core-ktx's withScale isn't a declared dependency of this module; save and restore do the same.
    @SuppressLint("UseKtx")
    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val now = shownAt(presentationTimeUs)
        if (hasDrawn && now == drawn && canvas.width == drawnWidth && canvas.height == drawnHeight) return
        drawn = now
        hasDrawn = true
        drawnWidth = canvas.width
        drawnHeight = canvas.height
        canvas.drawColor(0, PorterDuff.Mode.CLEAR)
        canvas.save()
        // The frame may be smaller than the canvas (a lower export resolution): the layout stays, only the scale changes.
        canvas.scale(canvas.width / canvasWidthPx.toFloat(), canvas.height / canvasHeightPx.toFloat())
        for (sticker in now) drawSticker(canvas, sticker, presentationTimeUs)
        canvas.restore()
    }

    private fun drawSticker(canvas: Canvas, drawn: Drawn, presentationTimeUs: Long) {
        val clip = bound[drawn.index]
        val picture = pictures[drawn.index] ?: return
        val bitmap = picture.frameAt(presentationTimeUs, clip.startUs, clip.trimInUs) ?: return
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

    // The stickers shown at [timeUs] with the frame and look each is drawn with, in lane order. Opens the pictures that start to show and closes those whose time is over.
    private fun shownAt(timeUs: Long): List<Drawn> {
        bind(stickers)
        val hidden = visibility.hiddenItemId
        var shown: ArrayList<Drawn>? = null
        for (index in bound.indices) {
            val clip = bound[index]
            if (!clip.isShownAt(timeUs)) {
                close(index)
                continue
            }
            // Hidden for the editor's stand-in: the picture stays open, because it shows again on release.
            if (clip.itemId == hidden || !open(index)) continue
            val picture = pictures[index] ?: continue
            val frame = picture.indexAt(timeUs, clip.startUs, clip.trimInUs)
            val look = clip.lookAt(timeUs)
            val live = liveOpacity?.takeIf { it.itemId == clip.itemId }
            (shown ?: ArrayList<Drawn>().also { shown = it }) += Drawn(index, clip.itemId, clip.source.cachedCopyPath, frame, if (live == null) look else look.copy(opacity = live.opacity))
        }
        return shown ?: emptyList()
    }

    // Moves the open pictures onto a new list: a sticker that is still in it, with the same file, keeps its picture.
    private fun bind(list: List<StickerClip>) {
        if (list === bound) return
        val newPictures = arrayOfNulls<StickerPicture>(list.size)
        val newFailed = BooleanArray(list.size)
        val kept = BooleanArray(bound.size)
        for (index in list.indices) {
            val old = bound.indexOfFirst { it.itemId == list[index].itemId && it.source.cachedCopyPath == list[index].source.cachedCopyPath }
            if (old >= 0 && !kept[old]) {
                kept[old] = true
                newPictures[index] = pictures[old]
                newFailed[index] = failed[old]
            }
        }
        pictures.forEachIndexed { index, picture -> if (index < kept.size && !kept[index]) picture?.close() }
        bound = list
        pictures = newPictures
        failed = newFailed
    }

    private fun open(index: Int): Boolean {
        if (pictures[index] != null) return true
        if (failed[index]) return false
        val file = fileOf(bound[index])
        val picture = file?.let { StickerPicture.open(it, maxStillLongSidePx = maxOf(canvasWidthPx, canvasHeightPx)) }
        if (picture == null) failed[index] = true else pictures[index] = picture
        return picture != null
    }

    private fun close(index: Int) {
        pictures[index]?.close()
        pictures[index] = null
    }

    override fun release() {
        for (index in pictures.indices) close(index)
        super.release()
    }

    // One sticker as it was drawn: which one (by place in the bound list, id and file), at which frame and with which look.
    private data class Drawn(val index: Int, val itemId: String, val path: String?, val frame: Int, val look: ItemLook)

    private companion object {
        const val OPAQUE = 255
    }
}
