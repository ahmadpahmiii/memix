package app.memix.engine.video.audio

/**
 * The gain of a clip with a linear fade in over its first [fadeInUs] and a linear fade out over its last [fadeOutUs], the same curve as the Android
 * engine's `FadeGains` (which is tied to Media3's gain interface and keeps its own copy: change both together). The fade out reaches 0 a few ms before the
 * clip's planned end ([END_MARGIN_US]) and anything after is silent, so a time stretch that comes out a sample or two short can't leave a click.
 */
internal object FadeCurve {
    /** The gain [timeUs] after the clip starts, in [0, 1]; [clipLengthUs] is the clip's whole length on the timeline, before the end of the video cut it. */
    fun gainAt(timeUs: Long, fadeInUs: Long, fadeOutUs: Long, clipLengthUs: Long): Float {
        val rampEndUs = clipLengthUs - minOf(END_MARGIN_US, fadeOutUs / 2)
        return when {
            fadeInUs > 0 && timeUs < fadeInUs -> (timeUs / fadeInUs.toDouble()).toFloat()
            fadeOutUs > 0 && timeUs >= clipLengthUs - fadeOutUs ->
                ((rampEndUs - timeUs) / (rampEndUs - (clipLengthUs - fadeOutUs)).toDouble()).toFloat().coerceIn(0f, 1f)
            else -> 1f
        }
    }

    private const val END_MARGIN_US = 5_000L
}
