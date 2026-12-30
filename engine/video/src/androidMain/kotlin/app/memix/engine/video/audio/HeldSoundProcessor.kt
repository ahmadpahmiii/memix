package app.memix.engine.video.audio

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs a [HeldSound] on a clip's sound: the peak limiter at the end of the effects (spec P3-09 rule 7), and the voice filter (L-61) and the cleaning (L-53) at their start. It holds some ms of
 * sound back, so the output of a buffer is shorter than its input; the held sound comes out at the end of the stream and the sound is as long as it was.
 */
@OptIn(UnstableApi::class)
internal class HeldSoundProcessor(private val create: (sampleRate: Int, channelCount: Int) -> HeldSound) : EndOfStreamProcessor() {
    private var sound: HeldSound? = null
    private var samples = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (!PcmSamples.isSupported(inputAudioFormat.encoding)) throw UnhandledAudioFormatException(inputAudioFormat)
        sound = create(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun clearState(positionFrames: Long) {
        sound?.reset(positionFrames)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val sound = sound ?: return
        val frameCount = inputBuffer.remaining() / inputAudioFormat.bytesPerFrame
        if (frameCount == 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val sampleCount = frameCount * inputAudioFormat.channelCount
        if (samples.size < sampleCount) samples = FloatArray(sampleCount)
        PcmSamples.read(inputBuffer.order(ByteOrder.nativeOrder()), inputAudioFormat.encoding, samples, sampleCount)
        inputBuffer.position(inputBuffer.limit())
        val producedFrames = sound.process(samples, frameCount)
        // A buffer with nothing in it (the line is still filling) is not an output: the old, empty one stays.
        if (producedFrames == 0) return
        val output = replaceOutputBuffer(producedFrames * inputAudioFormat.bytesPerFrame)
        PcmSamples.write(samples, producedFrames * inputAudioFormat.channelCount, inputAudioFormat.encoding, output)
        output.flip()
    }

    override fun fillFinalOutput(allocate: (byteCount: Int) -> ByteBuffer): ByteBuffer? {
        val sound = sound ?: return null
        val held = FloatArray(sound.delayFrames * inputAudioFormat.channelCount)
        val frames = sound.drain(held)
        if (frames == 0) return null
        val output = allocate(frames * inputAudioFormat.bytesPerFrame)
        PcmSamples.write(held, frames * inputAudioFormat.channelCount, inputAudioFormat.encoding, output)
        output.flip()
        return output
    }
}
