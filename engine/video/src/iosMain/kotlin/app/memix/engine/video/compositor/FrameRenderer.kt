package app.memix.engine.video.compositor

import app.memix.core.model.project.CanvasCatalog
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.ItemLook
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Transform
import app.memix.core.model.project.stickerSizeAtScaleOne
import app.memix.engine.video.BLACK_ARGB
import app.memix.engine.video.CompositionPlan
import app.memix.engine.video.OverlayPlacement
import app.memix.engine.video.PlanBackground
import app.memix.engine.video.StickerClip
import app.memix.engine.video.VisualClip
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVAsynchronousVideoCompositionRequest
import platform.CoreImage.CIImage
import platform.CoreImage.CIVector
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferGetWidth
import platform.CoreVideo.CVPixelBufferRef

/**
 * Draws one frame of a composition into Core Image, the twin of Android's chain of Media3 effects: for each main clip the file's turn, the clip's crop, turns and
 * mirrors, Fit or Fill and the background behind it (colour, a blur of the clip, or the picture), then the overlays from the bottom layer up, the stickers, and
 * last the mark of a free export. Everything is a lazy Core Image graph, rendered once by the caller into the output buffer.
 *
 * Called on the render queue only ([CompositorQueue]): the photo and sticker caches have no lock. Reads the live edits ([live]) per frame.
 */
@OptIn(ExperimentalForeignApi::class)
internal class FrameRenderer(
    private val plan: CompositionPlan,
    private val frame: PixelSize,
    private val live: LiveFrameState?,
    /** The mark of a free export, drawn last; null in the preview and in a paid export. */
    private val mark: CIImage?,
) {
    private val photos = PhotoCache()
    private val stickers = StickerPictures(max(frame.widthPx, frame.heightPx))
    private val frameHeight = frame.heightPx.toDouble()
    private val canvasRect = PixelRect(0.0, 0.0, frame.widthPx.toDouble(), frame.heightPx.toDouble())
    private var sourceBytes = 0L

    /**
     * Set when the composition is let go (any thread). Requests of the swapped-out item still in the queue then draw black and decode nothing, so they can't fill
     * the caches again after [clear].
     */
    @kotlin.concurrent.Volatile
    var closed = false

    /** The picture of the frame at composition time [timeUs]; its extent covers the frame (the caller crops to it). */
    fun draw(request: AVAsynchronousVideoCompositionRequest, segment: FrameSegment, timeUs: Long): CIImage {
        var picture = black()
        if (closed) return picture
        photos.beginFrame()
        picture = drawMain(request, segment.main, timeUs)?.imageByCompositingOverImage(picture) ?: picture
        for (overlay in segment.overlays) picture = drawOverlay(request, overlay, timeUs)?.imageByCompositingOverImage(picture) ?: picture
        picture = drawStickers(timeUs, picture)
        return mark?.imageByCompositingOverImage(picture) ?: picture
    }

    /** The bytes of the source frames drawn since the last call: what the compositor holds through Core Image wrappers until Kotlin's collector runs. */
    fun takeSourceBytes(): Long = sourceBytes.also { sourceBytes = 0L }

    /** Decodes what the first frames of [segment] draw, so the first request doesn't wait for a photo. */
    fun prefetch(segment: FrameSegment) {
        if (closed) return
        photos.beginFrame()
        (segment.main as? MainFill.Still)?.let { stillPhoto(it.clip) }
        for (overlay in segment.overlays) if (overlay.trackId == null) overlay.clip.source.cachedCopyPath?.let { photos.photo(it, max(frame.widthPx, frame.heightPx)) }
        (plan.background as? PlanBackground.Image)?.source?.cachedCopyPath?.let { photos.cover(it, frame) }
    }

    fun clear() {
        photos.clear()
        stickers.clear()
    }

    private fun black(): CIImage = solidColour(BLACK_ARGB)

    // ---- main clip

    private fun drawMain(request: AVAsynchronousVideoCompositionRequest, main: MainFill, timeUs: Long): CIImage? = when (main) {
        MainFill.Empty -> null
        is MainFill.Video -> {
            val buffer = request.sourceFrameByTrackID(main.trackId)
            if (buffer == null) null else drawClip(main.clip, buffer.asImage(), pictureSizeOf(buffer), main.turn, timeUs - main.startUs, opaque = false)
        }
        is MainFill.Still -> drawStill(main.clip, timeUs - main.startUs)
    }

    private fun drawStill(clip: VisualClip, offsetUs: Long): CIImage? {
        val photo = stillPhoto(clip) ?: return null
        // A transparent photo is black behind its own rectangle, as on Android (where the bars are all that shows the background).
        return drawClip(clip, photo.image, PictureSize(photo.widthPx, photo.heightPx), Affine.IDENTITY, offsetUs, opaque = photo.hasAlpha)
    }

    private fun stillPhoto(clip: VisualClip): DecodedPhoto? {
        val path = clip.source.cachedCopyPath ?: return null
        val source = clip.source.pixelSize
        val needed = neededScale(source?.widthPx, source?.heightPx, clip)
        return photos.photo(path, photoDecodeLongSide(source?.widthPx, source?.heightPx, needed, max(frame.widthPx, frame.heightPx)))
    }

    // Canvas pixels per source pixel of the shown part, to decode a photo no bigger than it is drawn.
    private fun neededScale(widthPx: Int?, heightPx: Int?, clip: VisualClip): Double {
        if (widthPx == null || heightPx == null || widthPx <= 0 || heightPx <= 0) return 1.0
        val shaped = FrameGeometry.shape(widthPx.toDouble(), heightPx.toDouble(), clip.geometry)
        return FrameGeometry.place(shaped.width, shaped.height, frame, clip.fit, clip.pixelSize != null).scaleX.coerceAtLeast(MIN_DECODE_SCALE)
    }

    private fun drawClip(clip: VisualClip, source: CIImage, size: PictureSize, turn: Affine, offsetUs: Long, opaque: Boolean): CIImage {
        // The file's own turn first: the buffer is as the file stores it, the preferred transform says how to stand it up.
        val standing = turn.boundsOf(size.width.toDouble(), size.height.toDouble())
        val upright = turn then Affine.translate(-standing.left, -standing.top)
        val shaped = FrameGeometry.shape(standing.width, standing.height, clip.geometry)
        val sizeKnown = clip.pixelSize != null
        val placed = FrameGeometry.place(shaped.width, shaped.height, frame, clip.fit, sizeKnown)
        val toFrame = upright then shaped.map then placed.map
        val visible = placed.rect().intersect(canvasRect)
        val clipped = source.transformed(toFrame, size.height.toDouble()).imageByCroppingToRect(visible.toCi(frameHeight))
        val clipImage = if (opaque) clipped.imageByCompositingOverImage(black().imageByCroppingToRect(visible.toCi(frameHeight))) else clipped

        val framing = framingOf(clip, offsetUs)
        val framed = framing != null
        val moved = if (framing == null) clipImage else clipImage.imageByApplyingTransform(FrameGeometry.framing(frame, framing).flipped(frameHeight, frameHeight).toCg())
        val leavesBars = placed.width < frame.widthPx || placed.height < frame.heightPx
        val needsBackdrop = framed || (sizeKnown && leavesBars)
        if (!needsBackdrop) return moved
        return moved.imageByCompositingOverImage(backdrop(framed, source, size, upright, shaped))
    }

    // The framing the clip is drawn with: a finger's place while it moves the clip, else its own (keyframes or fixed); null at the standard place.
    // [offsetUs] is the time since the clip started: keyframes count from there.
    private fun framingOf(clip: VisualClip, offsetUs: Long): Transform? {
        val liveFraming = live?.framing
        if (liveFraming != null && liveFraming.itemId == clip.itemId) return liveFraming.framing
        return if (clip.isFramed) clip.framingAt(offsetUs) else null
    }

    /**
     * What shows around and behind the clip (spec P1-11): a colour; the picture; or, for Blur, the clip itself filled over the frame and blurred. A framed clip has
     * its background behind the whole frame instead, and a blur of the clip would slide with it, so Blur is black then (as on Android, P4-16). The transparency
     * pattern is only for a cut-out clip shown alone (P7-04a1b), black until then.
     */
    private fun backdrop(framed: Boolean, source: CIImage, size: PictureSize, upright: Affine, shaped: FrameGeometry.Shaped): CIImage =
        when (val background = plan.background) {
            is PlanBackground.Color -> solidColour(background.argb).imageByCroppingToRect(canvasRect.toCi(frameHeight))
            is PlanBackground.Image -> pictureBackdrop(background) ?: black()
            PlanBackground.Blur -> if (framed) black() else blurredFill(source, size, upright, shaped)
            PlanBackground.Checkerboard -> black()
        }

    private fun pictureBackdrop(background: PlanBackground.Image): CIImage? {
        val path = background.source.cachedCopyPath ?: return null
        val photo = photos.cover(path, frame) ?: return null
        val width = photo.widthPx.toDouble()
        val height = photo.heightPx.toDouble()
        val scale = max(frame.widthPx / width, frame.heightPx / height)
        val map = Affine.scale(scale, scale) then Affine.translate((frame.widthPx - width * scale) / 2, (frame.heightPx - height * scale) / 2)
        return photo.image.transformed(map, height).imageByCroppingToRect(canvasRect.toCi(frameHeight))
    }

    // The clip scaled to fill the frame and blurred at 3% of the short side. Done at a quarter of the size and scaled back up: the blur hides the difference, and it costs a sixteenth.
    private fun blurredFill(source: CIImage, size: PictureSize, upright: Affine, shaped: FrameGeometry.Shaped): CIImage {
        val filled = FrameGeometry.place(shaped.width, shaped.height, frame, FrameFit.FILL, true)
        val down = 1.0 / BLUR_DOWNSCALE
        val smallRect = PixelRect(0.0, 0.0, frame.widthPx * down, frame.heightPx * down)
        val toSmall = upright then shaped.map then filled.map then Affine.scale(down, down)
        val sigma = min(frame.widthPx, frame.heightPx) * CanvasCatalog.BLUR_SIGMA_OF_SHORT_SIDE * down
        val small = source.transformed(toSmall, size.height.toDouble(), targetHeight = smallRect.height)
            .imageByClampingToExtent()
            .imageByApplyingGaussianBlurWithSigma(sigma)
            .imageByCroppingToRect(smallRect.toCi(smallRect.height))
        return small.imageByApplyingTransform(Affine.scale(BLUR_DOWNSCALE, BLUR_DOWNSCALE).toCg())
            .imageByCroppingToRect(canvasRect.toCi(frameHeight))
    }

    // ---- overlays

    private fun drawOverlay(request: AVAsynchronousVideoCompositionRequest, draw: OverlayDraw, timeUs: Long): CIImage? {
        val clip = draw.clip
        if (live?.hiddenOverlayId == clip.itemId) return null
        val placement = overlayPlacementOf(draw, timeUs)
        if (placement.alpha <= 0f) return null
        val trackId = draw.trackId
        val source: CIImage
        val size: PictureSize
        if (trackId != null) {
            val buffer = request.sourceFrameByTrackID(trackId) ?: return null
            source = buffer.asImage()
            size = pictureSizeOf(buffer)
        } else {
            val path = clip.source.cachedCopyPath ?: return null
            val photo = photos.photo(path, max(frame.widthPx, frame.heightPx)) ?: return null
            source = photo.image
            size = PictureSize(photo.widthPx, photo.heightPx)
        }
        val standing = draw.turn.boundsOf(size.width.toDouble(), size.height.toDouble())
        val upright = draw.turn then Affine.translate(-standing.left, -standing.top)
        val shaped = FrameGeometry.shape(standing.width, standing.height, clip.geometry)
        // Cropped in the picture's own space, before it is moved, so the turn and scale don't cut at an angle.
        val shapedImage = source.transformed(upright then shaped.map, size.height.toDouble(), targetHeight = shaped.height)
            .imageByCroppingToRect(PixelRect(0.0, 0.0, shaped.width, shaped.height).toCi(shaped.height))
        val drawn = shapedImage.imageByApplyingTransform(FrameGeometry.overlay(placement, shaped.width, shaped.height, frame).flipped(shaped.height, frameHeight).toCg())
        return withOpacity(drawn, placement.alpha)
    }

    private fun overlayPlacementOf(draw: OverlayDraw, timeUs: Long): OverlayPlacement {
        val clip = draw.clip
        var placement = if (clip.keyframes.isEmpty()) draw.placement else draw.placement.withLook(clip.lookAt(timeUs - draw.startUs))
        val liveOpacity = live?.opacity
        if (liveOpacity != null && liveOpacity.itemId == clip.itemId) placement = placement.copy(alpha = liveOpacity.opacity)
        return placement
    }

    // ---- stickers

    private fun drawStickers(timeUs: Long, below: CIImage): CIImage {
        if (plan.stickers.isEmpty()) return below
        stickers.trim(plan.stickers, timeUs)
        var picture = below
        val canvas = PixelSize(plan.canvasWidthPx, plan.canvasHeightPx)
        val toFrame = frame.widthPx.toDouble() / plan.canvasWidthPx
        for (sticker in plan.stickers) {
            if (!sticker.isShownAt(timeUs)) continue
            picture = drawSticker(sticker, timeUs, canvas, toFrame)?.imageByCompositingOverImage(picture) ?: picture
        }
        return picture
    }

    private fun drawSticker(sticker: StickerClip, timeUs: Long, canvas: PixelSize, toFrame: Double): CIImage? {
        val look: ItemLook = live?.opacity?.takeIf { it.itemId == sticker.itemId }?.let { sticker.lookAt(timeUs).copy(opacity = it.opacity) } ?: sticker.lookAt(timeUs)
        if (look.opacity <= 0f) return null
        val picture = stickers.pictureFor(sticker, timeUs) ?: return null
        val stickerFrame = picture.frame(picture.indexAt(timeUs, sticker.startUs, sticker.trimInUs)) ?: return null
        val box = stickerSizeAtScaleOne(sticker.source.pixelSize, canvas)
        val map = FrameGeometry.sticker(
            stickerFrame.widthPx.toDouble(), stickerFrame.heightPx.toDouble(), box.width * toFrame, box.height * toFrame,
            look.centerX, look.centerY, look.scale, look.rotationDegrees, frame,
        )
        return withOpacity(stickerFrame.image.transformed(map, stickerFrame.heightPx.toDouble()), look.opacity)
    }

    // ---- helpers

    // [toFrame] (top-left to top-left) applied to a Core Image picture [sourceHeight] tall, into a frame [targetHeight] tall.
    private fun CIImage.transformed(toFrame: Affine, sourceHeight: Double, targetHeight: Double = frameHeight): CIImage {
        val scale = min(abs(toFrame.a) + abs(toFrame.b), abs(toFrame.c) + abs(toFrame.d))
        return imageByApplyingTransform(toFrame.flipped(sourceHeight, targetHeight).toCg(), scale < DOWNSAMPLE_BELOW_SCALE)
    }

    private fun withOpacity(image: CIImage, opacity: Float): CIImage {
        if (opacity >= 1f) return image
        val alpha = CIVector.vectorWithX(0.0, 0.0, 0.0, opacity.toDouble())
        return image.imageByApplyingFilter("CIColorMatrix", mapOf<Any?, Any?>("inputAVector" to alpha))
    }

    private fun pictureSizeOf(buffer: CVPixelBufferRef): PictureSize {
        val width = CVPixelBufferGetWidth(buffer).toInt()
        val height = CVPixelBufferGetHeight(buffer).toInt()
        sourceBytes += width.toLong() * height * BYTES_PER_PIXEL
        return PictureSize(width, height)
    }

    class PictureSize(val width: Int, val height: Int)

    private companion object {
        const val BLUR_DOWNSCALE = 4.0
        const val DOWNSAMPLE_BELOW_SCALE = 0.6
        const val MIN_DECODE_SCALE = 0.05
        const val BYTES_PER_PIXEL = 4L
    }
}
