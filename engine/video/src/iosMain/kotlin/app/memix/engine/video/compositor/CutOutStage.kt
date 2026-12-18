package app.memix.engine.video.compositor

import app.memix.core.domain.cutout.CutOutField
import app.memix.core.domain.cutout.CutOutMask
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.Retime
import app.memix.core.model.project.VideoCutOut
import app.memix.engine.video.ClipCutOut
import cnames.structs.__CFData
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGColorSpaceCreateDeviceGray
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGDataProviderCreateWithCFData
import platform.CoreGraphics.CGDataProviderRelease
import platform.CoreGraphics.CGImageCreate
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGColorRenderingIntent
import platform.CoreImage.CIImage
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSNull
import platform.Foundation.create
import platform.CoreImage.kCIImageColorSpace

/**
 * Where the compositor reads the cut of a removed background from (P4-13): the seam P7-07a (the iOS `Segmenter`) fills. [maskAt] answers the cached mask of source
 * frame [frameIndex] ([CutOutVideoCatalog.indexAt]) of [clip]'s file, or null when that frame hasn't been cut. It is what Android's `CutOutMaskReader` is: the cache
 * folder and its layout are `:core:domain`'s (`CutOutCacheLayout`, `CutOutMaskCodec`), so the iOS implementation only has to read the files. Called on the render
 * queue, so it must not wait for anything slow; keep the last few decoded masks.
 */
internal fun interface CutOutMaskSource {
    fun maskAt(clip: ClipCutOut, frameIndex: Int): CutOutMask?
}

/** No cut-out source yet (until P7-07a): every frame is drawn whole, which is also what Android draws for a frame that has not been cut. */
internal object NoCutOutMasks : CutOutMaskSource {
    override fun maskAt(clip: ClipCutOut, frameIndex: Int): CutOutMask? = null
}

/**
 * The removed background of a clip (P4-13), `CutOutEffect` on Core Image: the picture's alpha is multiplied by the person's cut at the frame being drawn, first of
 * all, on the file's own picture, so the crop, turns and mirrors that follow move picture and cut together. A frame with no mask is drawn whole.
 *
 * The cut is a distance field made from the cached masks of the frames around it (Steady edges averages them, then [CutOutField] measures), so the ramp (Edge
 * softness) and the shift (Edge size) are measured on the picture being drawn. `CutOutRefiner`'s twin lives here: one answer is kept, so a paused redraw or a
 * second pass over a frame costs nothing. Not done yet, with P7-07a: the guided step (export only) and the Refine brush's strokes. Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CutOutStage(private val source: CutOutMaskSource, private val live: LiveFrameState?, private val once: OnceLog) {
    private var shownClip: String? = null
    private var shownIndex = NONE
    private var shownRadius = NONE
    private var shownNeighbours = 0
    private var fieldWidth = 0
    private var fieldHeight = 0
    private var field: CIImage? = null

    /** [picture] (which starts at (0, 0) and is [widthPx] x [heightPx]) with the clip's cut applied, or as it is when there is none for this frame. */
    fun apply(picture: CIImage, clip: ClipCutOut, retime: Retime, offsetUs: Long, widthPx: Double, heightPx: Double): CIImage {
        val settings = live?.cutOuts?.byItem?.get(clip.itemId) ?: clip.settings
        val index = CutOutVideoCatalog.indexAt(clip.sourceTimeAt(retime, offsetUs))
        val cut = fieldOf(clip, index, CutOutVideoCatalog.steadyRadiusOf(settings.steady))
        if (cut == null) {
            once.say("cutout-${clip.itemId}", "No cut for ${clip.itemId} at frame $index: drawn whole until a source supplies masks (P7-07a)")
            return picture
        }
        val kernel = PictureKernels.cutOut
        if (kernel == null) {
            once.say("cutout-kernel", "The cut-out kernel was refused: clips are drawn whole")
            return picture
        }
        // The field is scaled to the picture first (linear, like the GPU's sampler on Android), so both samplers share one coordinate space.
        val scaled = cut.imageByApplyingTransform(CGAffineTransformMakeScale(widthPx / fieldWidth, heightPx / fieldHeight)).imageByClampingToExtent()
        return kernel.applied(once, "cutOut", picture.extent(), 0.0, picture, scaled, rampOf(settings, fieldWidth, fieldHeight)) ?: picture
    }

    fun clear() {
        field = null
        shownClip = null
        shownIndex = NONE
    }

    // (half ramp, edge shift, one mask pixel, field range): the first three as shares of the shorter side, as CutOutEffect's uRamp.
    private fun rampOf(settings: VideoCutOut, width: Int, height: Int) = vector4(
        CutOutVideoCatalog.halfRampShareOf(settings.softness),
        CutOutVideoCatalog.edgeShiftShareOf(settings.edgeSize),
        CutOutField.texelShareOf(width, height),
        CutOutVideoCatalog.FIELD_RANGE_TEXELS,
    )

    // The distance field of frame [index] averaged over [radius] frames each side, as a picture; null when frame [index] itself hasn't been cut.
    private fun fieldOf(clip: ClipCutOut, index: Int, radius: Int): CIImage? {
        if (clip.itemId == shownClip && index == shownIndex && radius == shownRadius && !neighboursArrived(clip, index, radius)) return field
        val centre = source.maskAt(clip, index) ?: return null
        val frames = arrayOfNulls<ByteArray>(2 * radius + 1)
        for (k in -radius..radius) {
            val mask = if (k == 0) centre else source.maskAt(clip, index + k)?.takeIf { it.width == centre.width && it.height == centre.height }
            frames[k + radius] = mask?.alpha
        }
        val averaged = ByteArray(centre.width * centre.height)
        val encoded = ByteArray(averaged.size)
        CutOutField.average(frames, averaged)
        CutOutField.distanceField(averaged, centre.width, centre.height, encoded, FloatArray(averaged.size))
        shownNeighbours = frames.count { it != null }
        shownClip = clip.itemId
        shownIndex = index
        shownRadius = radius
        fieldWidth = centre.width
        fieldHeight = centre.height
        field = grayPicture(encoded, centre.width, centre.height)
        return field
    }

    // Neighbours the cut was still missing when the field was made may have been written since (the work is running): the field is made again then, not before.
    private fun neighboursArrived(clip: ClipCutOut, index: Int, radius: Int): Boolean {
        if (shownNeighbours >= 2 * radius + 1) return false
        var present = 0
        for (k in -radius..radius) if (source.maskAt(clip, index + k) != null) present++
        return present > shownNeighbours
    }

    // One byte per pixel, first row on top, as a grey picture whose red channel is that byte. Through a CGImage, whose rows are top first, so the orientation is right.
    private fun grayPicture(bytes: ByteArray, width: Int, height: Int): CIImage? {
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        val dataRef = CFBridgingRetain(data)
        val provider = CGDataProviderCreateWithCFData(dataRef?.reinterpret<__CFData>())
        val space = CGColorSpaceCreateDeviceGray()
        val image = CGImageCreate(width.toULong(), height.toULong(), BITS.toULong(), BITS.toULong(), width.toULong(), space, CGImageAlphaInfo.kCGImageAlphaNone.value, provider, null, false, CGColorRenderingIntent.kCGRenderingIntentDefault)
        CGColorSpaceRelease(space)
        CGDataProviderRelease(provider)
        dataRef.releaseIfSet()
        val picture = image?.let { CIImage(cGImage = it, options = mapOf<Any?, Any?>(kCIImageColorSpace to NSNull.`null`())) }
        image.releaseIfSet()
        return picture
    }

    private companion object {
        const val NONE = Int.MIN_VALUE
        const val BITS = 8
    }
}
