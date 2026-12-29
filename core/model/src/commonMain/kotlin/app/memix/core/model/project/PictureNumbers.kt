package app.memix.core.model.project

import kotlin.io.encoding.Base64
import kotlin.math.max
import kotlin.math.min

/** Numbers for each picture of a stretch of a video file, found by the file's time: what steadies it (L-58) or turns its eyes (L-68). */
abstract class PictureNumbers {
    /** The time of each picture in the file, µs, rising. */
    protected abstract val timesUs: LongArray

    /** False when only some of the file's pictures have numbers: those between are worked out. */
    protected abstract val hasEveryPicture: Boolean

    /** How many numbers [at] fills. */
    abstract val size: Int

    /** Fills [into] with the numbers [share] of the way from picture [i] to picture [j]; the same one when there is nothing to work out. */
    protected abstract fun mixed(i: Int, j: Int, share: Float, into: FloatArray)

    /** Fills [into] with what changes nothing. */
    protected abstract fun none(into: FloatArray)

    /** Fills [into], [size] big, for the picture of the file shown at [timeUs]. With [isInBetween] it was drawn between two of the file's (L-59), and so are its numbers. */
    fun at(timeUs: Long, into: FloatArray, isInBetween: Boolean = false) {
        if (timesUs.isEmpty()) return none(into)
        val next = firstAfter(timeUs + CLOCK_US)
        val i = max(0, next - 1)
        // A picture shows until the next one: its own numbers count, not those on the way to the next.
        val j = if (hasEveryPicture && !isInBetween) i else min(timesUs.lastIndex, next)
        val share = if (j > i) ((timeUs - timesUs[i]).toFloat() / (timesUs[j] - timesUs[i])).coerceIn(0f, 1f) else 0f
        mixed(i, j, share, into)
    }

    /** When the last picture before [timeUs] of the file ends, as long as the one before it. */
    fun endOfPicturesBefore(timeUs: Long): Long {
        val last = firstAfter(timeUs - 1) - 1
        return if (last < 1) timeUs else 2 * timesUs[last] - timesUs[last - 1]
    }

    // The first picture later than [timeUs]; as many as there are when there is none.
    private fun firstAfter(timeUs: Long): Int {
        var low = 0
        var high = timesUs.size
        while (low < high) {
            val middle = (low + high) / 2
            if (timesUs[middle] <= timeUs) low = middle + 1 else high = middle
        }
        return low
    }

    private companion object {
        /** A picture's time comes back a little early from the rounding of two clocks, and the picture before it would be the wrong one. */
        const val CLOCK_US = 150L
    }
}

/** 16-bit numbers as text in a draft, a row of [each] for every picture, the first of them the time since the picture before (L-58, L-68). */
internal object PictureText {
    private const val TIME_STEP_US = 100L
    private const val UNSIGNED = 0xFFFF
    private const val BYTE = 0xFF

    fun encoded(numbers: ShortArray): String =
        Base64.encode(ByteArray(numbers.size * 2) { at -> (numbers[at / 2].toInt() shr if (at % 2 == 0) 0 else Byte.SIZE_BITS).toByte() })

    /** Text that can't be read back is no picture at all: the clip plays as it was filmed. */
    fun decoded(text: String, each: Int): ShortArray {
        val bytes = try {
            Base64.decode(text)
        } catch (_: IllegalArgumentException) {
            ByteArray(0)
        }
        return ShortArray(bytes.size / (each * 2) * each) { ((bytes[it * 2].toInt() and BYTE) or (bytes[it * 2 + 1].toInt() shl Byte.SIZE_BITS)).toShort() }
    }

    /** Writes the times into the first place of each row; rounding never adds up. */
    fun putTimes(timesUs: List<Long>, fromUs: Long, into: ShortArray, each: Int) {
        var writtenUs = fromUs
        for ((i, timeUs) in timesUs.withIndex()) {
            val step = ((timeUs - writtenUs + TIME_STEP_US / 2) / TIME_STEP_US).coerceIn(0, UNSIGNED.toLong())
            writtenUs += step * TIME_STEP_US
            into[i * each] = step.toShort()
        }
    }

    fun timesIn(numbers: ShortArray, fromUs: Long, each: Int): LongArray {
        var at = fromUs
        return LongArray(numbers.size / each) { i ->
            at += (numbers[i * each].toInt() and UNSIGNED) * TIME_STEP_US
            at
        }
    }
}
