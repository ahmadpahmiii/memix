package app.memix.engine.video.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Turns some pitches of a sound down: takes the sound apart into short stretches ([SoundFrames]), asks [weigh] how much of each pitch stays, and puts it together again. Interleaved samples, all
 * channels treated alike, the same on every platform.
 *
 * It holds [delayFrames] back, as [PeakLimiter] does. Not thread-safe; one instance per stream; allocates nothing after construction.
 */
internal abstract class PitchGains(protected val frames: SoundFrames, private val channelCount: Int) : HeldSound {
    private val fourier = Fourier(frames.size)
    private val pairs = (channelCount + 1) / 2
    final override val delayFrames: Int = frames.size

    // The last stretch of sound in, by channel, and the one being put together again.
    private val incoming = FloatArray(frames.size * channelCount)
    private val outgoing = FloatArray(frames.size * channelCount)
    private val re = Array(pairs) { FloatArray(frames.size) }
    private val im = Array(pairs) { FloatArray(frames.size) }

    /** How much of each pitch stays in the stretch being looked at, 0 to 1. */
    protected val gains = FloatArray(frames.pitches)
    private var position = 0
    private var firstFrame = 0L
    private var framesIn = 0L
    private var framesOut = 0L

    /** Fills [gains] for the stretch whose middle is at [centerFrame] of the stream; returns what the whole of it is multiplied by. */
    protected abstract fun weigh(centerFrame: Long): Float

    /** The last word on the first [count] of [samples], which come out next. */
    protected open fun finish(samples: FloatArray, count: Int) = Unit

    /** How strong [pitch] is in the stretch, the mean of the channels. */
    protected fun powerOf(pitch: Int): Float {
        val mirror = (frames.size - pitch) % frames.size
        var power = 0f
        for (pair in 0 until pairs) {
            val r = re[pair]
            val m = im[pair]
            power += r[pitch] * r[pitch] + m[pitch] * m[pitch] + r[mirror] * r[mirror] + m[mirror] * m[mirror]
        }
        return power / (2 * channelCount)
    }

    /** The loudest sample of the stretch. */
    protected fun peak(): Float {
        var peak = 0f
        for (sample in incoming) peak = max(peak, abs(sample))
        return peak
    }

    final override fun process(samples: FloatArray, frameCount: Int): Int {
        var written = 0
        for (frame in 0 until frameCount) {
            val from = frame * channelCount
            // A frame goes in before one comes out: the output never passes the input.
            for (channel in 0 until channelCount) incoming[(frames.hop + position) * channelCount + channel] = samples[from + channel]
            if (framesIn >= delayFrames) {
                for (channel in 0 until channelCount) samples[written * channelCount + channel] = outgoing[position * channelCount + channel]
                written++
            }
            framesIn++
            if (++position == frames.hop) nextStretch()
        }
        framesOut += written
        return written
    }

    final override fun drain(out: FloatArray): Int {
        val left = min(framesIn - framesOut, delayFrames.toLong()).toInt()
        val frame = FloatArray(channelCount)
        var written = 0
        // Silence pushes the last frames out; for a sound shorter than the delay it fills the line first.
        repeat(delayFrames) {
            frame.fill(0f)
            if (process(frame, 1) == 1 && written < left) frame.copyInto(out, written++ * channelCount)
        }
        return written
    }

    override fun reset(atFrame: Long) {
        incoming.fill(0f)
        outgoing.fill(0f)
        position = 0
        firstFrame = atFrame
        framesIn = 0
        framesOut = 0
    }

    private fun nextStretch() {
        val hopSamples = frames.hop * channelCount
        // What the last stretch left behind moves to the front; this stretch is added on top.
        outgoing.copyInto(outgoing, 0, hopSamples)
        outgoing.fill(0f, hopSamples)
        takeApart()
        putTogether(weigh(firstFrame + framesIn - frames.hop))
        finish(outgoing, hopSamples)
        incoming.copyInto(incoming, 0, hopSamples)
        position = 0
    }

    private fun takeApart() {
        for (pair in 0 until pairs) {
            val left = pair * 2
            val hasRight = left + 1 < channelCount
            for (i in 0 until frames.size) {
                re[pair][i] = incoming[i * channelCount + left] * frames.fade[i]
                im[pair][i] = if (hasRight) incoming[i * channelCount + left + 1] * frames.fade[i] else 0f
            }
            fourier.forward(re[pair], im[pair])
        }
    }

    private fun putTogether(loudness: Float) {
        for (pair in 0 until pairs) {
            val r = re[pair]
            val m = im[pair]
            for (pitch in 0 until frames.pitches) {
                val mirror = (frames.size - pitch) % frames.size
                r[pitch] *= gains[pitch]
                m[pitch] *= gains[pitch]
                if (mirror == pitch) continue
                r[mirror] *= gains[pitch]
                m[mirror] *= gains[pitch]
            }
            fourier.backward(r, m)
            val left = pair * 2
            val hasRight = left + 1 < channelCount
            for (i in 0 until frames.size) {
                val scale = frames.fade[i] * loudness / frames.size
                outgoing[i * channelCount + left] += r[i] * scale
                if (hasRight) outgoing[i * channelCount + left + 1] += m[i] * scale
            }
        }
    }
}
