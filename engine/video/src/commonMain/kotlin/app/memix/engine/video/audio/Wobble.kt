package app.memix.engine.video.audio

import app.memix.core.model.project.WobbleSpec
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/**
 * A voice that wavers (L-48): the sound is read a little late, and how late swings with a sine, so its pitch goes up and down. Mixed with the
 * plain sound it is heard as a second voice. As in [RingModulator] the sine follows the frame's position in the stream, so a preview that starts
 * at a seek and an export swing alike.
 */
internal class Wobble(private val spec: WobbleSpec, private val sampleRate: Int, private val channelCount: Int) {
    private val nearest = spec.delayUs.toDouble() * sampleRate / MICROS_PER_SECOND
    private val swing = spec.depthUs.toDouble() * sampleRate / MICROS_PER_SECOND
    private val lineFrames = ceil(nearest + swing).toInt() + 2
    private val line = FloatArray(lineFrames * channelCount)
    private var write = 0
    private var positionFrames = 0L

    /** Where in the stream the next frame is, after a flush; the sound before it is forgotten. */
    fun moveTo(frame: Long) {
        positionFrames = frame
        line.fill(0f)
        write = 0
    }

    fun process(samples: FloatArray, frameCount: Int) {
        val radiansPerFrame = 2.0 * PI * spec.rateHz / sampleRate
        for (frame in 0 until frameCount) {
            val late = nearest + swing * (0.5 + 0.5 * sin(radiansPerFrame * (positionFrames + frame)))
            val whole = late.toInt()
            val part = (late - whole).toFloat()
            val newer = (write - whole + lineFrames) % lineFrames * channelCount
            val older = (write - whole - 1 + lineFrames) % lineFrames * channelCount
            val base = frame * channelCount
            for (channel in 0 until channelCount) {
                val own = samples[base + channel]
                line[write * channelCount + channel] = own
                val delayed = line[newer + channel] + part * (line[older + channel] - line[newer + channel])
                samples[base + channel] = own + spec.mix * (delayed - own)
            }
            write = (write + 1) % lineFrames
        }
        positionFrames += frameCount
    }

    private companion object {
        const val MICROS_PER_SECOND = 1_000_000L
    }
}
