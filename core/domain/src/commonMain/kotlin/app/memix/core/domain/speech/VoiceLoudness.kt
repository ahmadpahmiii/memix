package app.memix.core.domain.speech

/**
 * How loud the voice in a part of a sound is (L-67), the music taken out: [BANDS] stretches of pitch a row, low to high, then everything there is to hear, voice or not. One row every [ROW_US].
 */
class VoiceLoudness(private val power: FloatArray) {
    val rows: Int = power.size / COLUMNS

    fun of(row: Int, column: Int): Float = power[row * COLUMNS + column]

    companion object {
        /** Where the stretches of pitch begin, and where the last one ends. */
        val EDGES_HZ = listOf(100, 300, 700, 1500, 3000, 4500, 7000, 11025)
        const val BANDS = 7

        /** The column behind the pitches: everything there is to hear. */
        const val ALL = BANDS
        const val COLUMNS = BANDS + 1

        /** 1024 samples of 44,100 a second. */
        const val ROW_US = 1024 * 1_000_000.0 / 44_100
    }
}
