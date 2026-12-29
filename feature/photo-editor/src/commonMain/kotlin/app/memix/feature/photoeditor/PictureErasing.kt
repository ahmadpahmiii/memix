package app.memix.feature.photoeditor

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.memix.core.domain.image.PictureFill
import app.memix.core.model.project.DrawCatalog
import app.memix.core.model.project.Stroke
import app.memix.core.ui.scene.drawRefineStroke
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** A rectangle of a picture and the pixels to put there (L-16): [swapWith] puts them in and keeps the ones that were there, so the same call undoes it. */
internal class PicturePatch(private val left: Int, private val top: Int, private val width: Int, private val pixels: IntArray) {
    val pixelCount: Int get() = pixels.size

    fun swapWith(picture: IntArray, pictureWidth: Int) {
        for (at in pixels.indices) {
            val same = (top + at / width) * pictureWidth + left + at % width
            pixels[at] = picture[same].also { picture[same] = pixels[at] }
        }
    }
}

/**
 * What the picture ([pixels], ARGB, [width] by [height]) looks like where [strokes] cover it once the thing under them is gone (L-16): filled from the picture around it.
 * Null when they leave too little of the picture. Off the main thread; cancellable.
 */
internal suspend fun erasedPatch(pixels: IntArray, width: Int, height: Int, strokes: List<Stroke>): PicturePatch? = withContext(Dispatchers.Default) {
    val longSide = max(width, height)
    val unit = longSide / DrawCatalog.UNITS_PER_S
    fun edges(axis: Int, middle: Float) = strokes.flatMap { stroke -> (0 until stroke.pointCount).flatMap { listOf(-1, 1).map { side -> middle + stroke.points[2 * it + axis] * unit + side * stroke.widthS * longSide / 2f } } }
    val across = edges(0, width / 2f)
    val down = edges(1, height / 2f)
    if (across.isEmpty()) return@withContext null
    val room = max(LEAST_ROOM_PX, (max(across.max() - across.min(), down.max() - down.min()) * ROOM).roundToInt())
    // Paint beside the picture leaves a sliver of it here, and nothing in it to fill.
    val left = (across.min().toInt() - room).coerceIn(0, width - 1)
    val top = (down.min().toInt() - room).coerceIn(0, height - 1)
    val partWidth = (across.max().toInt() + room).coerceIn(left + 1, width) - left
    val partHeight = (down.max().toInt() + room).coerceIn(top + 1, height) - top
    val painted = ImageBitmap(partWidth, partHeight)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(painted), Size(partWidth.toFloat(), partHeight.toFloat())) {
        translate(-left.toFloat(), -top.toFloat()) { strokes.forEach { drawRefineStroke(it, width, height) } }
    }
    val paint = IntArray(partWidth * partHeight).also { painted.readPixels(it, 0, 0, partWidth, partHeight, 0, partWidth) }
    val part = IntArray(partWidth * partHeight) { pixels[(top + it / partWidth) * width + left + it % partWidth] }
    PictureFill { !isActive }.fill(part, BooleanArray(paint.size) { paint[it] != 0 }, partWidth, partHeight)?.let { PicturePatch(left, top, partWidth, it) }
}

// How much of the picture around the paint is looked at, as a share of the paint's longer side.
private const val ROOM = 0.75f
private const val LEAST_ROOM_PX = 64
