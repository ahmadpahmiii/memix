package app.memix.core.domain.project

import app.memix.core.domain.EditorTool
import app.memix.core.model.project.ClipFrameCatalog
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.model.project.geometry
import app.memix.core.model.project.hasFramingKeyframes
import app.memix.core.model.project.hasShapeOf
import app.memix.core.model.project.normalizedDegrees
import app.memix.core.model.project.withGeometry

/*
 * A clip's crop, quarter turns, mirrors, Fit or Fill and framing (P4-16; spec docs/ux/specs/P4-16-clip-crop-rotate-flip-fit.md → Rules for the
 * other edits). Like every edit, each returns a new Project, or this one unchanged when nothing changes, so the edit session records one undo
 * step or none. The numbers are in ClipFrameCatalog.
 */

/** The main-track or overlay clip [itemId] (the clips a crop applies to), or null. */
fun Project.pictureClip(itemId: String): MediaClip? {
    val (track, item) = findItem(itemId) ?: return null
    return (item as? MediaClip)?.takeIf { track.kind == TrackKind.MAIN_VIDEO || track.kind == TrackKind.OVERLAY }
}

/**
 * Clip [itemId]'s crop, turns and mirrors set to [geometry] (the Crop screen's Done), its color look and everything else kept. Keyframes and
 * framing are about the clip's place, not its picture, so they stay (spec P4-02b → Crop).
 */
fun Project.setClipGeometry(itemId: String, geometry: ClipGeometry): Project {
    val clip = pictureClip(itemId) ?: return this
    val updated = clip.withGeometry(geometry)
    return if (updated == clip) this else replaceClip(updated)
}

/** What a tap on a clip's Fill or Fit tool did. */
sealed interface ClipFitResult {
    /** The clip now has [fit] and its framing is back at the standard place. */
    data class Changed(val project: Project, val fit: FrameFit) : ClipFitResult

    /** The clip is already the canvas's shape (within 1%, after its crop and turn): Fit and Fill look alike, so nothing changed. */
    data object SameShape : ClipFitResult

    /** The clip's keyframes move, size or turn it: switching would silently rewrite every keyframe's look (spec P4-02b → Fit or Fill). */
    data object Keyed : ClipFitResult

    /** There is no such main clip. */
    data object NoClip : ClipFitResult
}

/**
 * Main clip [itemId] switched from Fit to Fill or back, in the same step with its framing put back to the standard place (spec P4-16 D5): its
 * move, size and turn described "a size of the old mode". Only that clip changes. A same-shape clip, and one whose keyframes frame it, explain
 * instead; keys that only carry its volume don't stand in the way.
 */
fun Project.toggleClipFit(itemId: String): ClipFitResult {
    val clip = mainClip(itemId) ?: return ClipFitResult.NoClip
    if (clip.hasFramingKeyframes) return ClipFitResult.Keyed
    if (clip.hasShapeOf(PixelSize(canvas.widthPx, canvas.heightPx))) return ClipFitResult.SameShape
    val fit = if (clip.fit == FrameFit.FIT) FrameFit.FILL else FrameFit.FIT
    return ClipFitResult.Changed(replaceClip(clip.copy(fit = fit, transform = ClipFrameCatalog.STANDARD)), fit)
}

/** Main clip [itemId]'s framing: its center within the canvas, size within [ClipFrameCatalog.SCALE_RANGE], turn within −180°…180°. A keyed clip is edited with [setLookAt]. */
fun Project.setClipTransform(itemId: String, transform: Transform): Project {
    val clip = mainClip(itemId) ?: return this
    val clamped = transform.clampedForClip()
    return if (clip.transform == clamped) this else replaceClip(clip.copy(transform = clamped))
}

/** Main clip [itemId] back at the standard place (100%, no turn, centered), one step. A keyed clip is reset through [setLookAt] instead, so it is unchanged here. */
fun Project.resetClipTransform(itemId: String): Project {
    val clip = mainClip(itemId)?.takeIf { it.keyframes.isEmpty() } ?: return this
    return if (clip.transform == ClipFrameCatalog.STANDARD) this else replaceClip(clip.copy(transform = ClipFrameCatalog.STANDARD))
}

/** The main clips the Canvas panel's every-clip Fit or Fill leaves alone: their keyframes move, size or turn them. */
fun Project.keyedMainClipIds(): List<String> = mainTrack()?.items.orEmpty().filterIsInstance<MediaClip>().filter { it.hasFramingKeyframes }.map { it.id }

/** Within [centerRange] of the canvas, [ClipFrameCatalog.SCALE_RANGE], and −180°…180°. */
fun Transform.clampedForClip(centerRange: ClosedFloatingPointRange<Float> = 0f..1f): Transform = Transform(
    centerX = centerX.coerceIn(centerRange),
    centerY = centerY.coerceIn(centerRange),
    scale = scale.coerceIn(ClipFrameCatalog.SCALE_RANGE),
    rotationDegrees = normalizedDegrees(rotationDegrees),
)

/** The crop, turn and mirror parts of [before] to [after] that differ, as the `tool_use` events one Crop screen visit logs (spec P4-16 → Analytics). */
fun changedClipGeometryTools(before: ClipGeometry, after: ClipGeometry): List<EditorTool> =
    changedGeometryTools(before.toEdit(), after.toEdit()).mapNotNull {
        when (it) {
            EditorTool.CROP -> EditorTool.CROP_CLIP
            EditorTool.ROTATE_IMAGE -> EditorTool.ROTATE_CLIP
            EditorTool.FLIP_IMAGE -> EditorTool.FLIP_CLIP
            else -> null
        }
    }

/** The geometry of clip [itemId], [ClipGeometry.NONE] when it has none or isn't a clip. */
fun Project.clipGeometry(itemId: String): ClipGeometry = pictureClip(itemId)?.geometry ?: ClipGeometry.NONE

private fun Project.replaceClip(clip: MediaClip): Project {
    val (track, _) = findItem(clip.id) ?: return this
    return replaceTrack(track.copy(items = track.items.map { if (it.id == clip.id) clip else it }))
}
