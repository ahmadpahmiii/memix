package app.memix.engine.video.audio

import app.memix.core.model.project.AudioEffects
import app.memix.core.model.project.AudioEffectsCatalog
import app.memix.core.model.project.BiquadSpec
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.SoundCleanUp
import app.memix.core.model.project.VoiceRecipes
import kotlin.math.pow

/**
 * What one item with sound (a meme sound, an audio clip, a voiceover, or a video clip's own sound) needs done to its samples, as plain data: the
 * Audio effects of its clip, its volume or keyframed volume, the joins of its speed curve. Built by the engine from the [app.memix.engine.video.CompositionPlan];
 * [ItemAudioChain] turns it into the same chain Android builds from Media3 processors ([app.memix.engine.video.AudioChain]).
 */
internal class ItemAudioSpec(
    val volume: Float,
    val keyframes: List<Keyframe>,
    val effects: AudioEffects,
    /** How long the clip lasts on the timeline before its tail, µs: Fade out counts back from here. */
    val clipLengthUs: Long,
    /** Where the pieces of a speed curve join, µs from the clip's start; empty for a constant speed. */
    val joinTimesUs: LongArray = NO_JOINS,
    /** The speed of the piece before each join. */
    val joinSpeedsBefore: FloatArray = NO_SPEEDS,
    /** How the sound is cleaned up (L-53), before everything else; null is as recorded. */
    val cleanUp: SoundCleanUp? = null,
) {
    /** True when the samples pass through untouched: the engine builds no processing for such an item in an export. */
    val isPlain: Boolean
        get() = cleanUp == null && volume == 1f && keyframes.isEmpty() && joinTimesUs.isEmpty() &&
            effects.pitchSemitones == 0 && !effects.hasFades && !effects.hasVoice && !effects.hasBass && !effects.hasEcho

    private companion object {
        val NO_JOINS = LongArray(0)
        val NO_SPEEDS = FloatArray(0)
    }
}

/**
 * The values the preview changes while an item plays (the Volume, Fade and Bass and Distortion sliders heard as they move), like Android's `LiveGainProcessor`,
 * `LiveFades` and `LiveBass`. The main thread writes them, the audio thread reads them; each is one word, so no lock is needed. A [Float.NaN] volume or negative
 * fade means the committed value holds.
 */
internal class LiveAudio(effects: AudioEffects) {
    @kotlin.concurrent.Volatile
    var volume: Float = Float.NaN

    @kotlin.concurrent.Volatile
    var fadeInUs: Long = effects.fadeInUs

    @kotlin.concurrent.Volatile
    var fadeOutUs: Long = effects.fadeOutUs

    @kotlin.concurrent.Volatile
    var bassBoost: Float = effects.bassBoost
        private set

    @kotlin.concurrent.Volatile
    var distortion: Float = effects.distortion
        private set

    /**
     * The bass shelf for [bassBoost], null while it is off. Built by [setBass] on the main thread and only read by the audio thread, so no buffer allocates;
     * it is published after the two values above, which the limiter's gate reads.
     */
    @kotlin.concurrent.Volatile
    var bassSpec: BiquadSpec? = AudioEffectsCatalog.bassFilter(effects.bassBoost)
        private set

    /** The Bass boost and Distortion sliders' values (0 to 1). Main thread. */
    fun setBass(boost: Float, distortionLevel: Float) {
        bassBoost = boost
        distortion = distortionLevel
        bassSpec = AudioEffectsCatalog.bassFilter(boost)
    }
}

/**
 * The audio chain of one item, in the order of spec docs/ux/specs/P3-09-audio-effects.md and [AudioEffectsCatalog.CHAIN_ORDER]: the cleaning (L-53), pitch, the voice preset, bass and
 * distortion, echo, fades, the peak limiter, then the speed curve's joins and the volume. The kernels are the shared Kotlin ones Android's processors wrap
 * ([BiquadFilter], [EchoLine], [SoftClip], [RingModulator], [Wobble], [PeakLimiter], [KeyframedGain]), so the two platforms run the same maths. Speed is not here: the composition
 * scales time itself.
 *
 * Works on interleaved floats, in place, one block at a time, and allocates nothing after construction (it runs in an audio thread's callback). A block that doesn't
 * continue the last one (a seek) clears the stages that remember sound. Stages with a delay ([SoundCleaner], [PitchShifter], [PeakLimiter]) make the item sound that much late
 * (cleaning and pitch about 20 ms each, the limiter 5 ms): a callback can't return more frames than it is given, so unlike Android's processors the chain can't hold sound back and
 * give it out at the end. Not thread-safe except through [LiveAudio].
 */
internal class ItemAudioChain(
    private val spec: ItemAudioSpec,
    private val live: LiveAudio?,
    private val sampleRate: Int,
    private val channelCount: Int,
) {
    private val effects = spec.effects
    private val recipe = VoiceRecipes.of(effects.voice)

    private val cleaner = spec.cleanUp?.let { SoundCleaner(it, sampleRate, channelCount) }
    private val pitch = shifterFor(effects.pitchSemitones)
    private val voicePitch = shifterFor(recipe?.pitchSemitones ?: 0)
    private val voiceFilters = recipe?.filters.orEmpty().map { filter -> BiquadFilter(sampleRate, channelCount).also { it.configure(filter) } }
    private val ringModulator = recipe?.ringModulation?.let { RingModulator(it, sampleRate, channelCount) }
    private val voiceDriveGain = recipe?.drive?.takeIf { it > 0f }?.let { AudioEffectsCatalog.distortionGain(it) }
    private val voiceWobbles = recipe?.wobbles.orEmpty().map { Wobble(it, sampleRate, channelCount) }
    private val voiceEcho = recipe?.echo?.let { EchoLine(it, sampleRate, channelCount) }

    // The preview always has the bass stage (a slider moved from 0 is heard at once); an export has it when a bass boost is set.
    private val bass = if (live != null || effects.bassBoost > 0f) BiquadFilter(sampleRate, channelCount) else null
    private var bassCurrent: BiquadSpec? = null
    private val committedShelf = effects.bassFilter
    private val echo = effects.echoSpec?.let { EchoLine(it, sampleRate, channelCount) }

    // Only an item whose effects can raise the level has the limiter, so the delay it brings never reaches a plain sound; a slider raised from 0 on a
    // sound with none is caught by the final clamp until the next rebuild adds it.
    private val limiter = if (effects.needsLimiter) PeakLimiter(sampleRate, channelCount, LIMITER_CEILING) { limiterOn() } else null
    private val dips = if (spec.joinTimesUs.isNotEmpty()) JoinDips(spec.joinTimesUs, spec.joinSpeedsBefore, sampleRate) else null
    private val keyedGain = if (spec.keyframes.isNotEmpty()) KeyframedGain(spec.keyframes, sampleRate) else null

    private var nextFrame = 0L

    /** Changes [frameCount] interleaved frames of [samples] in place; [firstFrame] is the frame of the first one counted from the item's start. */
    fun process(samples: FloatArray, frameCount: Int, firstFrame: Long) {
        if (firstFrame != nextFrame) restartAt(firstFrame)
        nextFrame = firstFrame + frameCount
        cleaner?.let { holdBack(it, samples, frameCount) }
        pitch?.process(samples, frameCount)
        voiceStage(samples, frameCount)
        bassAndDistortion(samples, frameCount)
        echo?.process(samples, frameCount)
        fades(samples, frameCount, firstFrame)
        limiter?.let { holdBack(it, samples, frameCount) }
        dips?.apply(samples, frameCount, channelCount, firstFrame)
        volume(samples, frameCount, firstFrame)
    }

    private fun voiceStage(samples: FloatArray, frameCount: Int) {
        voicePitch?.process(samples, frameCount)
        for (index in voiceFilters.indices) voiceFilters[index].process(samples, frameCount)
        ringModulator?.process(samples, frameCount)
        voiceDriveGain?.let { gain -> if (gain > 1f) SoftClip.process(samples, frameCount * channelCount, gain) }
        for (index in voiceWobbles.indices) voiceWobbles[index].process(samples, frameCount)
        voiceEcho?.process(samples, frameCount)
    }

    private fun bassAndDistortion(samples: FloatArray, frameCount: Int) {
        val shelf = if (live != null) live.bassSpec else committedShelf
        if (bass != null) {
            if (shelf == null) {
                // Switched off: forget what the filter held, so switching it on again starts clean.
                if (bassCurrent != null) bass.reset()
            } else {
                if (shelf != bassCurrent) bass.configure(shelf)
                bass.process(samples, frameCount)
            }
            bassCurrent = shelf
        }
        // An if, not ?:, on the live values: a nullable Long or Float would be boxed, and this runs on an audio thread.
        val gain = AudioEffectsCatalog.distortionGain(if (live != null) live.distortion else effects.distortion)
        if (gain > 1f) SoftClip.process(samples, frameCount * channelCount, gain)
    }

    private fun fades(samples: FloatArray, frameCount: Int, firstFrame: Long) {
        val fadeInUs = if (live != null) live.fadeInUs else effects.fadeInUs
        val fadeOutUs = if (live != null) live.fadeOutUs else effects.fadeOutUs
        if (fadeInUs <= 0 && fadeOutUs <= 0) return
        for (frame in 0 until frameCount) {
            val gain = FadeCurve.gainAt((firstFrame + frame) * MICROS_PER_SECOND / sampleRate, fadeInUs, fadeOutUs, spec.clipLengthUs)
            if (gain == 1f) continue
            val base = frame * channelCount
            for (channel in 0 until channelCount) samples[base + channel] *= gain
        }
    }

    // It hands back fewer frames than it got until its line is full; the block keeps its length, so the sound moves later by the missing frames.
    private fun holdBack(sound: HeldSound, samples: FloatArray, frameCount: Int) {
        val written = sound.process(samples, frameCount)
        if (written >= frameCount) return
        val missing = frameCount - written
        samples.copyInto(samples, missing * channelCount, 0, written * channelCount)
        samples.fill(0f, 0, missing * channelCount)
    }

    private fun volume(samples: FloatArray, frameCount: Int, firstFrame: Long) {
        val liveVolume = if (live != null) live.volume else Float.NaN
        val keyed = keyedGain
        if (keyed != null) {
            // A keyframed item's curve carries its level; the Volume slider multiplies it (as Android's live gain does).
            keyed.apply(samples, frameCount, channelCount, firstFrame)
            if (!liveVolume.isNaN()) scale(samples, frameCount, liveVolume)
            return
        }
        val level = if (liveVolume.isNaN()) spec.volume else liveVolume
        if (level != 1f) scale(samples, frameCount, level)
    }

    // Samples past full scale are clamped, as Media3's channel mixing does for the committed volume.
    private fun scale(samples: FloatArray, frameCount: Int, level: Float) {
        for (index in 0 until frameCount * channelCount) samples[index] = (samples[index] * level).coerceIn(-1f, 1f)
    }

    private fun limiterOn(): Boolean {
        val committed = effects.hasVoice || effects.hasEcho
        return live == null || committed || live.bassBoost > 0f || live.distortion > 0f
    }

    private fun restartAt(frame: Long) {
        cleaner?.reset()
        pitch?.reset()
        voicePitch?.reset()
        for (index in voiceFilters.indices) voiceFilters[index].reset()
        ringModulator?.moveTo(frame)
        for (index in voiceWobbles.indices) voiceWobbles[index].moveTo(frame)
        voiceEcho?.reset()
        bass?.reset()
        bassCurrent = null
        echo?.reset()
        limiter?.reset()
    }

    private fun shifterFor(semitones: Int): PitchShifter? = if (semitones == 0) null else PitchShifter(sampleRate, channelCount, semitones)

    private companion object {
        val LIMITER_CEILING = 10f.pow(AudioEffectsCatalog.LIMITER_CEILING_DB / 20f)
        const val MICROS_PER_SECOND = 1_000_000L
    }
}
