package app.memix.engine.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Stroke
import app.memix.core.model.project.StrokeMode
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The brush strokes of a cut-out as one picture (P4-13b, spec → How it is cut: Strokes): drawn once, in the file's own picture, in the order they were made, so the
 * shader forces the cut in every frame of the clip. Each pixel holds the last state painted there (white restores, black erases) with its coverage as alpha, which the
 * shader reads as "force the cut to this by that much". Strokes are vectors, so this picture is made at a fixed size and looks the same at any output size.
 */
internal object CutOutStrokes {
    /** The picture's longer side in pixels: the brush edge is soft to within a pixel of this, about a thousandth of the picture. */
    private const val LONG_SIDE_PX = 1024
    private const val UNITS_PER_LONG_SIDE = 1000f

    /** The strokes of a picture [frame] pixels in size. The caller recycles the bitmap once it is uploaded. */
    fun draw(strokes: List<Stroke>, frame: PixelSize): Bitmap {
        val longer = max(frame.widthPx, frame.heightPx).toFloat()
        val scale = LONG_SIDE_PX / longer
        val width = max(1, (frame.widthPx * scale).roundToInt())
        val height = max(1, (frame.heightPx * scale).roundToInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path()
        for (stroke in strokes) drawStroke(canvas, paint, path, stroke, width, height, LONG_SIDE_PX.toFloat())
        return bitmap
    }

    private fun drawStroke(canvas: Canvas, paint: Paint, path: Path, stroke: Stroke, width: Int, height: Int, longPx: Float) {
        if (stroke.pointCount == 0) return
        paint.color = if (stroke.mode == StrokeMode.ERASE) ERASE_COLOR else RESTORE_COLOR
        val brush = stroke.widthS * longPx
        fun x(index: Int) = width / 2f + stroke.points[index * 2] / UNITS_PER_LONG_SIDE * longPx
        fun y(index: Int) = height / 2f + stroke.points[index * 2 + 1] / UNITS_PER_LONG_SIDE * longPx
        if (stroke.pointCount == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(x(0), y(0), brush / 2f, paint)
            return
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = brush
        path.rewind()
        path.moveTo(x(0), y(0))
        for (index in 1 until stroke.pointCount) path.lineTo(x(index), y(index))
        canvas.drawPath(path, paint)
    }

    // Erase paints black, restore white: with the coverage as alpha, the shader reads red over alpha as the state painted.
    private const val ERASE_COLOR = 0xFF000000.toInt()
    private const val RESTORE_COLOR = 0xFFFFFFFF.toInt()
}
