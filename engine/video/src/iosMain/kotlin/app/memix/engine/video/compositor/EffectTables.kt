package app.memix.engine.video.compositor

import app.memix.core.domain.image.EffectNoise
import app.memix.core.domain.image.ImagePipeline
import kotlin.math.ceil
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreImage.CIImage
import platform.CoreImage.kCIFormatR8
import platform.Foundation.NSData
import platform.Foundation.create

/**
 * A one-byte-per-cell table as a Core Image picture the effect kernels read as a lookup (Android's `ByteTexture`): [bytes] uploaded top row first, so a cell's row
 * `y` from the top is at y = [heightCells] - y - 0.5 in the picture, which is how the kernels address it. Read back as a number from 0 to 1 in the red channel, with no
 * colour conversion. [area] is the picture's extent, for the kernels' region of interest.
 */
@OptIn(ExperimentalForeignApi::class)
internal class ByteTable(val widthCells: Int, val heightCells: Int, bytes: ByteArray) {
    // Core Image keeps the data it was given: held here for the picture's life.
    private val data: NSData = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    val image: CIImage = CIImage.imageWithBitmapData(data, widthCells.toULong(), CGSizeMake(widthCells.toDouble(), heightCells.toDouble()), kCIFormatR8, null)
    val area: CValue<CGRect> = CGRectMake(0.0, 0.0, widthCells.toDouble(), heightCells.toDouble())
}

/**
 * The two tables the effects read: the noise table of Static, Film grain and VHS (`EffectNoise.cell`, 256 x 256, repeating; the kernels wrap the cell with `mod`),
 * made once for the app, and Deep-fry's photo-editor grain, one byte per cell of `ImagePipeline.grainOf` (-1 to 1 stored as 0 to 255), made once per frame size.
 */
@OptIn(ExperimentalForeignApi::class)
internal object EffectTables {
    val noise: ByteTable by lazy {
        val size = EffectNoise.TABLE_SIZE
        val bytes = ByteArray(size * size)
        for (y in 0 until size) for (x in 0 until size) bytes[y * size + x] = EffectNoise.cell(x, y).toByte()
        ByteTable(size, size, bytes)
    }

    /** The grain for a frame whose shorter side is [shortSidePx] and whose size is [widthPx] x [heightPx]: a cell or two past the edge too, as the weights reach the neighbour. */
    fun grain(widthPx: Int, heightPx: Int, shortSidePx: Int): ByteTable {
        val cell = ImagePipeline.grainCellPx(shortSidePx.toFloat())
        val cellsAcross = ceil(widthPx / cell).toInt() + GRAIN_MARGIN_CELLS
        val cellsDown = ceil(heightPx / cell).toInt() + GRAIN_MARGIN_CELLS
        val bytes = ByteArray(cellsAcross * cellsDown)
        for (cy in 0 until cellsDown) for (cx in 0 until cellsAcross) {
            bytes[cy * cellsAcross + cx] = ((ImagePipeline.grainOf(cx, cy) + 1f) * 0.5f * BYTE_MAX + 0.5f).toInt().toByte()
        }
        return ByteTable(cellsAcross, cellsDown, bytes)
    }

    private const val GRAIN_MARGIN_CELLS = 3
    private const val BYTE_MAX = 255f
}
