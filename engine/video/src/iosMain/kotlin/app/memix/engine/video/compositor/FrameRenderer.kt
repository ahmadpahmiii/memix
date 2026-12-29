package app.memix.engine.video.compositor

import app.memix.core.domain.Logger
import app.memix.core.model.project.CanvasCatalog
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.ClipBlend
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.ItemLook
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Retime
import app.memix.core.model.project.SteadyMoves
import app.memix.core.model.project.Transform
import app.memix.core.model.project.hasSameShape
import app.memix.core.model.project.stickerSizeAtScaleOne
import app.memix.engine.video.BLACK_ARGB
import app.memix.engine.video.ClipCensors
import app.memix.engine.video.ClipCutOut
import app.memix.engine.video.ClipByPicture
import app.memix.engine.video.CompositionPlan
import app.memix.engine.video.EyePatches
import app.memix.engine.video.OverlayClip
import app.memix.engine.video.OverlayPlacement
import app.memix.engine.video.PlanBackground
import app.memix.engine.video.StickerClip
import app.memix.engine.video.VisualClip
import app.memix.engine.video.TransitionWindow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGAffineTransformMakeTranslation
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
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
    assets: CompositorAssets,
    logger: Logger?,
) {
    private val photos = PhotoCache()
    private val stickers = StickerPictures(max(frame.widthPx, frame.heightPx))
    private val once = OnceLog(logger)
    private val keys = KeyStage(once)
    private val masks = MaskStage(once)
    private val looks = LookStage(assets.luts, once)
    private val eyeContact = EyeContactStage(once)
    private val censors = CensorStage(once)
    private val cutOuts = CutOutStage(assets.cutOuts, live, once)
    private val cutOutClips: List<ClipCutOut> = plan.mainVideo.filterIsInstance<VisualClip>().mapNotNull { it.cutOut } +
        plan.overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().mapNotNull { it.cutOut }
    private val effects = EffectStage(frame, once)
    private val transitions = TransitionStage(frame, once)
    private val captions = CaptionStage(assets.typefaces, live, PixelSize(plan.canvasWidthPx, plan.canvasHeightPx), frame)
    private val frameHeight = frame.heightPx.toDouble()
    // The transparency pattern of a cut-out clip shown alone, made once, the first time a frame needs it.
    private val checkerboard: CIImage? by lazy { CheckerboardPicture.of(frame) }
    private val canvasRect = PixelRect(0.0, 0.0, frame.widthPx.toDouble(), frame.heightPx.toDouble())
    private val frameRect: CValue<CGRect> = CGRectMake(0.0, 0.0, frame.widthPx.toDouble(), frame.heightPx.toDouble())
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
        picture = drawMainThroughTransition(request, segment, timeUs)?.imageByCompositingOverImage(picture) ?: picture
        for (overlay in segment.overlays) picture = drawOverlay(request, overlay, timeUs)?.let { mixed(it, picture, overlay.clip.blend) } ?: picture
        picture = drawStickers(timeUs, picture)
        picture = captions.draw(plan.captions, timeUs, picture)
        // Over the whole composed frame, captions and stickers included, under the mark (Android's effects pass).
        picture = effects.apply(picture, live?.effectSpans ?: plan.effects, timeUs)
        return mark?.imageByCompositingOverImage(picture) ?: picture
    }

    /**
     * What the clips with a removed background in [segment] read from the cut-out cache at composition time [timeUs]; empty for the usual frame. Asked on AVFoundation's thread
     * before the frame is queued, so the masks can be in memory when the render queue draws it (it never waits for a disk).
     */
    fun cutOutNeeds(segment: FrameSegment, timeUs: Long): List<CutOutNeed> {
        if (cutOutClips.isEmpty()) return emptyList()
        val needs = ArrayList<CutOutNeed>(CUT_OUT_NEEDS_CAPACITY)
        for (fill in listOf(segment.main, segment.partner)) {
            val clip = fill.drawnClip ?: continue
            val cut = clip.cutOut ?: continue
            needs += cutOuts.needOf(cut, clip.retime, timeUs - startOf(fill))
        }
        for (overlay in segment.overlays) overlay.clip.cutOut?.let { needs += cutOuts.needOf(it, overlay.clip.retime, timeUs - overlay.startUs) }
        return needs
    }

    /** The clips of this composition that have a removed background, for the source to let their masks go when the composition closes. */
    fun cutOutClips(): List<ClipCutOut> = cutOutClips

    private fun startOf(fill: MainFill): Long = when (fill) {
        MainFill.Empty -> 0L
        is MainFill.Video -> fill.startUs
        is MainFill.Still -> fill.startUs
    }

    /** The bytes of the source frames drawn since the last call: what the compositor holds through Core Image wrappers until Kotlin's collector runs. */
    fun takeSourceBytes(): Long = (sourceBytes + captions.takeReleasedBytes()).also { sourceBytes = 0L }

    /** Decodes what the first frames of [segment] draw, so the first request doesn't wait for a photo. */
    fun prefetch(segment: FrameSegment) {
        if (closed) return
        photos.beginFrame()
        (segment.main as? MainFill.Still)?.let { stillPhoto(it.clip) }
        (segment.partner as? MainFill.Still)?.let { stillPhoto(it.clip) }
        for (overlay in segment.overlays) if (overlay.trackId == null) overlay.clip.source.cachedCopyPath?.let { photos.photo(it, max(frame.widthPx, frame.heightPx)) }
        (plan.background as? PlanBackground.Image)?.source?.cachedCopyPath?.let { photos.cover(it, frame) }
    }

    /** Makes the first captions (as many as the cache holds) and Deep-fry's grain: called on the building thread, not the render queue. */
    fun prepareCaptions() {
        captions.prepareFirst(plan.captions)
        effects.prepare(plan.effects)
    }

    fun clear() {
        photos.clear()
        stickers.clear()
        captions.clear()
        looks.clear()
        cutOuts.clear()
        effects.clear()
    }

    private fun black(): CIImage = solidColour(BLACK_ARGB)

    // Black over exactly the frame, made once: what a transition's missing side and a clip's bars are read over.
    private val blackFrame: CIImage = solidColour(BLACK_ARGB).imageByCroppingToRect(frameRect)

    // ---- main clip

    /**
     * The main picture, or inside a transition's window the transition of the main and the partner picture (P4-08): Android draws the two layers with the same
     * shader and blends them, here the stage makes the blend of the two opaque frame-sized pictures in one pass. The window is the main clip's own (the plan's
     * `transitions`, in composition time): the first one that holds [timeUs], as `TransitionProgram.windowAt` does.
     */
    private fun drawMainThroughTransition(request: AVAsynchronousVideoCompositionRequest, segment: FrameSegment, timeUs: Long): CIImage? {
        val main = drawMain(request, segment.main, timeUs)
        val window = windowAt(segment.main.drawnClip, timeUs) ?: return main
        val partner = drawMain(request, segment.partner, timeUs, fixedFraming = true)
        return transitions.apply(window, timeUs, opaqueFrame(main), partner?.let(::opaqueFrame))
    }

    // An indexed loop: no iterator is made per frame.
    private fun windowAt(clip: VisualClip?, timeUs: Long): TransitionWindow? {
        val windows = clip?.transitions ?: return null
        for (i in windows.indices) if (timeUs in windows[i]) return windows[i]
        return null
    }

    // The picture over black, cut to the frame: what a transition reads (Android's layers are the frame the clip's chain made, black where it has nothing).
    private fun opaqueFrame(picture: CIImage?): CIImage = (picture?.imageByCompositingOverImage(blackFrame) ?: blackFrame).imageByCroppingToRect(frameRect)

    // [fixedFraming]: a transition partner carries one fixed framing (its clip's look at the cut), never the live place of the clip it stands in for (Android's partner).
    private fun drawMain(request: AVAsynchronousVideoCompositionRequest, main: MainFill, timeUs: Long, fixedFraming: Boolean = false): CIImage? = when (main) {
        MainFill.Empty -> null
        is MainFill.Video -> {
            val buffer = request.sourceFrameByTrackID(main.trackId)
            if (buffer == null) null else drawClip(main.clip, buffer.asImage(), pictureSizeOf(buffer), main.turn, timeUs - main.startUs, opaque = false, fixedFraming = fixedFraming)
        }
        is MainFill.Still -> drawStill(main.clip, timeUs - main.startUs, fixedFraming)
    }

    private fun drawStill(clip: VisualClip, offsetUs: Long, fixedFraming: Boolean = false): CIImage? {
        val photo = stillPhoto(clip) ?: return null
        // A transparent photo is black behind its own rectangle, as on Android (where the bars are all that shows the background).
        return drawClip(clip, photo.image, PictureSize(photo.widthPx, photo.heightPx), Affine.IDENTITY, offsetUs, opaque = photo.hasAlpha, fixedFraming = fixedFraming)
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

    private fun drawClip(clip: VisualClip, file: CIImage, fileSize: PictureSize, fileTurn: Affine, offsetUs: Long, opaque: Boolean, fixedFraming: Boolean = false): CIImage {
        // Everything below reads the picture with its eyes turned and its censors on, the blurred background too.
        val (source, size, turn) = touched(FilePicture(file, fileSize, fileTurn), clip.eyes, clip.censors, clip.retime, offsetUs)
        // The file's own turn first: the buffer is as the file stores it, the preferred transform says how to stand it up.
        val standing = turn.boundsOf(size.width.toDouble(), size.height.toDouble())
        val upright = turn then Affine.translate(-standing.left, -standing.top)
        val shaped = shapedSteady(standing, clip.geometry, clip.steady, clip.retime, offsetUs)
        val sizeKnown = clip.pixelSize != null
        val placed = FrameGeometry.place(shaped.width, shaped.height, frame, clip.fit, sizeKnown)
        val toFrame = upright then shaped.map then placed.map
        val visible = placed.rect().intersect(canvasRect)
        val key = keyOf(clip.itemId, clip.chromaKey)
        val look = lookOf(clip.itemId, clip.look)
        val cutOut = clip.cutOut
        val hasHoles = cutOut?.leavesHoles == true
        val onOwnPicture = key != null || !look.isNeutral || cutOut != null
        // A clip with a cut, a key or a look is worked on its own picture, after the crop and turns and before Fit or Fill (Android's order); one without goes
        // from the file's picture to the frame in one step.
        // An export (no live edits) enlarges a small clip sharply (L-18), as Android does; one that moves, or has a cut, a key or a mask, keeps the plain stretch.
        val enlarges = live == null && min(placed.scaleX, placed.scaleY) >= ENLARGING_FROM && key == null && !hasHoles && clip.mask == null && !clip.isFramed
        val placedPicture = if (onOwnPicture || enlarges) {
            val own = ownPicture(clip, source, size, upright, standing, shaped, key, look, offsetUs)
            if (enlarges) own.enlargedInto(placed) else own.transformed(placed.map, shaped.height)
        } else {
            source.transformed(toFrame, size.height.toDouble())
        }
        val clipped = placedPicture.imageByCroppingToRect(visible.toCi(frameHeight))
        val masked = clip.mask?.let { masks.apply(clipped, liveMaskOf(clip.itemId, it), frame.widthPx.toDouble(), frameHeight, maskBoxOf(clip, placed), maskBoxHeightOf(clip, placed)) } ?: clipped
        val clipImage = if (opaque) masked.imageByCompositingOverImage(black().imageByCroppingToRect(visible.toCi(frameHeight))) else masked

        val framing = framingOf(clip, offsetUs, fixedFraming)
        val framed = framing != null
        val leavesBars = placed.width < frame.widthPx || placed.height < frame.heightPx
        // An animated clip over its own blur: the two are drawn first, then moved as one picture over black (L-43).
        val whole = if (framed && clip.movesWhole && sizeKnown && leavesBars) clipImage.imageByCompositingOverImage(backdrop(false, source, size, upright, shaped)) else clipImage
        val placedImage = if (framing == null) whole else whole.imageByApplyingTransform(FrameGeometry.framing(frame, framing).flipped(frameHeight, frameHeight).toCg())
        // A finger that holds the clip sees it solid.
        val moved = if (clip.motion == null || (!fixedFraming && live?.framing?.itemId == clip.itemId)) placedImage else withOpacity(placedImage, clip.fadeAt(offsetUs))
        // A clip with a hole in it (framed, keyed, masked or cut out) has its background behind the whole frame, not as bars (Android's `layeredEffects`).
        val layered = framed || key != null || clip.mask != null || hasHoles
        if (!layered && !(sizeKnown && leavesBars)) return moved
        return moved.imageByCompositingOverImage(backdrop(layered, source, size, upright, shaped))
    }

    // The file's picture with its eyes turned to the camera (L-68) and then what is hidden in it covered (L-46): stood upright first, because both are measured on the upright picture. As it is
    // without either.
    private fun touched(picture: FilePicture, eyes: ClipByPicture?, censors: ClipCensors?, retime: Retime, offsetUs: Long): FilePicture {
        if (eyes == null && censors == null) return picture
        val standing = picture.turn.boundsOf(picture.size.width.toDouble(), picture.size.height.toDouble())
        val upright = picture.turn then Affine.translate(-standing.left, -standing.top)
        val size = PictureSize(standing.width.roundToInt(), standing.height.roundToInt())
        val image = picture.image.transformed(upright, picture.size.height.toDouble(), targetHeight = standing.height)
            .imageByCroppingToRect(CGRectMake(0.0, 0.0, standing.width, standing.height))
        val looking = if (eyes == null) image else eyeContact.apply(image, EyePatches(eyes, retime), offsetUs, size.width, size.height)
        val covered = if (censors == null) looking else this.censors.apply(looking, censors, retime, offsetUs, size.width, size.height)
        return FilePicture(covered, size, Affine.IDENTITY)
    }

    // The turns, mirrors and crop, with the camera's shake taken out before them (L-58): both are maps, so the picture is still sampled once.
    private fun shapedSteady(standing: Affine.Bounds, geometry: ClipGeometry, steady: ClipByPicture?, retime: Retime, offsetUs: Long): FrameGeometry.Shaped {
        val shaped = FrameGeometry.shape(standing.width, standing.height, geometry)
        if (steady == null) return shaped
        val numbers = FloatArray(SteadyMoves.SIZE).also { steady.at(retime, offsetUs, it) }
        return FrameGeometry.steadied(shaped, standing.width, standing.height, numbers)
    }

    // The clip's own picture, [shaped] big after the crop and turns, with the cut, the key and the look on it; starts at (0, 0), as the kernels expect.
    private fun ownPicture(
        clip: VisualClip, source: CIImage, size: PictureSize, upright: Affine, standing: Affine.Bounds, shaped: FrameGeometry.Shaped, key: ChromaKey?, look: ClipLook, offsetUs: Long,
    ): CIImage {
        var own = shapedWithCut(source, size, upright, standing, shaped, clip.cutOut, clip.retime, offsetUs)
        if (key != null) own = keys.apply(own, key)
        if (!look.isNeutral) own = looks.apply(own, look, shaped.width.roundToInt(), shaped.height.roundToInt())
        return own
    }

    /**
     * The file's picture stood upright, then cut, then shaped (crop, turns, mirrors), cropped to the shaped size and starting at (0, 0). The cut goes between the two because the
     * cached masks and the brush strokes are upright (Vision and the reader apply the file's turn); a cut on the file's own sideways picture would be rotated and stretched. A clip
     * with no cut goes in one combined step, as before.
     */
    private fun shapedWithCut(
        source: CIImage, size: PictureSize, upright: Affine, standing: Affine.Bounds, shaped: FrameGeometry.Shaped, cutOut: ClipCutOut?, retime: Retime, offsetUs: Long,
    ): CIImage {
        val shapedRect = PixelRect(0.0, 0.0, shaped.width, shaped.height).toCi(shaped.height)
        if (cutOut == null) return source.transformed(upright then shaped.map, size.height.toDouble(), targetHeight = shaped.height).imageByCroppingToRect(shapedRect)
        val turned = source.transformed(upright, size.height.toDouble(), targetHeight = standing.height)
            .imageByCroppingToRect(PixelRect(0.0, 0.0, standing.width, standing.height).toCi(standing.height))
        val cut = cutOuts.apply(turned, cutOut, retime, offsetUs, standing.width, standing.height)
        return cut.transformed(shaped.map, standing.height, targetHeight = shaped.height).imageByCroppingToRect(shapedRect)
    }

    // The box a main clip's mask is measured in: the picture fitted inside the frame, or the whole frame with Fill, a picture of the frame's shape or an unknown size.
    private fun maskBoxOf(clip: VisualClip, placed: FrameGeometry.Placed): Double = if (maskBoxIsFitted(clip)) placed.width else frame.widthPx.toDouble()

    private fun maskBoxHeightOf(clip: VisualClip, placed: FrameGeometry.Placed): Double = if (maskBoxIsFitted(clip)) placed.height else frameHeight

    private fun maskBoxIsFitted(clip: VisualClip): Boolean {
        val picture = clip.pixelSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 } ?: return false
        return clip.fit == FrameFit.FIT && !hasSameShape(picture, frame)
    }

    // What a clip is drawn with: the live edit while a slider or finger moves it, else the plan's own. A key and a mask are live only for a clip the plan keys or masks
    // (as Android's); a look is live for any clip, because nothing needs building for it.
    private fun keyOf(itemId: String, planned: ChromaKey?): ChromaKey? = planned?.let { live?.key?.takeIf { live -> live.itemId == itemId }?.key ?: it }

    private fun liveMaskOf(itemId: String, planned: ClipMask): ClipMask = live?.mask?.takeIf { it.itemId == itemId }?.mask ?: planned

    private fun lookOf(itemId: String, planned: ClipLook): ClipLook = live?.looks?.byItem?.get(itemId) ?: planned

    // The framing the clip is drawn with: a finger's place while it moves the clip, else its own (keyframes or fixed); null at the standard place.
    // [offsetUs] is the time since the clip started: keyframes count from there.
    private fun framingOf(clip: VisualClip, offsetUs: Long, fixedFraming: Boolean): Transform? {
        val liveFraming = live?.framing
        if (!fixedFraming && liveFraming != null && liveFraming.itemId == clip.itemId) return liveFraming.framing
        return if (clip.isFramed) clip.framingAt(offsetUs) else null
    }

    /**
     * What shows around and behind the clip (spec P1-11): a colour; the picture; or, for Blur, the clip itself filled over the frame and blurred. A framed clip has
     * its background behind the whole frame instead, and a blur of the clip would slide with it (or show what a key, a mask or a cut took away), so Blur is black
     * then (as on Android, P4-16, P4-04, P4-03b). The transparency pattern ([CheckerboardPicture]) is only for a cut-out clip shown alone (`showOnlyClip`).
     */
    private fun backdrop(layered: Boolean, source: CIImage, size: PictureSize, upright: Affine, shaped: FrameGeometry.Shaped): CIImage =
        when (val background = plan.background) {
            is PlanBackground.Color -> solidColour(background.argb).imageByCroppingToRect(canvasRect.toCi(frameHeight))
            is PlanBackground.Image -> pictureBackdrop(background) ?: black()
            PlanBackground.Blur -> if (layered) black() else blurredFill(source, size, upright, shaped)
            PlanBackground.Checkerboard -> checkerboard ?: black()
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
        if (live?.hiddenOverlay?.itemId == clip.itemId) return null
        val placement = overlayPlacementOf(draw, timeUs)
        if (placement.alpha <= 0f) return null
        val trackId = draw.trackId
        val file = if (trackId != null) {
            val buffer = request.sourceFrameByTrackID(trackId) ?: return null
            FilePicture(buffer.asImage(), pictureSizeOf(buffer), draw.turn)
        } else {
            val path = clip.source.cachedCopyPath ?: return null
            val photo = photos.photo(path, max(frame.widthPx, frame.heightPx)) ?: return null
            FilePicture(photo.image, PictureSize(photo.widthPx, photo.heightPx), draw.turn)
        }
        val (source, size, turn) = touched(file, clip.eyes, clip.censors, clip.retime, timeUs - draw.startUs)
        val standing = turn.boundsOf(size.width.toDouble(), size.height.toDouble())
        val upright = turn then Affine.translate(-standing.left, -standing.top)
        val shaped = shapedSteady(standing, clip.geometry, clip.steady, clip.retime, timeUs - draw.startUs)
        // Cropped in the picture's own space, before it is moved, so the turn and scale don't cut at an angle.
        var shapedImage = shapedWithCut(source, size, upright, standing, shaped, clip.cutOut, clip.retime, timeUs - draw.startUs)
        clip.chromaKey?.let { shapedImage = keys.apply(shapedImage, keyOf(clip.itemId, it) ?: it) }
        val look = lookOf(clip.itemId, clip.look)
        val mask = clip.mask?.let { liveMaskOf(clip.itemId, it) }
        if (look.isNeutral && mask == null) {
            val drawn = shapedImage.imageByApplyingTransform(FrameGeometry.overlay(placement, shaped.width, shaped.height, frame).flipped(shaped.height, frameHeight).toCg())
            return withOpacity(drawn, placement.alpha)
        }
        // A filtered or masked overlay is stretched to its texture first: Android's look and mask run on the texture (the sharpen's reach and the mask's box are
        // measured there), then the compositor moves, scales and turns it.
        val textureW = placement.textureSize.widthPx.toDouble()
        val textureH = placement.textureSize.heightPx.toDouble()
        var texture = shapedImage.transformed(Affine.scale(textureW / shaped.width, textureH / shaped.height), shaped.height, targetHeight = textureH)
            .imageByCroppingToRect(PixelRect(0.0, 0.0, textureW, textureH).toCi(textureH))
        if (!look.isNeutral) texture = looks.apply(texture, look, placement.textureSize.widthPx, placement.textureSize.heightPx)
        if (mask != null) texture = masks.apply(texture, mask, textureW, textureH, textureW, textureH)
        val drawn = texture.imageByApplyingTransform(FrameGeometry.overlayFromTexture(placement, frame).flipped(textureH, frameHeight).toCg())
        return withOpacity(drawn, placement.alpha)
    }

    /** [overlay] over [below], mixed by [blend] (P4-03a). */
    private fun mixed(overlay: CIImage, below: CIImage, blend: ClipBlend): CIImage {
        val covered = { overlay.imageByCompositingOverImage(below) }
        if (blend == ClipBlend.NORMAL) return covered()
        val kernel = PictureKernels.blend
        if (kernel == null) {
            once.say("blend-kernel", "The blend kernel was refused: overlays cover what is beneath them")
            return covered()
        }
        return kernel.applied(once, "blend", frameRect, 0.0, overlay, below, vector4(blend.beneath, blend.above, blend.product, blend.apart), blend.rest) ?: covered()
    }

    private fun overlayPlacementOf(draw: OverlayDraw, timeUs: Long): OverlayPlacement {
        val clip = draw.clip
        var placement = if (!clip.moves) draw.placement else draw.placement.withLook(clip.lookAt(timeUs - draw.startUs))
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
        val stickerFrame = picture.frame(sticker.frameAt(timeUs) { picture.indexAt(timeUs, sticker.startUs, sticker.trimInUs) }) ?: return null
        val box = stickerSizeAtScaleOne(sticker.source.pixelSize, canvas)
        val map = FrameGeometry.sticker(
            stickerFrame.widthPx.toDouble(), stickerFrame.heightPx.toDouble(), box.width * toFrame, box.height * toFrame,
            look.centerX, look.centerY, look.scale, look.rotationDegrees, frame,
        )
        return withOpacity(stickerFrame.image.transformed(map, stickerFrame.heightPx.toDouble()), look.opacity)
    }

    // ---- helpers

    // [toFrame] (top-left to top-left) applied to a Core Image picture [sourceHeight] tall, into a frame [targetHeight] tall.
    private fun CIImage.transformed(toFrame: Affine, sourceHeight: Double, targetHeight: Double = frameHeight): CIImage = placedBy(toFrame, sourceHeight, targetHeight)

    // A picture that starts at (0, 0), enlarged with Lanczos to where it lies in the frame. Clamped first, so its edge pixels don't fade; the caller crops it.
    private fun CIImage.enlargedInto(placed: FrameGeometry.Placed): CIImage =
        imageByClampingToExtent()
            .imageByApplyingFilter("CILanczosScaleTransform", mapOf<Any?, Any?>("inputScale" to placed.scaleY, "inputAspectRatio" to placed.scaleX / placed.scaleY))
            .imageByApplyingTransform(CGAffineTransformMakeTranslation(placed.x, frameHeight - placed.y - placed.height))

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

    /** A clip's picture as the file stores it, with the [turn] that stands it up. */
    private data class FilePicture(val image: CIImage, val size: PictureSize, val turn: Affine)

    private companion object {
        const val CUT_OUT_NEEDS_CAPACITY = 3
        const val BLUR_DOWNSCALE = 4.0
        const val MIN_DECODE_SCALE = 0.05
        const val BYTES_PER_PIXEL = 4L
    }
}

/** Below this the plain stretch looks the same (Android's number). */
private const val ENLARGING_FROM = 1.1
