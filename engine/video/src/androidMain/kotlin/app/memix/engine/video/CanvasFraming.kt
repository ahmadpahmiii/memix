package app.memix.engine.video

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.GaussianBlurWithFrameOverlaid
import androidx.media3.effect.LanczosResample
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.CropRect
import app.memix.core.model.project.hasSameShape
import app.memix.core.model.project.CanvasCatalog
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.PixelSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The video effects that draw main clip [clip] into a [frame]-sized picture by the canvas rules (spec P1-11 → Rendering
 * rules), the same in the preview and the export:
 * - **Fill:** scaled to cover the frame, centered, the overflow cropped.
 * - **Fit:** scaled to show whole, centered; a clip within 1% of the frame's shape is stretched that last bit instead,
 *   so no hairline bars show.
 * - **Color background:** two bars of the color over the transparent space Fit leaves (Presentation leaves it black
 *   with alpha 0, which shows as black when the background is black).
 * - **Image background (P2-12):** the same two bars, each showing its part of the picture scaled to cover the whole frame
 *   ([BackgroundBars]); a picture that can't be read leaves the bars black.
 * - **Blur background:** Media3's GaussianBlurWithFrameOverlaid (1.11.1) draws the fitted clip sharp over a blurred,
 *   stretched copy of itself. Stretched by the same factor both ways, that copy is the Fill copy once the result is
 *   cropped to the frame; the sigma is given in the fitted clip's pixels, so it comes out at 3% of the frame's shorter
 *   side after the stretch.
 *
 * Gaps and missing clips aren't clips, so they stay black whatever the background. A clip of unknown size (media added
 * before schema 2) is fitted with no background around it.
 */
@OptIn(UnstableApi::class)
internal class CanvasFraming(
    private val clip: VisualClip,
    private val frame: PixelSize,
    private val background: PlanBackground,
    /** The background picture's bars; null unless [background] is an image. */
    private val pictureBars: BackgroundBars? = null,
    /** The clip's green screen (P4-04), when it has one: the key runs first, then the framing, then the background goes behind the whole frame. */
    private val liveKey: LiveChromaKey? = null,
    /** The clip's shape mask (P4-03b), when it has one: it runs after the framing, on the clip's own box, before the background goes behind the frame. */
    private val liveMask: LiveMask? = null,
    /** The clip's look (P4-07: filter and adjustments), already as effects: they run on the clip's own picture, after the key and before the framing, so Fit's bars and the background are not filtered. */
    private val look: List<Effect> = emptyList(),
    /** The clip's framing (P4-16: its move, size and turn), when the clip is drawn framed: it runs after the mask, and the background goes behind the moved frame. */
    private val move: ClipFramingEffect? = null,
    /** The clip's removed background (P4-13) or body effect (L-54): the first pass after the censors, on the file's own picture before the turns and crop; a removed background leaves transparent pixels like a key, so the canvas background goes behind the whole frame. */
    private val cutOut: CutOutEffect? = null,
    /** What is hidden in the clip's picture (L-46): before even the cut-out, so nothing downstream sees it. */
    private val censor: CensorEffect? = null,
    /** The camera's shake taken out (L-58): the last pass on the file's own picture, so everything after it works on one that stands still. */
    private val steady: SteadyEffect? = null,
    /** The person looks at the camera (L-68): the very first pass, so a censor still covers the eyes. */
    private val eyes: EyeContactEffect? = null,
    /** An export: a small clip is enlarged sharply (L-18), which costs more than a preview frame has time for. */
    private val sharpEnlarging: Boolean = false,
) {
    // The turns, mirrors and crop come first, before the key (spec P4-16 → How it draws); the picture's size the rest works on is the one after them.
    fun effects(): List<Effect> {
        val geometry = listOfNotNull(eyes, censor, cutOut, steady) + geometryEffects(clip.geometry)
        // An animated clip over its own blur: the two are drawn first, then moved as one picture over black (L-43).
        if (move != null && clip.movesWhole) return geometry + look + framingEffects() + move + BackdropEffect(BLACK_ARGB, null, move.fade)
        if (liveKey != null || liveMask != null || move != null || clip.cutOut?.leavesHoles == true) return geometry + layeredEffects(liveKey, liveMask)
        return geometry + look + listOfNotNull(enlarging()) + framingEffects()
    }

    // Lanczos in place of the plain stretch of Presentation, which then has nothing left to enlarge: measured 5 (720p) to 10 (480p) VMAF points better
    // after a social app's compression (docs/ux/research/2026-12-27-upload-quality-and-color.md). A keyed, masked or moved clip keeps the plain stretch.
    private fun enlarging(): Effect? {
        val picture = clip.pixelSize?.takeIf { sharpEnlarging && it.widthPx > 0 && it.heightPx > 0 } ?: return null
        val across = frame.widthPx.toFloat() / picture.widthPx
        val down = frame.heightPx.toFloat() / picture.heightPx
        val scale = if (clip.fit == FrameFit.FILL) max(across, down) else min(across, down)
        val width = (picture.widthPx * scale).roundToInt()
        val height = (picture.heightPx * scale).roundToInt()
        if (scale < ENLARGING_FROM || max(width, height) > ENLARGED_MAX_PX) return null
        return LanczosResample.scaleToFit(width, height)
    }

    private fun framingEffects(): List<Effect> {
        if (clip.fit == FrameFit.FILL) return listOf(presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
        val picture = clip.pixelSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 }
            ?: return listOf(presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT))
        if (hasSameShape(picture, frame)) return listOf(presentation(frame, Presentation.LAYOUT_STRETCH_TO_FIT))
        val geometry = FitGeometry(picture, frame)
        return when (background) {
            PlanBackground.Blur -> blurredFill(geometry)
            is PlanBackground.Color -> fittedOn(background.argb, geometry)
            is PlanBackground.Image -> fittedOnPicture(geometry)
            PlanBackground.Checkerboard -> listOf(presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT))
        }
    }

    // A keyed, masked or moved clip is transparent where the key, the mask, the move (or Fit's bars) leaves it, so the background can't be bars drawn over
    // the fitted clip: it goes behind the whole frame instead. A color and the picture do; a blur of the clip itself would blur its green, show what the mask
    // cut away or slide with the clip, so Blur is black under a keyed, masked or moved clip (delegated decisions, P4-04, P4-03b and P4-16).
    private fun layeredEffects(key: LiveChromaKey?, mask: LiveMask?): List<Effect> {
        val picture = clip.pixelSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 }
        val framing = when {
            clip.fit == FrameFit.FILL -> presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
            picture == null -> presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT)
            hasSameShape(picture, frame) -> presentation(frame, Presentation.LAYOUT_STRETCH_TO_FIT)
            else -> presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT)
        }
        val backdrop = when (background) {
            is PlanBackground.Color -> BackdropEffect(background.argb, null, move?.fade)
            is PlanBackground.Image -> BackdropEffect(BLACK_ARGB, pictureBars?.whole(), move?.fade)
            PlanBackground.Blur -> BackdropEffect(BLACK_ARGB, null, move?.fade)
            PlanBackground.Checkerboard -> BackdropEffect(BLACK_ARGB, CheckerboardPicture.of(frame), move?.fade)
        }
        return listOfNotNull(key?.let(::ChromaKeyEffect)) + look + listOfNotNull(framing, mask?.let { MaskEffect(it, maskBoxPicture(picture)) }, move, backdrop)
    }

    // The mask's box is the picture fitted in the frame (what Fit leaves around it is not the clip); Fill, the frame's own shape and an unknown size use the whole frame.
    private fun maskBoxPicture(picture: PixelSize?): PixelSize? =
        picture?.takeIf { clip.fit == FrameFit.FIT && !hasSameShape(it, frame) }

    private fun fittedOn(argb: Long, geometry: FitGeometry): List<Effect> {
        val fitted = presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT)
        if (argb == BLACK_ARGB) return listOf(fitted)
        return listOf(fitted, OverlayEffect(colorBars(argb, geometry)))
    }

    // The bars show the picture where it lies in the frame: each bar is the part of the covered picture at the bar's place, drawn
    // at the bar's size and anchored to the frame's edge, like the color bars. No picture: the bars stay black.
    private fun fittedOnPicture(geometry: FitGeometry): List<Effect> {
        val fitted = presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT)
        val bars = pictureBars ?: return listOf(fitted)
        val thickness = geometry.barThickness
        val barPixels = thickness.roundToInt().coerceAtLeast(1)
        val areas = if (geometry.barsAtSides) {
            listOf(Rect(0, 0, barPixels, frame.heightPx) to (-1f to 0f), Rect(frame.widthPx - barPixels, 0, frame.widthPx, frame.heightPx) to (1f to 0f))
        } else {
            listOf(Rect(0, frame.heightPx - barPixels, frame.widthPx, frame.heightPx) to (0f to -1f), Rect(0, 0, frame.widthPx, barPixels) to (0f to 1f))
        }
        val overlays = areas.mapNotNull { (area, anchor) ->
            val bitmap = bars.bar(area) ?: return@mapNotNull null
            val settings = StaticOverlaySettings.Builder()
                .setBackgroundFrameAnchor(anchor.first, anchor.second)
                .setOverlayFrameAnchor(anchor.first, anchor.second)
                // A bar of a rounded pixel count is drawn at the exact thickness, so it meets the clip where Presentation puts it.
                .apply { if (geometry.barsAtSides) setScale(thickness / barPixels, 1f) else setScale(1f, thickness / barPixels) }
                .build()
            BitmapOverlay.createStaticBitmapOverlay(bitmap, settings)
        }
        return if (overlays.isEmpty()) listOf(fitted) else listOf(fitted, OverlayEffect(overlays))
    }

    // Each bar is a one-pixel bitmap scaled to the bar's size in frame pixels, its outer edge on the frame's edge, so it
    // meets the fitted clip exactly where Presentation's own arithmetic puts it. core-ktx's createBitmap isn't a declared
    // dependency of this module; the platform call does the same.
    @SuppressLint("UseKtx")
    private fun colorBars(argb: Long, geometry: FitGeometry): List<BitmapOverlay> {
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(argb.toInt()) }
        val thickness = geometry.barThickness
        val anchors = if (geometry.barsAtSides) listOf(-1f to 0f, 1f to 0f) else listOf(0f to 1f, 0f to -1f)
        return anchors.map { (x, y) ->
            val settings = StaticOverlaySettings.Builder()
                .setBackgroundFrameAnchor(x, y)
                .setOverlayFrameAnchor(x, y)
                .apply { if (geometry.barsAtSides) setScale(thickness, frame.heightPx.toFloat()) else setScale(frame.widthPx.toFloat(), thickness) }
                .build()
            BitmapOverlay.createStaticBitmapOverlay(pixel, settings)
        }
    }

    private fun blurredFill(geometry: FitGeometry): List<Effect> {
        val fitted = PixelSize(geometry.fittedWidth.roundToInt().coerceAtLeast(1), geometry.fittedHeight.roundToInt().coerceAtLeast(1))
        val sharpScale = geometry.fitScale / geometry.fillScale
        val sigmaPx = min(frame.widthPx, frame.heightPx) * CanvasCatalog.BLUR_SIGMA_OF_SHORT_SIDE
        return listOf(
            presentation(fitted, Presentation.LAYOUT_SCALE_TO_FIT),
            GaussianBlurWithFrameOverlaid(sigmaPx * sharpScale, sharpScale, sharpScale),
            presentation(frame, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP),
        )
    }

    private fun presentation(size: PixelSize, layout: @Presentation.Layout Int): Presentation =
        Presentation.createForWidthAndHeight(size.widthPx, size.heightPx, layout)
}

/**
 * The effects that turn, mirror and crop a clip's picture (P4-16), in that order, as Media3 matrix transformations: consecutive matrix transformations are
 * merged into one pass with the Presentation that follows them when nothing (a key, a look) sits between, so the picture is then still sampled once. A quarter
 * turn is clockwise in the project and counterclockwise in Media3; the mirrors are as seen, after the turn; the crop is fractions of the turned, mirrored
 * picture from its top-left, which Media3 takes as -1 to 1 with y up.
 */
@OptIn(UnstableApi::class)
internal fun geometryEffects(geometry: ClipGeometry): List<Effect> = buildList {
    val turns = geometry.quarterTurns.mod(QUARTER_TURNS)
    if (turns != 0) add(ScaleAndRotateTransformation.Builder().setRotationDegrees(-QUARTER_DEGREES * turns).build())
    if (geometry.flipH || geometry.flipV) add(ScaleAndRotateTransformation.Builder().setScale(if (geometry.flipH) -1f else 1f, if (geometry.flipV) -1f else 1f).build())
    val crop = geometry.crop
    if (crop != CropRect.Full) add(Crop(-1f + 2f * crop.left, -1f + 2f * crop.right, 1f - 2f * crop.bottom, 1f - 2f * crop.top))
}

private const val QUARTER_TURNS = 4

/** Below this the plain stretch looks the same. */
private const val ENLARGING_FROM = 1.1f

/** Every phone's largest texture is at least this: a very long picture that Fill would enlarge past it is stretched plainly. */
private const val ENLARGED_MAX_PX = 4096
private const val QUARTER_DEGREES = 90f
