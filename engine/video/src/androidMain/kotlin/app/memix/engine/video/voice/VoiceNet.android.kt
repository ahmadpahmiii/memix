package app.memix.engine.video.voice

// Four at a time, all of one array: a loop Android's compiler turns into the processor's own four-at-once instructions.
internal actual fun addWeighted(to: FloatArray, toAt: Int, from: FloatArray, at: IntArray, weights: FloatArray, terms: Int, count: Int) {
    var term = 0
    while (term + 3 < terms) {
        addFour(to, toAt, from, at[term], weights[term], at[term + 1], weights[term + 1], at[term + 2], weights[term + 2], at[term + 3], weights[term + 3], count)
        term += 4
    }
    while (term < terms) addFour(to, toAt, from, at[term], weights[term++], 0, 0f, 0, 0f, 0, 0f, count)
}

private fun addFour(to: FloatArray, toAt: Int, from: FloatArray, a: Int, wa: Float, b: Int, wb: Float, c: Int, wc: Float, d: Int, wd: Float, count: Int) {
    for (i in 0 until count) to[toAt + i] += from[a + i] * wa + from[b + i] * wb + from[c + i] * wc + from[d + i] * wd
}
