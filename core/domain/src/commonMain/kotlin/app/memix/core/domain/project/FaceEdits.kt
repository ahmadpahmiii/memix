package app.memix.core.domain.project

import app.memix.core.model.project.CropRect
import app.memix.core.model.project.FaceEdit
import app.memix.core.model.project.FacePart
import app.memix.core.model.project.FaceShape
import app.memix.core.model.project.FunnyFace
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.shownSize
import app.memix.core.model.project.toShown
import app.memix.core.model.project.turnedSize
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * The Face tool's edits (spec docs/ux/specs/L-60-faces.md). Pure functions like every edit.
 */

/** All the faces of a photo with what is changed on them: the [found] ones, a changed one with the lines it was changed with, and any that was changed and isn't found now. */
fun ImageEdit.facesWith(found: List<FaceShape>): List<FaceEdit> {
    val left = faces.toMutableList()
    return found.map { shape -> left.firstOrNull { it.shape.isSameFaceAs(shape) }?.also { left -= it } ?: FaceEdit(shape) } + left
}

/** Whether the middle of [shape] is in the part of a [picture] this edit shows. */
fun ImageEdit.showsFace(shape: FaceShape, picture: PixelSize): Boolean {
    val shown = shownSize(picture)
    val line = toShown(shape.outline, shown.widthPx, shown.heightPx)
    fun isIn(axis: Int, length: Int) = line.filterIndexed { at, _ -> at % 2 == axis }.average() in 0.0..length.toDouble()
    return isIn(0, shown.widthPx) && isIn(1, shown.heightPx)
}

/** This edit with [faces]; those nothing is changed on aren't kept. */
fun ImageEdit.withFaces(faces: List<FaceEdit>): ImageEdit = copy(faces = faces.filter { it.amounts.isNotEmpty() })

/** [change] on face number [chosen], or on all of them for null. */
fun List<FaceEdit>.changing(chosen: Int?, change: (FaceEdit) -> FaceEdit): List<FaceEdit> = mapIndexed { at, face -> if (chosen == null || chosen == at) change(face) else face }

fun FaceEdit.with(part: FacePart, value: Float): FaceEdit = value.coerceIn(part.range).let { copy(amounts = if (it == 0f) amounts - part else amounts + (part to it)) }

/** The shape of [funny] at [strength] (0 to 1) in place of the shape this face has; its retouch stays. */
fun FaceEdit.with(funny: FunnyFace, strength: Float = 1f): FaceEdit = withOwnShape().let { if (strength <= 0f) it else it.copy(amounts = it.amounts + funny.amounts.mapValues { part -> part.value * strength }) }

/** This face with its own shape again; its retouch stays. */
fun FaceEdit.withOwnShape(): FaceEdit = copy(amounts = amounts.filterKeys { !it.movesPicture })

/** This face without its retouch; its shape stays. */
fun FaceEdit.withoutRetouch(): FaceEdit = copy(amounts = amounts.filterKeys { it.movesPicture })

/** Which ready-made face this one has and how strong; null when it has none, or was changed further by hand. */
fun FaceEdit.funny(): Pair<FunnyFace, Float>? {
    val shape = amounts.filterKeys { it.movesPicture }
    return FunnyFace.entries.firstNotNullOfOrNull { funny ->
        val (part, full) = funny.amounts.entries.first()
        val strength = (shape[part] ?: 0f) / full
        (funny to strength).takeIf { strength > 0f && shape.keys == funny.amounts.keys && funny.amounts.all { abs(it.value * strength - (shape[it.key] ?: 0f)) < SAME } }
    }
}

/** This edit's turns and mirrors with a square crop around the face [shape] of a [picture], hair and chin in it: what a tile of the panel shows. */
fun ImageEdit.aroundFace(shape: FaceShape, picture: PixelSize): ImageEdit {
    val whole = geometryOnly.copy(straighten = 0f, crop = CropRect.Full)
    val frame = turnedSize(picture)
    val line = whole.toShown(shape.outline, frame.widthPx, frame.heightPx)
    val across = line.filterIndexed { at, _ -> at % 2 == 0 }
    val down = line.filterIndexed { at, _ -> at % 2 != 0 }
    if (across.isEmpty()) return whole
    val side = (max(across.max() - across.min(), down.max() - down.min()) * TILE_ROOM).coerceIn(1f, min(frame.widthPx, frame.heightPx).toFloat())
    val left = ((across.min() + across.max() - side) / 2).coerceIn(0f, frame.widthPx - side)
    val top = ((down.min() + down.max() - side) / 2).coerceIn(0f, frame.heightPx - side)
    return whole.copy(crop = CropRect(left / frame.widthPx, top / frame.heightPx, (left + side) / frame.widthPx, (top + side) / frame.heightPx))
}

// Two finds of one face differ by a hair; two faces are at least half a face apart.
private fun FaceShape.isSameFaceAs(other: FaceShape): Boolean {
    fun middle(shape: FaceShape, axis: Int) = shape.outline.filterIndexed { at, _ -> at % 2 == axis }.let { (it.min() + it.max()) / 2 to (it.max() - it.min()) / 2 }
    if (outline.size < 2 || other.outline.size < 2) return false
    return (0..1).all { axis ->
        val (at, reach) = middle(this, axis)
        abs(at - middle(other, axis).first) < reach
    }
}

private const val SAME = 0.005f

/** A tile's side for a face 1 high: the hair above it and a big head made from it still show. */
private const val TILE_ROOM = 1.7f
