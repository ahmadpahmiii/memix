package app.memix.engine.photo.gif

/**
 * A small map from a 24-bit color to an int, open-addressed on primitive arrays so a pixel lookup never boxes an `Int`. Holds up to [MAX_ENTRIES] colors (the palette's size);
 * a color is never negative, so -1 marks an empty slot and "absent". Not thread-safe.
 */
internal class ColorIndex {
    private val keys = IntArray(CAPACITY) { EMPTY }
    private val values = IntArray(CAPACITY)

    /** How many colors are in. */
    var size = 0
        private set

    /** Sets [color] to [value]; the caller keeps [size] within [MAX_ENTRIES]. */
    fun put(color: Int, value: Int) {
        var slot = slotOf(color)
        while (keys[slot] != EMPTY && keys[slot] != color) slot = (slot + 1) and (CAPACITY - 1)
        if (keys[slot] == EMPTY) {
            keys[slot] = color
            size++
        }
        values[slot] = value
    }

    /** The value of [color], or -1. */
    operator fun get(color: Int): Int {
        var slot = slotOf(color)
        while (keys[slot] != EMPTY) {
            if (keys[slot] == color) return values[slot]
            slot = (slot + 1) and (CAPACITY - 1)
        }
        return ABSENT
    }

    /** Whether [color] is in (values are never -1). */
    operator fun contains(color: Int): Boolean = get(color) != ABSENT

    /** The colors in, smallest first. */
    fun sortedColors(): IntArray {
        val out = IntArray(size)
        var next = 0
        for (key in keys) if (key != EMPTY) out[next++] = key
        out.sort()
        return out
    }

    private fun slotOf(color: Int): Int = (color * HASH_MULTIPLIER) ushr (32 - CAPACITY_BITS)

    companion object {
        const val ABSENT = -1
        const val MAX_ENTRIES = 256
        private const val EMPTY = -1
        private const val CAPACITY_BITS = 10
        private const val CAPACITY = 1 shl CAPACITY_BITS
        private const val HASH_MULTIPLIER = -1640531535
    }
}
