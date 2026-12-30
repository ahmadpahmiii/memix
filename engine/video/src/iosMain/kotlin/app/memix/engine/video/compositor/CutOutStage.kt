package app.memix.engine.video.compositor

import app.memix.core.model.project.CutOutField
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.Retime
import app.memix.core.model.project.Stroke
import app.memix.core.model.project.StrokeMask
import app.memix.core.model.project.VideoCutOut
import app.memix.engine.video.BodyNumbers
import app.memix.engine.video.ClipCutOut
import cnames.structs.__CFData
import kotlin.math.max
import kotlin.math.min
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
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
import platform.CoreImage.CIVector
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSNull
import platform.Foundation.create
import platform.CoreImage.kCIImageColorSpace

/**
 * The removed background of a clip (P4-13), `CutOutEffect` on Core Image: the picture's alpha is multiplied by the person's cut at the frame being drawn, first of
 * all, on the file's own picture, so the crop, turns and mirrors that follow move picture and cut together. A frame with no mask is drawn whole.
 *
 * The cut is a distance field made from the cached masks of the frames around it (Steady edges averages them, then [CutOutField] measures), so the ramp (Edge
 * softness) and the shift (Edge size) are measured on the picture being drawn. Each clip has a [ClipField] (`CutOutRefiner`'s twin) that owns its buffers and keeps one
 * answer, so a frame costs no allocation but the picture and a paused redraw or a second pass over a frame costs nothing. The Refine brush's strokes are one picture per
 * clip, made once. The export alone ([guided]) adds the guided step: the edge is nudged toward the colours of the full-resolution frame on either side of it. Masks come
 * from [source] by memory lookup only; the compositor's entry point has read them ahead ([needOf]). Render queue only.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CutOutStage(private val source: CutOutMaskSource, private val live: LiveFrameState?, private val once: OnceLog, private val guided: Boolean = live == null) {
    private val fields = HashMap<String, ClipField>()
    private val strokes = HashMap<String, ClipStrokes>()

    /** What the frame at [offsetUs] into [clip] (playing with [retime]) will read from the cache: asked for before the frame is queued, on whatever thread AVFoundation calls from. */
    fun needOf(clip: ClipCutOut, retime: Retime, offsetUs: Long): CutOutNeed {
        val settings = live?.cutOuts?.byItem?.get(clip.itemId) ?: clip.settings
        return CutOutNeed(clip, indexOf(clip, retime, offsetUs), CutOutVideoCatalog.steadyRadiusOf(settings.steady))
    }

    /** [picture] (which starts at (0, 0) and is [widthPx] x [heightPx]) with the clip's cut applied, or as it is when there is none for this frame. */
    fun apply(picture: CIImage, clip: ClipCutOut, retime: Retime, offsetUs: Long, widthPx: Double, heightPx: Double): CIImage {
        val settings = live?.cutOuts?.byItem?.get(clip.itemId) ?: clip.settings
        val index = indexOf(clip, retime, offsetUs)
        val field = fields.getOrPut(clip.itemId) { ClipField() }
        val cut = field.of(source, clip, index, CutOutVideoCatalog.steadyRadiusOf(settings.steady), wide = settings.body != null)
        if (cut == null) {
            once.say("cutout-${clip.itemId}", "No cut for ${clip.itemId} at frame $index: drawn whole until its mask is cut")
            return picture
        }
        // The field is scaled to the picture first (linear, like the GPU's sampler on Android), so every sampler shares one coordinate space.
        val toPicture = CGAffineTransformMakeScale(widthPx / field.width, heightPx / field.height)
        val scaledField = cut.imageByApplyingTransform(toPicture).imageByClampingToExtent()
        val brush = strokePictureOf(clip, widthPx, heightPx)
        val ramp = rampOf(settings, field.width, field.height)
        val result = if (guided) {
            guidedPass(picture, scaledField, brush, ramp, settings, field, widthPx, heightPx)
        } else if (brush != null) {
            PictureKernels.cutOutStrokes?.applied(once, "cutOutStrokes", picture.extent(), 0.0, picture, scaledField, brush, ramp)
        } else {
            PictureKernels.cutOut?.applied(once, "cutOut", picture.extent(), 0.0, picture, scaledField, ramp)
        }
        if (result == null) {
            once.say("cutout-kernel", "The cut-out kernel was refused: clips are drawn whole")
            return picture
        }
        val body = settings.body ?: return result
        return withBody(result, if (settings.keepsBackground) picture else clearPicture, scaledField, ramp, BodyNumbers(body, settings, field.width, field.height), offsetUs, widthPx, heightPx)
    }

    // The [person] with a body effect (L-54) over what is [behind] them: a second pass on the cut one, with the text Android's shader shares.
    private fun withBody(person: CIImage, behind: CIImage, field: CIImage, ramp: CIVector, body: BodyNumbers, offsetUs: Long, widthPx: Double, heightPx: Double): CIImage {
        val shorter = min(widthPx, heightPx).toFloat()
        val tint = vector3(body.tint[0], body.tint[1], body.tint[2])
        val drawn = if (body.hasCopies) {
            val step = body.copies[0] * shorter
            PictureKernels.bodyCopies?.applied(
                once, "bodyCopies", person.extent(), 2.0 * step + 1.0, person, behind, vector4(step, body.copies[1], body.copies[2], body.copies[3]), tint,
            )
        } else {
            val tone = vector4(body.gray, body.dark, BodyNumbers.secondsOf(offsetUs), CutOutField.FAR_SLOPE)
            PictureKernels.bodyLight?.applied(
                once, "bodyLight", person.extent(), body.lift * shorter + 1.0, person, behind, field, ramp,
                vector4(body.line[0], body.line[1], body.line[2], body.line[3]), vector4(body.glow[0], body.glow[1], body.glow[2], body.glow[3]), tint, tone,
                vector2(widthPx.toFloat(), heightPx.toFloat()), body.lift,
            )
        }
        if (drawn == null) once.say("body-kernel", "A body effect's kernel was refused: the clip is drawn without it")
        return drawn ?: person.imageByCompositingOverImage(behind).imageByCroppingToRect(person.extent())
    }

    fun clear() {
        fields.clear()
        strokes.clear()
    }

    // The export's pass: one kernel with the ramp, the strokes (a clear picture when the clip has none) and the guided step. The reach of its reads is the guide's, in picture pixels.
    private fun guidedPass(
        picture: CIImage, scaledField: CIImage, brush: CIImage?, ramp: CIVector, settings: VideoCutOut, field: ClipField, widthPx: Double, heightPx: Double,
    ): CIImage? {
        val texelAcross = (widthPx / field.width).toFloat()
        val texelUp = (heightPx / field.height).toFloat()
        val guide = vector4(CutOutVideoCatalog.guideShiftShareOf(settings.softness), texelAcross, texelUp, 0f)
        val reach = max(texelAcross, texelUp).toDouble() * (CutOutVideoCatalog.GUIDE_REACH_TEXELS + 1.0) + 2.0
        return PictureKernels.cutOutGuided?.applied(once, "cutOutGuided", picture.extent(), reach, picture, scaledField, brush ?: clearPicture, ramp, guide)
    }

    // (half ramp, edge shift, one mask pixel, field range): the first three as shares of the shorter side, as CutOutEffect's uRamp.
    private fun rampOf(settings: VideoCutOut, width: Int, height: Int) = vector4(
        CutOutVideoCatalog.halfRampShareOf(settings.softness),
        CutOutVideoCatalog.edgeShiftShareOf(settings.edgeSize),
        CutOutField.texelShareOf(width, height),
        CutOutField.nearSlopeOf(wide = settings.body != null),
    )

    // The brush's picture scaled to the clip's picture and clamped (as the field is); null when the clip has no strokes or its picture size is unknown.
    private fun strokePictureOf(clip: ClipCutOut, widthPx: Double, heightPx: Double): CIImage? {
        val pictureSize = clip.pictureSize ?: return null
        if (clip.settings.strokes.isEmpty()) return null
        val held = strokes[clip.itemId]
        val raster = if (held != null && held.strokes === clip.settings.strokes) held.picture else {
            CutOutStrokePicture.of(clip.settings.strokes, pictureSize).also { strokes[clip.itemId] = ClipStrokes(clip.settings.strokes, it) }
        } ?: return null
        val extent = raster.extent().useContents { size.width to size.height }
        return raster.imageByApplyingTransform(CGAffineTransformMakeScale(widthPx / extent.first, heightPx / extent.second)).imageByClampingToExtent()
    }

    private fun indexOf(clip: ClipCutOut, retime: Retime, offsetUs: Long): Int = CutOutVideoCatalog.indexAt(clip.sourceTimeAt(retime, offsetUs))

    private class ClipStrokes(val strokes: List<Stroke>, val picture: CIImage?)

    private val clearPicture: CIImage by lazy { solidColour(0x00000000L) }
}

/**
 * The distance field of one clip's current frame, averaged over the frames around it (Steady edges): `CutOutRefiner`'s twin. The arrays are made once (and again only when
 * the mask size changes) and reused, so a new frame allocates nothing but its Core Image picture. One answer is kept: asking again for the same frame and radius costs nothing.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class ClipField {
    private var frames = arrayOfNulls<ByteArray>(1)
    private var averaged = ByteArray(0)
    private var distances = FloatArray(0)
    private var encoded = ByteArray(0)
    private var shownIndex = NONE
    private var shownRadius = NONE
    private var shownNeighbours = 0
    private var shownWide = false
    private var strokeMask: StrokeMask? = null
    private var picture: CIImage? = null

    /** The mask's size, valid after [of] answered a picture. */
    var width = 0
        private set
    var height = 0
        private set

    /** The field of frame [index] averaged over [radius] frames each side as a picture; null when frame [index] itself isn't in memory (not cut yet, or not read yet). A [wide] one is for a body effect. */
    fun of(source: CutOutMaskSource, clip: ClipCutOut, index: Int, radius: Int, wide: Boolean): CIImage? {
        if (index == shownIndex && radius == shownRadius && wide == shownWide && !neighboursArrived(source, clip, index, radius)) return picture
        val centre = source.maskAt(clip, index) ?: return null
        resize(centre.width, centre.height, radius)
        for (k in -radius..radius) {
            val mask = if (k == 0) centre else source.maskAt(clip, index + k)?.takeIf { it.width == width && it.height == height }
            frames[k + radius] = mask?.alpha
        }
        shownNeighbours = frames.count { it != null }
        CutOutField.average(frames, averaged)
        if (wide && clip.settings.strokes.isNotEmpty()) strokeMaskOf(clip.settings.strokes).applyTo(averaged)
        CutOutField.distanceField(averaged, width, height, encoded, distances, wide)
        shownIndex = index
        shownRadius = radius
        shownWide = wide
        picture = grayPicture(encoded, width, height)
        return picture
    }

    private fun strokeMaskOf(strokes: List<Stroke>): StrokeMask =
        strokeMask?.takeIf { it.strokes === strokes && it.width == width && it.height == height } ?: StrokeMask(strokes, width, height).also { strokeMask = it }

    // Neighbours the cut was still missing when the field was made may have arrived since (the work is running): the field is made again then, not before.
    private fun neighboursArrived(source: CutOutMaskSource, clip: ClipCutOut, index: Int, radius: Int): Boolean {
        if (shownNeighbours >= 2 * radius + 1) return false
        var present = 0
        for (k in -radius..radius) if (source.maskAt(clip, index + k) != null) present++
        return present > shownNeighbours
    }

    private fun resize(newWidth: Int, newHeight: Int, radius: Int) {
        if (frames.size != 2 * radius + 1) {
            frames = arrayOfNulls(2 * radius + 1)
            shownIndex = NONE
        }
        width = newWidth
        height = newHeight
        val count = newWidth * newHeight
        if (averaged.size == count) return
        averaged = ByteArray(count)
        distances = FloatArray(count)
        encoded = ByteArray(count)
        shownIndex = NONE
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
        val made = image?.let { CIImage(cGImage = it, options = mapOf<Any?, Any?>(kCIImageColorSpace to NSNull.`null`())) }
        image.releaseIfSet()
        return made
    }

    private companion object {
        const val NONE = Int.MIN_VALUE
        const val BITS = 8
    }
}
