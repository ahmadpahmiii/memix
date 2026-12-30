package app.memix.engine.video.sharp

import app.memix.core.domain.image.PictureSharpener
import app.memix.engine.video.voice.addWeighted
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import memix.engine.video.generated.resources.Res

/** [PictureSharpener] with Memix's own network, the same on both phones (L-69). */
internal class NetPictureSharpener : PictureSharpener {
    override suspend fun enlarge(pixels: IntArray, width: Int, height: Int, factor: Int, onProgress: (Float) -> Unit): IntArray =
        SharpNet(Res.readBytes("files/sharp_net.bin")).enlarge(pixels, width, height, factor, WORKERS, onProgress)

    private companion object {
        const val WORKERS = 4
    }
}

/**
 * The network behind "Make HD" (L-69): ten layers of 32 pictures and a last one, each looking at three by three neighbors, that say what to add to a pixel to get the sixteen it should have been.
 * Memix trained it itself (engine/video/licenses/sharp_net.md) to undo what happens to a meme: made small, saved as a JPEG, sent on, saved again.
 *
 * The picture is done in squares of [TILE] pixels with a margin of what the layers look at, so it takes the same memory (about 35 MB) for every size.
 */
internal class SharpNet(file: ByteArray) {
    private class Layer(val inputs: Int, val outputs: Int, val bias: FloatArray, val weights: FloatArray)

    private val layers = read(file)
    private val margin = layers.size

    suspend fun enlarge(pixels: IntArray, width: Int, height: Int, factor: Int, workers: Int, onProgress: (Float) -> Unit): IntArray = coroutineScope {
        val made = IntArray(width * factor * height * factor)
        val spare = Channel<Work>(workers)
        repeat(workers) { spare.send(Work()) }
        val tiles = (0 until height step TILE).flatMap { top -> (0 until width step TILE).map { left -> left to top } }.map { (left, top) ->
            async(Dispatchers.Default) {
                val work = spare.receive()
                val columns = min(TILE, width - left) + 2 * margin
                val rows = min(TILE, height - top) + 2 * margin
                work.read(pixels, width, height, left - margin, top - margin, columns, rows)
                for (at in layers.indices) work.run(layers[at], at + 1, columns, rows, isLast = at == layers.lastIndex)
                write(work.from, columns, rows, pixels, width, left, top, factor, made)
                spare.send(work)
            }
        }
        tiles.forEachIndexed { at, tile ->
            tile.await()
            onProgress((at + 1f) / tiles.size)
        }
        made
    }

    /** What one thread works in. */
    private inner class Work {
        var from = FloatArray(MOST_PICTURES * (TILE + 2 * margin) * (TILE + 2 * margin))
        private var to = FloatArray(from.size)
        private val at = IntArray(MOST_PICTURES * NEIGHBORS)
        private val weights = FloatArray(at.size)

        /** Past the edge of the picture its last pixel goes on. */
        fun read(pixels: IntArray, width: Int, height: Int, left: Int, top: Int, columns: Int, rows: Int) {
            for (row in 0 until rows) for (column in 0 until columns) {
                val pixel = pixels[(top + row).coerceIn(0, height - 1) * width + (left + column).coerceIn(0, width - 1)]
                for (color in 0 until COLORS) from[(color * rows + row) * columns + column] = (pixel shr (16 - 8 * color) and 0xFF) / 255f - 0.5f
            }
        }

        /** One layer. Its outermost [edge] rows and columns hold nothing of use, one more with every layer; the margin is as wide as that. */
        fun run(layer: Layer, edge: Int, columns: Int, rows: Int, isLast: Boolean) {
            val size = columns * rows
            for (output in 0 until layer.outputs) {
                layer.weights.copyInto(weights, 0, output * layer.inputs * NEIGHBORS, (output + 1) * layer.inputs * NEIGHBORS)
                for (row in edge until rows - edge step ROWS_AT_ONCE) {
                    val count = min(ROWS_AT_ONCE, rows - edge - row) * columns - 2
                    var term = 0
                    for (input in 0 until layer.inputs) for (down in -1..1) for (along in -1..1) at[term++] = input * size + (row + down) * columns + 1 + along
                    val start = output * size + row * columns + 1
                    to.fill(layer.bias[output], start, start + count)
                    addWeighted(to, start, from, at, weights, term, count)
                    if (!isLast) for (i in start until start + count) to[i] = max(to[i], to[i] * LEAK)
                }
            }
            from = to.also { to = from }
        }
    }

    // What the last layer says is added to the pixel it is about: sixteen new pixels, or four that are the mean of four each.
    private fun write(added: FloatArray, columns: Int, rows: Int, pixels: IntArray, width: Int, left: Int, top: Int, factor: Int, made: IntArray) {
        val size = columns * rows
        val part = SIDE / factor
        for (row in 0 until rows - 2 * margin) for (column in 0 until columns - 2 * margin) {
            val old = pixels[(top + row) * width + left + column]
            val at = (row + margin) * columns + column + margin
            for (down in 0 until factor) for (along in 0 until factor) {
                var pixel = 255 shl 24
                for (color in 0 until COLORS) {
                    var sum = 0f
                    for (y in 0 until part) for (x in 0 until part) sum += added[(((down * part + y) * SIDE + along * part + x) * COLORS + color) * size + at]
                    val shift = 16 - 8 * color
                    pixel = pixel or (((old shr shift and 0xFF) + sum / (part * part) * 255f + 0.5f).toInt().coerceIn(0, 255) shl shift)
                }
                made[((top + row) * factor + down) * width * factor + (left + column) * factor + along] = pixel
            }
        }
    }

    private companion object {
        const val TILE = 128
        const val ROWS_AT_ONCE = 8
        const val COLORS = 3
        const val NEIGHBORS = 9
        const val LEAK = 0.1f

        /** One pixel becomes this many in each direction. */
        const val SIDE = 4

        /** The last layer's: sixteen pixels of three colors. */
        const val MOST_PICTURES = SIDE * SIDE * COLORS

        /** Little-endian; for each layer its inputs and outputs, then for each output what one step of its weights is worth and its bias, then the weights, one byte each. */
        fun read(file: ByteArray): List<Layer> {
            var at = 0
            fun int(): Int = (0 until 4).sumOf { (file[at++].toInt() and 0xFF) shl (8 * it) }
            fun float() = Float.fromBits(int())
            return buildList {
                while (at < file.size) {
                    val inputs = int()
                    val outputs = int()
                    val step = FloatArray(outputs) { float() }
                    val bias = FloatArray(outputs) { float() }
                    add(Layer(inputs, outputs, bias, FloatArray(outputs * inputs * NEIGHBORS) { file[at++] * step[it / (inputs * NEIGHBORS)] }))
                }
            }
        }
    }
}
