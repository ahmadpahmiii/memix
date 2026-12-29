package app.memix.core.domain.project

import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.geometry
import app.memix.core.model.project.hasSameShape
import app.memix.core.model.project.shownSize
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.Transform
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A point in a clip's own picture, each side 0..1 from the picture's top-left (before its geometry, key, filters and framing). */
data class PicturePoint(val u: Float, val v: Float)

/**
 * Where the stage point ([canvasFx], [canvasFy], fractions of the canvas) lands in the picture of keyable clip [itemId] at project
 * time [atUs], through the inverse of the clip's framing, Fit or Fill and geometry (P4-16) (spec P4-04 → Pick mode: "what is sampled"); null when the point is
 * outside the clip's drawn box or the clip's picture size isn't known. An overlay follows its keyframes at [atUs]; a main clip is
 * drawn by its Fit or Fill.
 */
fun Project.picturePointAt(itemId: String, atUs: Long, canvasFx: Float, canvasFy: Float): PicturePoint? {
    val clip = keyableClip(itemId) ?: return null
    val picture = clip.shownSize ?: return null
    val canvasSize = PixelSize(canvas.widthPx, canvas.heightPx)
    val x = canvasFx * canvasSize.widthPx
    val y = canvasFy * canvasSize.heightPx
    val onOverlay = findItem(itemId)?.track?.kind == TrackKind.OVERLAY
    val point = if (onOverlay) overlayPicturePoint(clip, atUs, canvasSize, x, y) else mainPicturePoint(picture, canvasSize, x, y, lookOf(clip.id, atUs)?.transform ?: clip.transform, clip.fit)
    // The point is in the picture the clip draws (turned, mirrored and cropped); the frame the editor reads colors from is the file's own.
    return point?.takeIf { it.u in 0f..1f && it.v in 0f..1f }?.let { clip.geometry.toSourcePoint(SteadyPlace.of(this, clip, atUs)?.toFilmed(it) ?: it) }
}

/**
 * Where a stage point lands in the file's own picture for the cut-out brush (P4-13b): like [picturePointAt] but with [alone] (the panel's Checkerboard view, where an
 * overlay is drawn as a full-frame Fit clip) and with a margin: a point up to a tenth of the picture outside it still counts, so a stroke can start or end off the
 * edge and cover it. Null when the clip is gone or its picture size isn't known.
 */
fun Project.brushPointAt(itemId: String, atUs: Long, alone: Boolean, canvasFx: Float, canvasFy: Float): PicturePoint? {
    val clip = keyableClip(itemId) ?: return null
    val picture = clip.shownSize ?: return null
    val canvasSize = PixelSize(canvas.widthPx, canvas.heightPx)
    val x = canvasFx * canvasSize.widthPx
    val y = canvasFy * canvasSize.heightPx
    val onOverlay = findItem(itemId)?.track?.kind == TrackKind.OVERLAY
    val point = when {
        onOverlay && alone -> mainPicturePoint(picture, canvasSize, x, y, Transform(), FrameFit.FIT)
        onOverlay -> overlayPicturePoint(clip, atUs, canvasSize, x, y)
        else -> mainPicturePoint(picture, canvasSize, x, y, lookOf(clip.id, atUs)?.transform ?: clip.transform, clip.fit)
    }
    return point?.takeIf { it.u in -BRUSH_MARGIN..1f + BRUSH_MARGIN && it.v in -BRUSH_MARGIN..1f + BRUSH_MARGIN }?.let { clip.geometry.toSourcePoint(SteadyPlace.of(this, clip, atUs)?.toFilmed(it) ?: it) }
}

/** The point [shown] (in the cropped, mirrored and turned picture) back in the file's own picture: the crop, the mirrors and the turns undone in reverse order. */
fun ClipGeometry.toSourcePoint(shown: PicturePoint): PicturePoint {
    var u = crop.left + shown.u * crop.width
    var v = crop.top + shown.v * crop.height
    if (flipH) u = 1f - u
    if (flipV) v = 1f - v
    // One quarter clockwise sends a source point (u, v) to (1 - v, u), so one quarter back sends (x, y) to (y, 1 - x).
    repeat(quarterTurns.mod(QUARTER_TURNS)) {
        val turnedBack = v to 1f - u
        u = turnedBack.first
        v = turnedBack.second
    }
    return PicturePoint(u, v)
}

/** The inverse of [toSourcePoint]: where [source], a point in the file's own picture, is in the turned, mirrored and cropped one (outside 0..1 when the crop cut it away). */
fun ClipGeometry.toShownPoint(source: PicturePoint): PicturePoint {
    var u = source.u
    var v = source.v
    repeat(quarterTurns.mod(QUARTER_TURNS)) {
        val turned = 1f - v to u
        u = turned.first
        v = turned.second
    }
    if (flipH) u = 1f - u
    if (flipV) v = 1f - v
    return PicturePoint((u - crop.left) / crop.width, (v - crop.top) / crop.height)
}

/** The time in [clip]'s source file of the frame shown at project time [atUs] (at the clip's speed and direction, P4-09, P4-10); 0 for a photo. */
fun sourceTimeOf(clip: MediaClip, atUs: Long): Long =
    if (clip.source.kind == MediaKind.IMAGE) 0L
    else clip.sourceTimeAt(atUs - clip.startUs)

private fun Project.overlayPicturePoint(clip: MediaClip, atUs: Long, canvas: PixelSize, x: Float, y: Float): PicturePoint? {
    val transform = lookOf(clip.id, atUs)?.transform ?: clip.transform
    val box = overlayBoxAtScaleOne(clip, canvas)
    val width = box.width * transform.scale
    val height = box.height * transform.scale
    if (width <= 0f || height <= 0f) return null
    val dx = x - transform.centerX * canvas.widthPx
    val dy = y - transform.centerY * canvas.heightPx
    // The turn is clockwise on screen (y down): undo it to land in the picture's own axes.
    val radians = transform.rotationDegrees * DEGREES_TO_RADIANS
    val localX = dx * cos(radians) + dy * sin(radians)
    val localY = -dx * sin(radians) + dy * cos(radians)
    return PicturePoint(localX / width + HALF, localY / height + HALF)
}

private fun mainPicturePoint(picture: PixelSize, canvas: PixelSize, stageX: Float, stageY: Float, framing: Transform, fit: FrameFit): PicturePoint {
    // Undo the framing first (the clip's move, size and turn about the frame's center, P4-16), then the clip's own Fit or Fill.
    val dx = stageX - framing.centerX * canvas.widthPx
    val dy = stageY - framing.centerY * canvas.heightPx
    val radians = framing.rotationDegrees * DEGREES_TO_RADIANS
    val x = canvas.widthPx / 2f + (dx * cos(radians) + dy * sin(radians)) / framing.scale
    val y = canvas.heightPx / 2f + (-dx * sin(radians) + dy * cos(radians)) / framing.scale
    val scale = mainPictureScale(picture, canvas, fit)
    val width = picture.widthPx * scale
    val height = picture.heightPx * scale
    return PicturePoint((x - (canvas.widthPx - width) / 2) / width, (y - (canvas.heightPx - height) / 2) / height)
}

/** Canvas pixels per picture pixel of a main clip at framing scale 1: Fill covers the canvas, Fit fits inside it. */
internal fun mainPictureScale(picture: PixelSize, canvas: PixelSize, fit: FrameFit): Float {
    val across = canvas.widthPx.toFloat() / picture.widthPx
    val down = canvas.heightPx.toFloat() / picture.heightPx
    return if (fit == FrameFit.FILL || hasSameShape(picture, canvas)) max(across, down) else min(across, down)
}

private const val QUARTER_TURNS = 4
private const val BRUSH_MARGIN = 0.1f
private const val HALF = 0.5f
private const val DEGREES_TO_RADIANS = (kotlin.math.PI / 180.0).toFloat()
