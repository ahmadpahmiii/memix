package app.memix.engine.video.audio

/** A change to a sound that has to hear a little ahead: it holds [delayFrames] back and gives them out at the end, so nothing shifts. Interleaved samples. */
internal interface HeldSound {
    val delayFrames: Int

    /** Changes [frameCount] frames of [samples] in place and returns how many came out: [delayFrames] fewer than went in, in all, after a [reset]. */
    fun process(samples: FloatArray, frameCount: Int): Int

    /** The frames still held back at the end of the stream, into [out] (room for [delayFrames]); returns how many. */
    fun drain(out: FloatArray): Int

    /** Forgets the sound held (a seek); the next frame is number [atFrame] of the stream. */
    fun reset(atFrame: Long = 0)
}
