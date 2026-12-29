package app.memix.core.domain.project

import app.memix.core.model.project.BodyEffect
import app.memix.core.model.project.BodyEffectCatalog
import app.memix.core.model.project.CutOutCatalog
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.DrawCatalog
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.StrokeMode
import app.memix.core.model.project.VideoCutOut

/*
 * Video background removal edits (P4-13, spec docs/ux/specs/P4-13-video-background-removal.md → Model needs). Pure; the editor records each returned
 * project as one undo step. The project keeps only the settings: the cut itself is cached per source frame outside it. Length-neutral: nothing moves.
 */

/** The video clip [itemId] on the main track or an overlay layer that can have its background removed; null for a photo, a freeze frame and anything else. */
fun Project.cutOutClip(itemId: String): MediaClip? = speedClip(itemId)

/** Why a cut-out can't start. */
enum class CutOutRefusal {
    /** The trimmed source is over [CutOutVideoCatalog.MAX_SOURCE_US]: "Background removal works on up to 60 seconds. Trim the clip first." */
    TOO_LONG,
}

/** What stops a cut-out from starting on clip [itemId]; null when it can. */
fun Project.cutOutRefusal(itemId: String): CutOutRefusal? {
    val clip = cutOutClip(itemId) ?: return null
    return if (clip.cutOut == null && clip.sourceSpanUs > CutOutVideoCatalog.MAX_SOURCE_US) CutOutRefusal.TOO_LONG else null
}

/** Takes the background of clip [itemId] away; this project when the clip can't lose it, has lost it already or is too long. A body effect stays, unless it was about the background. */
fun Project.startClipCutOut(itemId: String): Project {
    val current = (cutOutClip(itemId) ?: return this).cutOut
    if (current?.keepsBackground == false || cutOutRefusal(itemId) != null) return this
    val next = current?.copy(keepsBackground = false, body = current.body?.takeUnless { BodyEffectCatalog.needsBackground(it.id) }) ?: VideoCutOut()
    return replaceCutOutClip(itemId) { it.copy(cutOut = next) }
}

/** Gives clip [itemId] its background back; a body effect stays. */
fun Project.restoreClipBackground(itemId: String): Project {
    val current = cutOutClip(itemId)?.cutOut?.takeUnless { it.keepsBackground } ?: return this
    return replaceCutOutClip(itemId) { it.copy(cutOut = if (current.body == null) null else current.copy(keepsBackground = true)) }
}

/** Draws [effect] around the person in clip [itemId] (L-54), whose background stays as it is, there or gone; this project when the clip can't be cut. */
fun Project.setBodyEffect(itemId: String, effect: BodyEffect): Project {
    val current = (cutOutClip(itemId) ?: return this).cutOut
    if (cutOutRefusal(itemId) != null) return this
    val next = CutOutVideoCatalog.clean((current ?: VideoCutOut(keepsBackground = true)).copy(body = effect))
    return if (next == current) this else replaceCutOutClip(itemId) { it.copy(cutOut = next) }
}

/** Takes the body effect off clip [itemId]; a removed background stays removed. */
fun Project.removeBodyEffect(itemId: String): Project {
    val current = cutOutClip(itemId)?.cutOut?.takeIf { it.body != null } ?: return this
    return replaceCutOutClip(itemId) { it.copy(cutOut = if (current.keepsBackground) null else current.copy(body = null)) }
}

/** Takes the whole cut-out off clip [itemId], a body effect with it; this project when it has none. The picture is whole again; the cached cut stays for a later try. */
fun Project.removeClipCutOut(itemId: String): Project {
    if (cutOutClip(itemId)?.cutOut == null) return this
    return replaceCutOutClip(itemId) { it.copy(cutOut = null) }
}

/** Sets the edge settings of clip [itemId]'s cut-out (held to their ranges); this project when there is no cut-out or nothing changes. */
fun Project.setClipCutOutEdges(itemId: String, softness: Float, edgeSize: Int, steady: Float): Project {
    val current = cutOutClip(itemId)?.cutOut ?: return this
    val next = CutOutVideoCatalog.clean(current.copy(softness = softness, edgeSize = edgeSize, steady = steady))
    if (next == current) return this
    return replaceCutOutClip(itemId) { it.copy(cutOut = next) }
}

/** Every video clip, main and overlay, that has a cut-out. */
fun Project.cutOutClips(): List<MediaClip> =
    video?.tracks.orEmpty().flatMap { track -> track.items.filterIsInstance<MediaClip>() }.filter { it.cutOut != null && it.freeze == null }

private fun Project.replaceCutOutClip(itemId: String, change: (MediaClip) -> MediaClip): Project {
    val (track, _) = findItem(itemId) ?: return this
    return replaceTrack(track.copy(items = track.items.map { if (it.id == itemId && it is MediaClip) change(it) else it }))
}

/** What became of a finished brush path: all of it kept, kept up to the point cap ([CutOutVideoCatalog.MAX_STROKE_POINTS]), or dropped because the cap was reached already. */
enum class CutOutPathAdd { WHOLE, CUT_OFF, NOTHING }

/** The project after a brush path and what became of the path. */
data class CutOutPathResult(val project: Project, val outcome: CutOutPathAdd)

/**
 * Adds one brush stroke to clip [itemId]'s cut-out (spec P4-13 → Brush tab): a finished finger path ([count] points of [xs] and [ys], fractions of the file's own picture's
 * longer side from its center, so the stroke covers the same place in every frame) as a stroke of brush size [sizeIndex] (`CutOutCatalog.BRUSH_SIZES`) that hides ([erasing])
 * or restores. Simplified like a photo's stroke and cut off at the clip's point cap. This project when the clip has no cut-out.
 */
fun Project.addClipCutOutPath(itemId: String, erasing: Boolean, sizeIndex: Int, xs: FloatArray, ys: FloatArray, count: Int): CutOutPathResult {
    val current = cutOutClip(itemId)?.cutOut ?: return CutOutPathResult(this, CutOutPathAdd.NOTHING)
    val used = current.strokes.sumOf { it.pointCount }
    val room = (CutOutVideoCatalog.MAX_STROKE_POINTS - used).coerceAtLeast(0)
    val points = DrawCatalog.simplify(xs, ys, count)
    val stroke = DrawCatalog.strokeOf(
        mode = if (erasing) StrokeMode.ERASE else StrokeMode.DRAW,
        color = null,
        widthS = CutOutCatalog.BRUSH_SIZES[sizeIndex.coerceIn(CutOutCatalog.BRUSH_SIZES.indices)],
        points = points,
        maxPoints = room,
    )
    if (stroke.pointCount == 0) return CutOutPathResult(this, CutOutPathAdd.NOTHING)
    val next = replaceCutOutClip(itemId) { it.copy(cutOut = current.copy(strokes = current.strokes + stroke)) }
    val outcome = if (points.xs.size > room && stroke.pointCount == room) CutOutPathAdd.CUT_OFF else CutOutPathAdd.WHOLE
    return CutOutPathResult(next, outcome)
}

/** A brush point in the units strokes are stored in: fractions of the picture's longer side from its center. */
data class BrushUnits(val x: Float, val y: Float)

/**
 * Where the stage point ([canvasFx], [canvasFy]) lands for a stroke of clip [itemId] at project time [atUs] ([alone] is the panel's Checkerboard view), or null when the
 * clip's picture size isn't known.
 */
fun Project.cutOutBrushUnits(itemId: String, atUs: Long, alone: Boolean, canvasFx: Float, canvasFy: Float): BrushUnits? {
    val picture = cutOutClip(itemId)?.source?.pixelSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 } ?: return null
    val point = brushPointAt(itemId, atUs, alone, canvasFx, canvasFy) ?: return null
    val longer = maxOf(picture.widthPx, picture.heightPx).toFloat()
    return BrushUnits((point.u - 0.5f) * picture.widthPx / longer, (point.v - 0.5f) * picture.heightPx / longer)
}
