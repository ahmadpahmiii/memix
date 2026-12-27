package app.memix.core.domain.image

/**
 * Reads a 3D `.cube` look (Adobe's "Cube LUT Specification 1.0": what Premiere, Resolve and look shops write) into Memix's own table size.
 * The file comes from anywhere, so anything that isn't exactly right is null: a 1D table, a wrong count, a number that isn't one.
 */
internal fun lutOfCube(text: String): Lut? {
    var size = 0
    val low = floatArrayOf(0f, 0f, 0f)
    val high = floatArrayOf(1f, 1f, 1f)
    var values = FloatArray(0)
    var count = 0
    for (raw in text.lineSequence()) {
        // No real line is this long; splitting one that is would fill the memory.
        if (raw.length > MAX_LINE) return null
        val line = raw.substringBefore('#').trim().removePrefix("\uFEFF")
        if (line.isEmpty()) continue
        val words = line.split(' ', '\t').filter { it.isNotEmpty() }
        when (words[0]) {
            "TITLE" -> continue
            "LUT_1D_SIZE" -> return null
            "LUT_3D_SIZE" -> {
                size = words.getOrNull(1)?.toIntOrNull()?.takeIf { it in 2..MAX_CUBE && values.isEmpty() } ?: return null
                values = FloatArray(size * size * size * 3)
            }
            "DOMAIN_MIN" -> colorOf(words.drop(1))?.copyInto(low) ?: return null
            "DOMAIN_MAX" -> colorOf(words.drop(1))?.copyInto(high) ?: return null
            // A keyword we don't know (LUT_3D_INPUT_RANGE and the like) starts with a letter; a color never does.
            else -> if (!words[0][0].isLetter()) {
                val color = colorOf(words) ?: return null
                if (count + 3 > values.size) return null
                color.copyInto(values, count)
                count += 3
            }
        }
    }
    if (size == 0 || count != values.size || (0..2).any { high[it] <= low[it] }) return null
    return Lut(tableOf(values, size, low, high))
}

private fun colorOf(words: List<String>): FloatArray? {
    if (words.size != 3) return null
    return FloatArray(3) { words[it].toFloatOrNull()?.takeIf(Float::isFinite) ?: return null }
}

// The file's grid read at each point of Memix's, between its 8 neighbours; both have red fastest.
private fun tableOf(values: FloatArray, size: Int, low: FloatArray, high: FloatArray): ByteArray {
    val bytes = ByteArray(Lut.SIZE * Lut.SIZE * Lut.SIZE * 3)
    val at = IntArray(3)
    val share = FloatArray(3)
    var out = 0
    for (b in 0 until Lut.SIZE) for (g in 0 until Lut.SIZE) for (r in 0 until Lut.SIZE) {
        for (axis in 0..2) {
            val input = (if (axis == 0) r else if (axis == 1) g else b) / (Lut.SIZE - 1f)
            val place = ((input - low[axis]) / (high[axis] - low[axis])).coerceIn(0f, 1f) * (size - 1)
            at[axis] = minOf(place.toInt(), size - 2)
            share[axis] = place - at[axis]
        }
        for (channel in 0..2) {
            var sum = 0f
            for (corner in 0 until 8) {
                var weight = 1f
                var index = 0
                var stride = 1
                for (axis in 0..2) {
                    val up = corner shr axis and 1
                    weight *= if (up == 1) share[axis] else 1f - share[axis]
                    index += (at[axis] + up) * stride
                    stride *= size
                }
                sum += weight * values[index * 3 + channel]
            }
            bytes[out++] = (sum.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        }
    }
    return bytes
}

/** 65 is the biggest that tools commonly write. */
private const val MAX_CUBE = 65
private const val MAX_LINE = 1_000
