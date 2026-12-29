package app.memix.engine.video.voice

import kotlin.math.exp
import kotlin.math.max
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The network that tells a voice from everything else in a sound (L-61): the voice half of Deezer's Spleeter (docs in engine/video/licenses/voice_net.md), worked out in Kotlin so that both phones
 * run the same one and nothing is uploaded. It reads [FRAMES] stretches of a sound at a time, how loud each of [PITCHES] pitches is on the left and on the right, and says how much of each is voice.
 *
 * It is a U-Net: six layers that each look at five by five neighbors and halve the picture, six that double it again and also see what the first six saw. A layer that halves reads the even and
 * the odd rows and columns apart (four small pictures), and one that doubles writes them apart: then every sum runs over neighbors in memory ([addWeighted]). One instance holds about 45 MB; let go
 * of it when the sound is done.
 */
internal class VoiceNet(file: ByteArray, private val dispatcher: CoroutineDispatcher, private val workers: Int) {
    private val weights = Reader(file)
    private val down = List(LAYERS) { Layer(weights) }
    private val up = List(LAYERS) { Layer(weights) }
    private val lastBias = weights.floats(2)
    private val lastWeights = weights.floats(2 * LAST * LAST)

    // Two buffers take turns as what a layer reads and what it writes; what the way down saw is kept for the way up.
    private val turns = List(2) { FloatArray(Planes.sizeOf(down.first().outputs * PARTS, FRAMES / 4, PITCHES / 4, 1)) }
    private val seen = down.mapIndexed { at, layer -> Planes(layer.outputs, FRAMES shr (at + 1), PITCHES shr (at + 1)) }

    /**
     * [loudnessOf] gives how loud a pitch is at (side 0 or 1, frame, pitch); into [voice] goes how much of it is voice, 0 to 255, the two sides together, frame by frame.
     */
    suspend fun listen(loudnessOf: (side: Int, frame: Int, pitch: Int) -> Float, voice: ByteArray) {
        var read = split(2, FRAMES, PITCHES, turn = 0)
        for (side in 0 until 2) for (frame in 0 until FRAMES) for (pitch in 0 until PITCHES) read.putSplit(side, frame, pitch, loudnessOf(side, frame, pitch))
        for (at in 0 until LAYERS) {
            val next = if (at < LAYERS - 1) split(down[at].outputs, seen[at].rows, seen[at].columns, turn = at + 1) else null
            halve(down[at], read, seen[at], next)
            if (next != null) read = next
        }
        var sources = listOf(seen.last())
        for (at in 0 until LAYERS) {
            val below = sources.first()
            val layer = up[at]
            val isLast = at == LAYERS - 1
            val next = Planes(layer.outputs, below.rows * 2, below.columns * 2, if (isLast) LAST_BORDER else 1, turns[at % 2])
            double(layer, sources, next)
            sources = if (isLast) listOf(next) else listOf(seen[LAYERS - 2 - at], next)
        }
        decide(sources.single(), voice)
    }

    private fun split(pictures: Int, rows: Int, columns: Int, turn: Int) = Planes(pictures * PARTS, rows / 2, columns / 2, 1, turns[turn % 2])

    private suspend fun halve(layer: Layer, from: Planes, to: Planes, next: Planes?) = eachBlock(to.count, to.rows, to.width, 1) { work, output, rows ->
        var terms = 0
        layer.eachWeight(output) { input, row, column, weight ->
            val down = row - 1
            val along = column - 1
            work.at[terms] = from.start(input * PARTS + (down and 1) * 2 + (along and 1), rows.first + (down shr 1)) + (along shr 1)
            work.weights[terms++] = weight
        }
        work.sum(from.values, terms, rows.count() * to.width - 2)
        val bias = layer.bias[output]
        val scale = layer.scale[output]
        val shift = layer.shift[output]
        for (row in rows) {
            val sums = (row - rows.first) * to.width
            val place = to.start(output, row)
            for (column in 0 until to.columns) {
                val value = work.sums[sums + column] + bias
                to.values[place + column] = value
                val even = value * scale + shift
                next?.putSplit(output, row, column, if (even < 0f) even * LEAK else even)
            }
        }
    }

    private suspend fun double(layer: Layer, sources: List<Planes>, to: Planes) {
        val rowsBelow = to.rows / 2
        val width = sources.first().width
        eachBlock(to.count, rowsBelow, width, PARTS) { work, output, rows ->
            val count = rows.count() * width - 2
            for (part in 0 until PARTS) {
                val down = part shr 1
                val along = part and 1
                var firstInput = 0
                for (from in sources) {
                    var terms = 0
                    layer.eachWeight(output, firstInput, from.count) { input, row, column, weight ->
                        // Only every other neighbor lands on this part.
                        if ((down - row + 1) and 1 == 0 && (along - column + 1) and 1 == 0) {
                            work.at[terms] = from.start(input - firstInput, rows.first + ((down - row + 1) shr 1)) + ((along - column + 1) shr 1)
                            work.weights[terms++] = weight
                        }
                    }
                    work.sum(from.values, terms, count, part * work.size, isFirst = firstInput == 0)
                    firstInput += from.count
                }
            }
            val bias = layer.bias[output]
            val scale = layer.scale[output]
            val shift = layer.shift[output]
            for (row in rows) for (down in 0 until 2) {
                val place = to.start(output, row * 2 + down)
                for (along in 0 until 2) {
                    val sums = (down * 2 + along) * work.size + (row - rows.first) * width
                    for (column in 0 until to.columns / 2) to.values[place + column * 2 + along] = max(0f, work.sums[sums + column] + bias) * scale + shift
                }
            }
        }
    }

    private suspend fun decide(from: Planes, voice: ByteArray) = eachBlock(1, from.rows, from.width, 2) { work, _, rows ->
        for (side in 0 until 2) {
            for (at in 0 until LAST * LAST) {
                work.at[at] = from.start(0, rows.first + at / LAST * 2 - LAST_BORDER) + at % LAST * 2 - LAST_BORDER
                work.weights[at] = lastWeights[side * LAST * LAST + at]
            }
            work.sum(from.values, LAST * LAST, rows.count() * from.width - 2 * LAST_BORDER, side * work.size)
        }
        for (row in rows) for (pitch in 0 until PITCHES) {
            val at = (row - rows.first) * from.width + pitch
            val both = share(work.sums[at] + lastBias[0]) + share(work.sums[work.size + at] + lastBias[1])
            voice[row * PITCHES + pitch] = (both * 127.5f + 0.5f).toInt().toByte()
        }
    }

    private fun share(value: Float): Float = 1f / (1f + exp(-value))

    // The work of a layer in small blocks of rows, which stay in the processor's fast memory, on several threads.
    private suspend fun eachBlock(outputs: Int, rows: Int, width: Int, parts: Int, work: (Work, output: Int, rows: IntRange) -> Unit) = coroutineScope {
        val rowsAtOnce = max(1, BLOCK / width)
        val blocks = (rows + rowsAtOnce - 1) / rowsAtOnce
        val units = outputs * blocks
        val jobs = minOf(units, workers * JOBS_EACH)
        for (job in 0 until jobs) launch(dispatcher) {
            val own = Work(max(BLOCK, width), parts)
            for (unit in units * job / jobs until units * (job + 1) / jobs) {
                val first = unit % blocks * rowsAtOnce
                work(own, unit / blocks, first until minOf(first + rowsAtOnce, rows))
            }
        }
    }

    /** What one thread adds up in. */
    private class Work(val size: Int, parts: Int) {
        val sums = FloatArray(size * parts)
        val at = IntArray(MOST_TERMS)
        val weights = FloatArray(MOST_TERMS)

        fun sum(from: FloatArray, terms: Int, count: Int, to: Int = 0, isFirst: Boolean = true) {
            if (isFirst) sums.fill(0f, to, to + count)
            addWeighted(sums, to, from, at, weights, terms, count)
        }
    }

    /** One layer's numbers. The weights stay whole numbers of one byte; [unit] is what one is worth. */
    private class Layer(file: Reader) {
        val inputs = file.int()
        val outputs = file.int()
        private val unit = file.float()
        val bias = file.floats(outputs)
        val scale = file.floats(outputs)
        val shift = file.floats(outputs)
        private val bytes = file.bytes
        private val start = file.skip(outputs * inputs * KERNEL * KERNEL)

        inline fun eachWeight(output: Int, firstInput: Int = 0, inputCount: Int = inputs, use: (input: Int, row: Int, column: Int, weight: Float) -> Unit) {
            for (input in firstInput until firstInput + inputCount) {
                val at = start + (output * inputs + input) * KERNEL * KERNEL
                for (row in 0 until KERNEL) for (column in 0 until KERNEL) use(input, row, column, bytes[at + row * KERNEL + column] * unit)
            }
        }
    }

    /** [count] pictures with an empty border around each, so a neighbor is read without asking whether there is one. */
    private class Planes(val count: Int, val rows: Int, val columns: Int, private val border: Int = 1, val values: FloatArray = FloatArray(sizeOf(count, rows, columns, border))) {
        val width = columns + 2 * border
        private val size = (rows + 2 * border) * width

        init {
            values.fill(0f, 0, count * size)
        }

        fun start(picture: Int, row: Int): Int = picture * size + (row + border) * width + border

        /** Puts a value of a picture twice as large into the one of its four parts that has its row and column. */
        fun putSplit(picture: Int, row: Int, column: Int, value: Float) {
            values[start(picture * PARTS + (row and 1) * 2 + (column and 1), row shr 1) + (column shr 1)] = value
        }

        companion object {
            fun sizeOf(count: Int, rows: Int, columns: Int, border: Int): Int = count * (rows + 2 * border) * (columns + 2 * border)
        }
    }

    /** Reads the file from front to back; numbers are little-endian. */
    private class Reader(val bytes: ByteArray) {
        private var at = 0

        fun int(): Int = (0 until 4).sumOf { (bytes[at++].toInt() and 0xFF) shl (8 * it) }

        fun float(): Float = Float.fromBits(int())

        fun floats(count: Int) = FloatArray(count) { float() }

        fun skip(count: Int): Int = at.also { at += count }
    }

    companion object {
        const val FRAMES = 512
        const val PITCHES = 1024
        private const val LAYERS = 6
        private const val KERNEL = 5
        private const val PARTS = 4
        private const val LEAK = 0.2f
        private const val LAST = 4
        private const val LAST_BORDER = 3
        private const val BLOCK = 2048
        private const val JOBS_EACH = 4

        /** The layer with the most neighbors to add up: 256 pictures, five by five each. */
        private const val MOST_TERMS = 256 * KERNEL * KERNEL + 4
    }
}

/** Adds [terms] stretches of [from], each [count] long and times its weight, to [to] from [toAt] on; the first starts at [at]`[0]`. */
internal expect fun addWeighted(to: FloatArray, toAt: Int, from: FloatArray, at: IntArray, weights: FloatArray, terms: Int, count: Int)
