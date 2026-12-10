package app.memix.engine.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.PixelSize
import kotlin.math.max

/**
 * The transparency pattern of the cut-out view (P4-13, spec → View), drawn once per frame size: two grays in cells that are [CutOutVideoCatalog.CHECKER_CELLS_ACROSS]
 * across the frame's shorter side, about the 12 dp cells of the photo cut-out screen on a phone. The grays are content values of the spec (the canvas and
 * surface-raised grays), not chrome.
 */
internal object CheckerboardPicture {
    fun of(frame: PixelSize): Bitmap {
        val bitmap = Bitmap.createBitmap(frame.widthPx, frame.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cell = max(1, minOf(frame.widthPx, frame.heightPx) / CutOutVideoCatalog.CHECKER_CELLS_ACROSS)
        val paint = Paint()
        var row = 0
        var y = 0
        while (y < frame.heightPx) {
            var column = 0
            var x = 0
            while (x < frame.widthPx) {
                paint.color = if ((row + column) % 2 == 0) CutOutVideoCatalog.CHECKER_DARK_ARGB else CutOutVideoCatalog.CHECKER_LIGHT_ARGB
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + cell).toFloat(), (y + cell).toFloat(), paint)
                x += cell
                column++
            }
            y += cell
            row++
        }
        return bitmap
    }
}
