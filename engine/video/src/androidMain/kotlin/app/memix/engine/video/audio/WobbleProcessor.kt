package app.memix.engine.video.audio

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import app.memix.core.model.project.WobbleSpec

/** [Wobble] in the chain; [tailUs] as in [RingModulationProcessor], so the swing follows the clip's own time. */
@OptIn(UnstableApi::class)
internal class WobbleProcessor(private val spec: WobbleSpec, private val tailUs: Long = 0) : FramesProcessor() {
    private var wobble: Wobble? = null

    override fun onFormat() {
        wobble = Wobble(spec, sampleRate, channelCount)
    }

    override fun clearState(positionFrames: Long) {
        wobble?.moveTo(positionFrames - tailUs * sampleRate / MICROS_PER_SECOND)
    }

    override fun process(samples: FloatArray, frameCount: Int) {
        wobble?.process(samples, frameCount)
    }

    private companion object {
        const val MICROS_PER_SECOND = 1_000_000L
    }
}
