package app.memix.core.domain.project

import app.memix.core.domain.spot.PictureBox
import app.memix.core.model.project.Easing
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.canHaveKeyframes
import app.memix.core.model.project.shownSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * A spot (L-30, spec docs/ux/specs/L-30-pick-a-spot.md): a square on the canvas that an effect closes in on, that a sticker or caption follows, or that a censor covers (L-46). This file maps
 * it to the picture of the clip under it and back, and turns a followed path into keyframes.
 */

/** Where a spot was at project time [timeUs]. */
data class SpotAt(val timeUs: Long, val spot: EffectSpot)

/** This spot with its middle on the canvas and its size within [EffectSpot.SIZE_RANGE]. */
fun EffectSpot.insideCanvas(): EffectSpot = EffectSpot(centerX.coerceIn(0f, 1f), centerY.coerceIn(0f, 1f), size.coerceIn(EffectSpot.SIZE_RANGE))

/** The main clip on screen at [atUs], or null in an empty video or past its end. */
fun Project.mainClipAt(atUs: Long): MediaClip? = mainLookClips().firstOrNull { atUs >= it.startUs && atUs < it.startUs + it.durationUs }

/** The square on the canvas around [box], a part of the picture of [clip] as it was filmed at [atUs]; null when the picture's size isn't known. */
fun Project.canvasSpotOf(clip: MediaClip, atUs: Long, box: PictureBox): EffectSpot? {
    val place = placeOf(clip, atUs) ?: return null
    val steady = SteadyPlace.of(this, clip, atUs)
    val middle = PicturePoint(box.centerX, box.centerY).let { steady?.toDrawn(it) ?: it }
    val x = (middle.u - HALF) * place.width
    val y = (middle.v - HALF) * place.height
    val side = max(box.width * place.width, box.height * place.height) * (steady?.growth ?: 1f)
    return EffectSpot(
        centerX = (place.centerX + x * place.cosine - y * place.sine) / canvas.widthPx,
        centerY = (place.centerY + x * place.sine + y * place.cosine) / canvas.heightPx,
        size = side / min(canvas.widthPx, canvas.heightPx),
    )
}

/** The part of the picture of [clip] as filmed at [atUs] that shows under [spot], the inverse of [canvasSpotOf]: it may reach outside the picture. */
fun Project.pictureBoxOf(clip: MediaClip, atUs: Long, spot: EffectSpot): PictureBox? {
    val place = placeOf(clip, atUs) ?: return null
    val x = spot.centerX * canvas.widthPx - place.centerX
    val y = spot.centerY * canvas.heightPx - place.centerY
    val steady = SteadyPlace.of(this, clip, atUs)
    val side = spot.size * min(canvas.widthPx, canvas.heightPx) / (steady?.growth ?: 1f)
    val middle = PicturePoint((x * place.cosine + y * place.sine) / place.width + HALF, (-x * place.sine + y * place.cosine) / place.height + HALF)
    val filmed = steady?.toFilmed(middle) ?: middle
    return PictureBox(
        centerX = filmed.u,
        centerY = filmed.v,
        width = side / place.width,
        height = side / place.height,
    )
}

/**
 * Item [itemId] following [path], a spot's places in time order with one at [atUs]: it keeps the distance from the spot it has at [atUs], and grows and shrinks with it. The path is smoothed and
 * thinned to [KeyframeCatalog.MAX_PER_ITEM] straight keyframes, which replace the ones the item had. Unchanged when the item can't have keyframes or there is nothing to follow.
 */
fun Project.followSpot(itemId: String, atUs: Long, path: List<SpotAt>): Project {
    val (track, item) = findItem(itemId) ?: return this
    val from = path.indexOfFirst { it.timeUs == atUs }
    if (!item.canHaveKeyframes() || path.size < 2 || from < 0) return this
    val smooth = smoothed(path)
    val start = smooth[from].spot
    val look = lookOf(itemId, atUs) ?: return this
    val keyframes = thinned(smooth, KeyframeCatalog.MAX_PER_ITEM).map { (timeUs, spot) ->
        val growth = spot.size / start.size
        val followed = look.copy(
            centerX = spot.centerX + (look.centerX - start.centerX) * growth,
            centerY = spot.centerY + (look.centerY - start.centerY) * growth,
            scale = look.scale * growth,
        )
        Keyframe(timeUs - item.startUs, followed.restrictedTo(item, track), Easing.LINEAR)
    }
    return withKeyframesOf(track, item, keyframes)
}

// The picture of a clip on the canvas, in canvas pixels: its middle, its drawn size and its turn.
private class PicturePlace(val centerX: Float, val centerY: Float, val width: Float, val height: Float, turnDegrees: Float) {
    val cosine = cos(turnDegrees * DEGREES_TO_RADIANS)
    val sine = sin(turnDegrees * DEGREES_TO_RADIANS)
}

private fun Project.placeOf(clip: MediaClip, atUs: Long): PicturePlace? {
    val picture = clip.shownSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 } ?: return null
    val framing = lookOf(clip.id, atUs)?.transform ?: clip.transform
    val canvasSize = PixelSize(canvas.widthPx, canvas.heightPx)
    val isOverlay = findItem(clip.id)?.track?.kind == TrackKind.OVERLAY
    val scale = (if (isOverlay) overlayBoxAtScaleOne(clip, canvasSize).width / picture.widthPx else mainPictureScale(picture, canvasSize, clip.fit)) * framing.scale
    return PicturePlace(framing.centerX * canvas.widthPx, framing.centerY * canvas.heightPx, picture.widthPx * scale, picture.heightPx * scale, framing.rotationDegrees)
}

// Each place averaged with its neighbors: a tracker is right to a fraction of a pixel, which still shows as a tremble on a sticker. Size trembles more, so it takes a wider average.
internal fun smoothed(path: List<SpotAt>): List<SpotAt> = path.mapIndexed { index, at ->
    val near = listOf(path[max(0, index - 1)], at, at, path[min(path.lastIndex, index + 1)])
    val wide = (index - SIZE_REACH..index + SIZE_REACH).map { path[it.coerceIn(0, path.lastIndex)].spot.size }
    at.copy(spot = EffectSpot(near.map { it.spot.centerX }.average().toFloat(), near.map { it.spot.centerY }.average().toFloat(), wide.average().toFloat()))
}

// The fewest places whose straight lines stay within a tolerance of the path (Ramer-Douglas-Peucker); the tolerance grows until at most [most] are left.
internal fun thinned(path: List<SpotAt>, most: Int): List<SpotAt> {
    var tolerance = FIRST_TOLERANCE
    while (true) {
        val kept = bendsOf(path, tolerance)
        if (kept.size <= most) return kept
        tolerance *= TOLERANCE_GROWTH
    }
}

/** The first and last place of [path] and those between whose straight lines would otherwise leave it by more than [tolerance]. */
internal fun bendsOf(path: List<SpotAt>, tolerance: Float): List<SpotAt> {
    val kept = BooleanArray(path.size).also { keepBends(path, 0, path.lastIndex, tolerance, it) }
    return path.filterIndexed { index, _ -> kept[index] }
}

private fun keepBends(path: List<SpotAt>, first: Int, last: Int, tolerance: Float, kept: BooleanArray) {
    kept[first] = true
    kept[last] = true
    if (last - first < 2) return
    val from = path[first]
    val to = path[last]
    var worst = first
    var worstError = 0f
    for (index in first + 1 until last) {
        val at = path[index]
        val share = (at.timeUs - from.timeUs).toFloat() / (to.timeUs - from.timeUs)
        val error = max(
            hypot(at.spot.centerX - mix(from.spot.centerX, to.spot.centerX, share), at.spot.centerY - mix(from.spot.centerY, to.spot.centerY, share)),
            abs(at.spot.size - mix(from.spot.size, to.spot.size, share)),
        )
        if (error > worstError) {
            worstError = error
            worst = index
        }
    }
    if (worstError <= tolerance) return
    keepBends(path, first, worst, tolerance, kept)
    keepBends(path, worst, last, tolerance, kept)
}

private fun mix(from: Float, to: Float, share: Float): Float = from + (to - from) * share

private const val HALF = 0.5f
private const val DEGREES_TO_RADIANS = (PI / 180.0).toFloat()
private const val SIZE_REACH = 2

/** Two pixels of a 1080-pixel frame. */
private const val FIRST_TOLERANCE = 0.002f
private const val TOLERANCE_GROWTH = 1.5f
