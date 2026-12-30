package app.memix.engine.segmentation

import app.memix.core.domain.spot.PictureBox
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/** A square cut from a picture, in pixels. */
internal data class SquarePart(val left: Int, val top: Int, val side: Int)

/**
 * The overlapping squares a wide or tall picture is also looked at in: the face model sees everything as 128 x 128, so in a wide picture a person standing back is too small for it. A face up to
 * half as high as the picture is whole in one of them. None for a picture that is nearly square.
 */
internal fun squarePartsOf(width: Int, height: Int): List<SquarePart> {
    val side = min(width, height)
    val spare = abs(width - height)
    if (side == 0 || spare < side * NEARLY_SQUARE) return emptyList()
    val steps = ceil(spare / (side * MOST_STEP)).toInt().coerceAtMost(MOST_STEPS)
    return (0..steps).map { step ->
        val at = spare * step / steps
        if (width > height) SquarePart(at, 0, side) else SquarePart(0, at, side)
    }
}

/** [faces] found in the whole picture and its parts, each face once, biggest first: what two parts share is found twice, and a part's edge cuts a face to a smaller one. */
internal fun eachOnce(faces: List<PictureBox>): List<PictureBox> = faces.sortedByDescending { it.width * it.height }.fold(emptyList()) { kept, face ->
    if (kept.any { abs(it.centerX - face.centerX) < it.width / 2 && abs(it.centerY - face.centerY) < it.height / 2 }) kept else kept + face
}

private const val NEARLY_SQUARE = 0.2f

/** As a share of the side. */
private const val MOST_STEP = 0.5f
private const val MOST_STEPS = 5
