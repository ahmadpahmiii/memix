package app.memix.core.domain.project

import app.memix.core.domain.spot.PictureBox
import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.CensorPlace
import app.memix.core.model.project.ClipCensor
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.geometry
import kotlin.math.min

/*
 * Censors (L-46, spec docs/ux/specs/L-46-censor-that-follows.md): squares that hide a face, a plate or anything else in a clip and follow it. The user places one on the canvas; it is kept
 * in the file's own picture and time, so cutting, moving, speeding up, turning around, cropping or framing the clip later never uncovers what it hides.
 */

/** Whether what is in [clip] can move: not in a photo or a held frame. */
val MediaClip.isMoving: Boolean get() = source.kind == MediaKind.VIDEO && freeze == null

/** [spot] on the canvas as a square of the file's own picture of [clip], at project time [atUs]; null when the picture's size isn't known. */
fun Project.censorSpotOf(clip: MediaClip, atUs: Long, spot: EffectSpot): EffectSpot? {
    val file = clip.source.pixelSize ?: return null
    val box = pictureBoxOf(clip, atUs, spot) ?: return null
    val middle = clip.geometry.toSourcePoint(PicturePoint(box.centerX, box.centerY))
    val crossPx = box.width * clip.geometry.shownSize(file).widthPx
    return EffectSpot(middle.u, middle.v, crossPx / file.shortSidePx)
}

/** The inverse of [censorSpotOf]: where [spot], a square of the file's own picture, is on the canvas. It may be outside it. */
fun Project.canvasSpotOfCensor(clip: MediaClip, atUs: Long, spot: EffectSpot): EffectSpot? {
    val file = clip.source.pixelSize ?: return null
    val shown = clip.geometry.shownSize(file)
    val middle = clip.geometry.toShownPoint(PicturePoint(spot.centerX, spot.centerY))
    val sidePx = spot.size * file.shortSidePx
    return canvasSpotOf(clip, atUs, PictureBox(middle.u, middle.v, sidePx / shown.widthPx, sidePx / shown.heightPx))
}

/** This square of a [picture] as shares of its width and height, as the tracker counts. */
fun EffectSpot.boxIn(picture: PixelSize): PictureBox =
    PictureBox(centerX, centerY, size * picture.shortSidePx / picture.widthPx, size * picture.shortSidePx / picture.heightPx)

/** The inverse of [boxIn]. */
fun PictureBox.spotIn(picture: PixelSize): EffectSpot = EffectSpot(centerX, centerY, width * picture.widthPx / picture.shortSidePx)

/** The project time at which [clip] shows [sourceTimeUs] of its file; the inverse of [sourceTimeOf], held inside the clip. */
fun projectTimeOf(clip: MediaClip, sourceTimeUs: Long): Long {
    val span = if (clip.reversed) clip.trimOutUs - sourceTimeUs else sourceTimeUs - clip.trimInUs
    return clip.startUs + clip.retime.timelineOf(span.coerceAtLeast(0)).coerceIn(0, clip.durationUs - 1)
}

/** Clip [itemId] with a new censor along [path] (places in time order); unchanged when it has [ClipCensor.MAX_PER_CLIP] already. */
fun Project.addCensor(itemId: String, censorId: String, mode: CensorMode, path: List<CensorPlace>): Project = withCensors(itemId) { censors ->
    if (path.isEmpty() || censors.size >= ClipCensor.MAX_PER_CLIP) censors else censors + ClipCensor(censorId, mode, path.drawnPath())
}

fun Project.setClipCensorMode(itemId: String, censorId: String, mode: CensorMode): Project =
    withCensors(itemId) { censors -> censors.map { if (it.id == censorId) it.copy(mode = mode) else it } }

/** Censor [censorId] along [path] for the stretch of the file that [path] covers and [replaced] says; where it was before and after that stays. */
fun Project.moveCensor(itemId: String, censorId: String, replaced: LongRange, path: List<CensorPlace>): Project = withCensors(itemId) { censors ->
    censors.map { censor -> if (censor.id == censorId && path.isNotEmpty()) censor.copy(path = censor.path.with(path.drawnPath(), replaced)) else censor }
}

fun Project.removeCensor(itemId: String, censorId: String): Project = withCensors(itemId) { censors -> censors.filterNot { it.id == censorId } }

private fun List<CensorPlace>.with(path: List<CensorPlace>, replaced: LongRange): List<CensorPlace> {
    val before = filter { it.timeUs < replaced.first }
    val after = filter { it.timeUs > replaced.last }
    return before + path + after
}

// Smoothed and thinned as a followed sticker's path is; a square that stands still keeps one place.
private fun List<CensorPlace>.drawnPath(): List<CensorPlace> {
    if (size < 2) return this
    return thinned(smoothed(map { SpotAt(it.timeUs, it.spot) }), MAX_PLACES).map { CensorPlace(it.timeUs, it.spot) }
}

private fun Project.withCensors(itemId: String, change: (List<ClipCensor>) -> List<ClipCensor>): Project {
    val clip = keyableClip(itemId) ?: return this
    val censors = change(clip.censors)
    if (censors == clip.censors) return this
    val track = findItem(itemId)?.track ?: return this
    return replaceTrack(track.copy(items = track.items.map { if (it.id == itemId) clip.copy(censors = censors) else it }))
}

internal val PixelSize.shortSidePx: Int get() = min(widthPx, heightPx)

/** Enough for a minute of someone who never stands still. */
private const val MAX_PLACES = 200
