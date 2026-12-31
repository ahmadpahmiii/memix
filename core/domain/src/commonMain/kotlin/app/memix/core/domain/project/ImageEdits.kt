package app.memix.core.domain.project

import app.memix.core.domain.EditorTool
import app.memix.core.model.project.Canvas
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.ImageEffect
import app.memix.core.model.project.AdjustPart
import app.memix.core.model.project.ColorWheels
import app.memix.core.model.project.CropRect
import app.memix.core.model.project.ImageAdjust
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ToneCurves
import app.memix.core.model.project.Transform
import app.memix.core.model.project.flippedAcross
import app.memix.core.model.project.flippedDown
import app.memix.core.model.project.turnedRight
import app.memix.core.model.project.valueOf
import app.memix.core.model.project.with
import kotlin.math.abs
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.isAsPlaced
import app.memix.core.model.project.mainPhoto
import app.memix.core.model.project.placeMainPhoto
import app.memix.core.model.project.shownSize
import app.memix.core.model.project.size
import app.memix.core.model.project.withEdit

/*
 * Image tool edits (spec docs/ux/specs/P2-04-image-tools.md → What a crop does to the layer). Pure functions like every edit.
 */

/** The edit of image layer [layerId], or null when it isn't an image layer or has none. */
fun Project.imageEditOf(layerId: String): ImageEdit? = (layer(layerId) as? ImageLayer)?.edit

/** Image layer [layerId] shows the picture in the new file [path] of [size] pixels, the same one with something erased (L-16): its crop, colors, cut-out and place stay. */
fun Project.setPicture(layerId: String, path: String, size: PixelSize): LayerEdit {
    val old = layer(layerId) as? ImageLayer ?: return LayerEdit.Edited(this)
    if (old.locked) return LayerEdit.Refused(LayerRefusal.LOCKED)
    return LayerEdit.Edited(replaceLayer(layerId) { old.copy(source = old.source.copy(cachedCopyPath = path, pixelSize = size)) })
}

/**
 * Replaces image layer [layerId]'s edit with [edit] (null or a neutral edit removes it). Refused while it's locked; anything
 * but an image layer is left as it is. The layer keeps its transform; its size is recomputed from the new picture shape
 * wherever it is used. The main photo under a format with a picture area, if it was as placed before the edit, is placed again
 * for its new shape (spec P2-04 → What a crop does; P2-02's as-placed rule), and a photo the user had moved stays. A photo
 * alone on a canvas of its own shape takes the canvas along (P6-19), so a crop is saved without bars.
 */
fun Project.setImageEdit(layerId: String, edit: ImageEdit?): LayerEdit {
    val old = layer(layerId) as? ImageLayer ?: return LayerEdit.Edited(this)
    if (old.locked) return LayerEdit.Refused(LayerRefusal.LOCKED)
    val updated = old.withEdit(edit)
    if (updated == old) return LayerEdit.Edited(this)
    canvasFollowing(old, updated)?.let { return LayerEdit.Edited(replaceLayer(layerId) { updated.copy(transform = Transform()) }.copy(canvas = it)) }
    val canvasSize = PixelSize(canvas.widthPx, canvas.heightPx)
    val format = photo?.format
    val replacePlacement = layers().mainPhoto()?.id == layerId && old.source.pixelSize != null && isAsPlaced(old, format, canvasSize)
    val placed = if (replacePlacement) {
        val size = old.source.pixelSize?.let(updated::shownSize)
        if (size != null) updated.copy(transform = placeMainPhoto(format, canvasSize, size)) else updated
    } else {
        updated
    }
    return LayerEdit.Edited(replaceLayer(layerId) { placed })
}

/**
 * The canvas in the new shape of [updated], or null when it keeps its shape: the picture's shape is the same, something else
 * is on the canvas (a layer, a format, a background picture), the user moved the photo, or the canvas isn't the photo's own
 * shape (picked in the Canvas panel, a blank start, a draft cropped before P6-19).
 */
private fun Project.canvasFollowing(old: ImageLayer, updated: ImageLayer): Canvas? {
    val picture = old.source.pixelSize ?: return null
    val before = old.shownSize(picture)
    val after = updated.shownSize(picture)
    if (after == before) return null
    val isAlone = layers().size == 1 && photo?.format == null && canvas.background !is CanvasBackground.Image
    val hasOwnShape = canvas.size() == photoCanvasFor(before).size()
    if (!isAlone || !hasOwnShape || !isAsPlaced(old, format = null, canvas.size())) return null
    return photoCanvasFor(after).copy(background = canvas.background)
}

/**
 * The `tool_use` events for a crop screen's Done: one for each geometry part that changed from [before] to [after]
 * (spec P2-04 → Analytics): `crop` the frame, `rotate_image` a quarter turn, `flip_image` a mirror, `straighten` the angle.
 * A turn or a mirror carries the frame and the angle with the picture, so [before] is first mapped through them: only what
 * differs from that counts (turning a cropped picture is `rotate_image`, not also `crop`).
 */
fun changedGeometryTools(before: ImageEdit, after: ImageEdit): List<EditorTool> {
    val turns = (after.quarterTurns - before.quarterTurns + QUARTER_TURNS) % QUARTER_TURNS
    var carried = before
    repeat(turns) { carried = carried.turnedRight() }
    val flipped = after.flipH != carried.flipH || after.flipV != carried.flipV
    if (after.flipH != carried.flipH) carried = carried.flippedAcross()
    if (after.flipV != carried.flipV) carried = carried.flippedDown()
    return buildList {
        if (!carried.crop.isCloseTo(after.crop)) add(EditorTool.CROP)
        if (turns != 0) add(EditorTool.ROTATE_IMAGE)
        if (flipped) add(EditorTool.FLIP_IMAGE)
        if (abs(carried.straighten - after.straighten) > TOLERANCE) add(EditorTool.STRAIGHTEN)
    }
}

private fun CropRect.isCloseTo(other: CropRect) =
    abs(left - other.left) <= TOLERANCE && abs(top - other.top) <= TOLERANCE && abs(right - other.right) <= TOLERANCE && abs(bottom - other.bottom) <= TOLERANCE

private const val QUARTER_TURNS = 4
private const val TOLERANCE = 1e-3f

/** The color panel's tabs in both editors (spec L-19); Reset acts on the open one. Deep-fry is the photo editor's only. */
enum class EditPhotoTab { FILTERS, ADJUST, COLOR_MIX, CURVE, WHEELS, DEEP_FRY }

/** The event a change of [this] logs. */
val AdjustPart.tool: EditorTool
    get() = when (this) {
        AdjustPart.BRIGHTNESS -> EditorTool.ADJUST_BRIGHTNESS
        AdjustPart.CONTRAST -> EditorTool.ADJUST_CONTRAST
        AdjustPart.HIGHLIGHTS -> EditorTool.ADJUST_HIGHLIGHTS
        AdjustPart.SHADOWS -> EditorTool.ADJUST_SHADOWS
        AdjustPart.WHITES -> EditorTool.ADJUST_WHITES
        AdjustPart.BLACKS -> EditorTool.ADJUST_BLACKS
        AdjustPart.SATURATION -> EditorTool.ADJUST_SATURATION
        AdjustPart.VIBRANCE -> EditorTool.ADJUST_VIBRANCE
        AdjustPart.WARMTH -> EditorTool.ADJUST_WARMTH
        AdjustPart.TINT -> EditorTool.ADJUST_TINT
        AdjustPart.FADE -> EditorTool.ADJUST_FADE
        AdjustPart.SHARPEN -> EditorTool.ADJUST_SHARPEN
        AdjustPart.VIGNETTE -> EditorTool.ADJUST_VIGNETTE
    }

/** The tools whose values differ between [before] and [after], as the events they log. */
fun changedAdjustTools(before: ImageAdjust, after: ImageAdjust): List<EditorTool> = buildList {
    for (part in AdjustPart.entries) if (before.valueOf(part) != after.valueOf(part)) add(part.tool)
    if (before.grade.mix != after.grade.mix) add(EditorTool.COLOR_MIX)
    if (before.grade.curves != after.grade.curves) add(EditorTool.COLOR_CURVE)
    if (before.grade.wheels != after.grade.wheels) add(EditorTool.COLOR_WHEELS)
}

/** [this] with [tab]'s tools at 0; tabs that hold none change nothing. */
fun ImageAdjust.resetTab(tab: EditPhotoTab): ImageAdjust = when (tab) {
    EditPhotoTab.ADJUST -> AdjustPart.entries.fold(this) { adjust, part -> adjust.with(part, 0f) }
    EditPhotoTab.COLOR_MIX -> copy(grade = grade.copy(mix = emptyList()))
    EditPhotoTab.CURVE -> copy(grade = grade.copy(curves = ToneCurves()))
    EditPhotoTab.WHEELS -> copy(grade = grade.copy(wheels = ColorWheels()))
    EditPhotoTab.FILTERS, EditPhotoTab.DEEP_FRY -> this
}

/** [this] edit with [tab]'s part put back to normal: no filter, its color tools 0, or no deep-fry. */
fun ImageEdit.resetTab(tab: EditPhotoTab): ImageEdit = when (tab) {
    EditPhotoTab.FILTERS -> copy(filter = null)
    EditPhotoTab.DEEP_FRY -> copy(deepFry = 0f)
    else -> copy(adjust = adjust.resetTab(tab))
}

/** The tabs with something set on them, by index: they carry a dot, so a change on a tab nobody looks at isn't forgotten. */
fun ImageEdit.changedTabs(): Set<Int> = EditPhotoTab.entries.filter { resetTab(it) != this }.map { it.ordinal }.toSet()

/** The events a tab's Reset logs: one for each part it changed (`filter` with the filter `none`, the `adjust_*` ids, `deep_fry`), and the ones of an effect, of the faces and of the light. */
fun changedColorTools(before: ImageEdit, after: ImageEdit): List<EditorTool> = buildList {
    if (before.filter != after.filter) add(EditorTool.FILTER)
    addAll(changedAdjustTools(before.adjust, after.adjust))
    if (before.deepFry != after.deepFry) add(EditorTool.DEEP_FRY)
    changedEffectTool(before.effect, after.effect)?.let { add(it) }
    if (before.faces != after.faces) add(EditorTool.FACE)
    if (before.light != after.light) add(EditorTool.LIGHT)
}

private fun changedEffectTool(before: ImageEffect?, after: ImageEffect?): EditorTool? = when {
    before == after -> null
    after == null -> EditorTool.EFFECT_DELETE
    before?.id != after.id -> EditorTool.EFFECT_ADD
    before.intensity != after.intensity -> EditorTool.EFFECT_INTENSITY
    else -> EditorTool.EFFECT_SPOT
}

/**
 * [after], a new crop, turn or mirror of this edit of a [picture], with the place of its effect moved along: a bulge stays on the face it was put on (L-62).
 * shortcut: the straighten angle is left out (a few percent of the picture at most), add it when people straighten after placing an effect.
 */
fun ImageEdit.withSpotKept(after: ImageEdit, picture: PixelSize): ImageEdit {
    val effect = after.effect ?: return after
    val spot = effect.spot ?: return after
    val middle = after.frame.toShownPoint(frame.toSourcePoint(PicturePoint(spot.centerX, spot.centerY)))
    val size = spot.size * shownSize(picture).shortSidePx / after.shownSize(picture).shortSidePx
    return after.copy(effect = effect.copy(spot = EffectSpot(middle.u, middle.v, size).insideCanvas()))
}

private val ImageEdit.frame: ClipGeometry get() = ClipGeometry(quarterTurns, flipH, flipV, crop)
