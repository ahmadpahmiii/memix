@file:OptIn(ExperimentalForeignApi::class, kotlin.experimental.ExperimentalNativeApi::class)

package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.engine.video.audio.ItemAudioChain
import app.memix.engine.video.audio.ItemAudioSpec
import app.memix.engine.video.audio.LiveAudio
import kotlin.math.abs
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.ShortVar
import kotlin.native.Platform
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.free
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.pointed
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toLong
import kotlinx.cinterop.value
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVAudioTimePitchAlgorithmSpectral
import platform.AVFoundation.AVMutableAudioMixInputParameters
import platform.CoreAudioTypes.AudioBufferList
import platform.CoreAudioTypes.AudioStreamBasicDescription
import platform.CoreAudioTypes.kAudioFormatFlagIsFloat
import platform.CoreAudioTypes.kAudioFormatFlagIsNonInterleaved
import platform.CoreAudioTypes.kAudioFormatFlagIsSignedInteger
import platform.CoreFoundation.CFRelease
import platform.CoreMedia.CMItemCountVar
import platform.CoreMedia.CMTimeRange
import platform.MediaToolbox.MTAudioProcessingTapCallbacks
import platform.MediaToolbox.MTAudioProcessingTapCreate
import platform.MediaToolbox.MTAudioProcessingTapFlagsVar
import platform.MediaToolbox.MTAudioProcessingTapGetSourceAudio
import platform.MediaToolbox.MTAudioProcessingTapGetStorage
import platform.MediaToolbox.MTAudioProcessingTapRef
import platform.MediaToolbox.MTAudioProcessingTapRefVar
import platform.MediaToolbox.kMTAudioProcessingTapCallbacksVersion_0
import platform.MediaToolbox.kMTAudioProcessingTapCreationFlag_PostEffects
import platform.MediaToolbox.kMTAudioProcessingTapFlag_StartOfStream

/** One item with sound on a lane's audio track: where it sits on the composition's timeline and what is done to its sound. */
internal class LaneItem(
    val itemId: String,
    val startUs: Long,
    /** How long the sound itself lasts on the timeline, µs. */
    val clipLengthUs: Long,
    /** How long the track rings on after the sound, µs: the track holds filler there, which the tap silences before the effects turn it into the echo's last repeats. */
    val tailUs: Long,
    val spec: ItemAudioSpec,
    /** The preview's slider hooks; null in an export. */
    val live: LiveAudio?,
    /**
     * How the item's source time maps to the timeline (its speed pieces, as `AvTrackWriter` placed them). Unused while the tap's time range is composition time;
     * [LaneTapState.compositionFrame] is where a source-time to composition-time inverse built from these goes if the debug log shows the range is source time.
     */
    val pieces: List<SpeedPiece> = emptyList(),
)

/**
 * The state of one audio track's tap (P7-06a): the items on the track, each with its own [ItemAudioChain], applied to the sound in place as AVFoundation
 * pulls it through. The tap sits after the composition's own time stretch (`kMTAudioProcessingTapCreationFlag_PostEffects`), so the sound it gets is in
 * composition time and an item is found by the time range the source frames report.
 *
 * [prepare] and [dispose] run on AVFoundation's own threads outside playback and may allocate; [process] runs in the audio thread's real-time callback and
 * allocates no heap buffers and takes no locks: it reads the pointers of the system's buffer list by address, works in arrays made in [prepare] and calls
 * allocation-free kernels. Anything that goes wrong in it leaves the sound as it came.
 */
internal class LaneTapState(private val items: List<LaneItem>) {
    private var sampleRate = 0
    private var channelCount = 0
    private var interleaved = false
    private var isFloat = false
    private var supported = false
    private var maxFrames = 0

    private var chains: Array<ItemAudioChain> = emptyArray()
    private var startFrames = LongArray(0)
    private var clipEndFrames = LongArray(0)
    private var endFrames = LongArray(0)
    private var scratch = FloatArray(0)
    private var chunk = FloatArray(0)
    private var expectedNextFrame = 0L
    private var trackEndFrames = 0L
    private var debugPairsLeft = 0

    /** Where the source frames report their time range; read right after [MTAudioProcessingTapGetSourceAudio]. */
    internal var timeRange: CPointer<CMTimeRange>? = null
        private set

    fun prepare(maxFramesPerCall: Int, format: AudioStreamBasicDescription) {
        dispose()
        sampleRate = format.mSampleRate.toInt()
        channelCount = format.mChannelsPerFrame.toInt()
        val flags = format.mFormatFlags
        interleaved = flags and kAudioFormatFlagIsNonInterleaved == 0u
        isFloat = flags and kAudioFormatFlagIsFloat != 0u
        val isInt16 = flags and kAudioFormatFlagIsSignedInteger != 0u && format.mBitsPerChannel == INT16_BITS
        supported = sampleRate > 0 && channelCount in 1..MAX_CHANNELS && ((isFloat && format.mBitsPerChannel == FLOAT_BITS) || isInt16)
        maxFrames = maxFramesPerCall
        if (!supported) return
        chains = Array(items.size) { ItemAudioChain(items[it].spec, items[it].live, sampleRate, channelCount) }
        startFrames = LongArray(items.size) { framesOf(items[it].startUs) }
        clipEndFrames = LongArray(items.size) { startFrames[it] + framesOf(items[it].clipLengthUs) }
        endFrames = LongArray(items.size) { clipEndFrames[it] + framesOf(items[it].tailUs) }
        trackEndFrames = endFrames.maxOrNull() ?: 0L
        debugPairsLeft = if (AudioTaps.debugLogging) DEBUG_PAIRS else 0
        scratch = FloatArray(maxFrames * channelCount)
        chunk = FloatArray(maxFrames * channelCount)
        expectedNextFrame = 0L
        timeRange = nativeHeap.alloc<CMTimeRange>().ptr
    }

    fun dispose() {
        // Nothing may touch the arrays below until the next prepare.
        supported = false
        timeRange?.let { nativeHeap.free(it) }
        timeRange = null
        chains = emptyArray()
        scratch = FloatArray(0)
        chunk = FloatArray(0)
    }

    /**
     * Works on the [frames] frames [list] holds, already filled with the source sound. The frame number of the first is read from the source's time range; a block
     * that follows the last one to within [CONTINUITY_FRAMES] counts as its continuation, so the rounding of two time stamps never looks like a seek.
     */
    fun process(list: CPointer<AudioBufferList>, frames: Int, flags: UInt) {
        if (!supported || frames <= 0 || frames > maxFrames || bufferCountOf(list) < expectedBuffers()) return
        val base = blockStartFrame(flags)
        expectedNextFrame = base + frames
        // Most blocks of a project with a few sounds touch no item: they pass untouched, without a copy in or out.
        if (!overlapsAnyItem(base, frames)) return
        read(list, frames)
        for (index in chains.indices) {
            val first = maxOf(base, startFrames[index])
            val last = minOf(base + frames, endFrames[index])
            if (last <= first) continue
            val offset = (first - base).toInt()
            val count = (last - first).toInt()
            scratch.copyInto(chunk, 0, offset * channelCount, (offset + count) * channelCount)
            silenceTail(first, count, clipEndFrames[index])
            chains[index].process(chunk, count, first - startFrames[index])
            chunk.copyInto(scratch, offset * channelCount, 0, count * channelCount)
        }
        write(list, frames)
    }

    private fun overlapsAnyItem(base: Long, frames: Int): Boolean {
        for (index in chains.indices) {
            if (base < endFrames[index] && base + frames > startFrames[index]) return true
        }
        return false
    }

    // The filler after the sound is not the sound: it goes into the effects as silence, so only what the effects themselves ring out is heard.
    private fun silenceTail(firstFrame: Long, count: Int, clipEndFrame: Long) {
        val from = (clipEndFrame - firstFrame).coerceIn(0L, count.toLong()).toInt()
        if (from < count) chunk.fill(0f, from * channelCount, count * channelCount)
    }

    /**
     * The one place that turns what the source frames report into a frame of the composition. Identity while the tap's time range is read as composition time
     * (Apple's page says only "asset time range"); if the debug log shows source-file time, the inverse of the item's [LaneItem.pieces] goes here.
     */
    private fun compositionFrame(reported: Long): Long = reported

    // The start of a CMTimeRange is a CMTime: an Int64 value at byte 0, an Int32 timescale at 8 and UInt32 flags at 12 (bit 0: valid). Read by address, so the
    // callback creates no struct wrapper. A jump is a seek only when the system says so (the start-of-stream flag, set after a discontinuity) or is more than a
    // second; anything less is the rounding of two time stamps. A start outside the track's own span falls back to the continuation.
    private fun blockStartFrame(flags: UInt): Long {
        val range = timeRange ?: return expectedNextFrame
        val value = range.reinterpret<LongVar>()[0]
        val timescale = range.reinterpret<IntVar>()[TIMESCALE_INDEX]
        val valid = range.reinterpret<UIntVar>()[FLAGS_INDEX] and VALID_FLAG != 0u
        if (!valid || timescale <= 0) return expectedNextFrame
        val reported = compositionFrame(value * sampleRate / timescale)
        val startOfStream = flags and kMTAudioProcessingTapFlag_StartOfStream != 0u
        val outOfSpan = reported < 0 || reported > trackEndFrames
        val jumped = startOfStream || abs(reported - expectedNextFrame) > sampleRate
        if (AudioTaps.debugLogging && (startOfStream || jumped)) debugPairsLeft = DEBUG_PAIRS
        if (debugPairsLeft > 0) {
            debugPairsLeft--
            AudioTaps.debug("reported=$reported expected=$expectedNextFrame flags=$flags continuous=${abs(reported - expectedNextFrame) <= CONTINUITY_FRAMES} outOfSpan=$outOfSpan")
        }
        return if (jumped && !outOfSpan) reported else expectedNextFrame
    }

    private fun read(list: CPointer<AudioBufferList>, frames: Int) {
        if (interleaved) {
            copyIn(dataOf(list, 0), 0, 1, frames * channelCount)
        } else {
            for (channel in 0 until channelCount) copyIn(dataOf(list, channel), channel, channelCount, frames)
        }
    }

    private fun write(list: CPointer<AudioBufferList>, frames: Int) {
        if (interleaved) {
            copyOut(dataOf(list, 0), 0, 1, frames * channelCount)
        } else {
            for (channel in 0 until channelCount) copyOut(dataOf(list, channel), channel, channelCount, frames)
        }
    }

    // [count] samples from the buffer into the scratch at [first], [stride] apart.
    private fun copyIn(data: COpaquePointer?, first: Int, stride: Int, count: Int) {
        if (data == null) return
        if (isFloat) {
            val samples = data.reinterpret<FloatVar>()
            for (index in 0 until count) scratch[first + index * stride] = samples[index]
        } else {
            val samples = data.reinterpret<ShortVar>()
            for (index in 0 until count) scratch[first + index * stride] = samples[index] / SHORT_SCALE
        }
    }

    private fun copyOut(data: COpaquePointer?, first: Int, stride: Int, count: Int) {
        if (data == null) return
        if (isFloat) {
            val samples = data.reinterpret<FloatVar>()
            for (index in 0 until count) samples[index] = scratch[first + index * stride]
        } else {
            val samples = data.reinterpret<ShortVar>()
            for (index in 0 until count) {
                samples[index] = (scratch[first + index * stride] * SHORT_SCALE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
    }

    // An AudioBufferList is a UInt32 count, then (8-byte aligned) AudioBuffers of 16 bytes: two UInt32, then the data pointer. Read by address, so the
    // callback creates none of the wrapper objects the typed struct accessors would.
    private fun bufferCountOf(list: CPointer<AudioBufferList>): Int = list.reinterpret<UIntVar>()[0].toInt()

    private fun dataOf(list: CPointer<AudioBufferList>, bufferIndex: Int): COpaquePointer? =
        (list.toLong() + BUFFER_LIST_HEADER_BYTES + bufferIndex * AUDIO_BUFFER_BYTES + DATA_POINTER_OFFSET).toCPointer<COpaquePointerVar>()?.get(0)

    private fun expectedBuffers(): Int = if (interleaved) 1 else channelCount

    private fun framesOf(timeUs: Long): Long = timeUs * sampleRate / MICROS_PER_SECOND

    private companion object {
        const val MAX_CHANNELS = 8
        const val FLOAT_BITS = 32u
        const val INT16_BITS = 16u
        const val SHORT_SCALE = 32768f
        const val CONTINUITY_FRAMES = 64L
        const val DEBUG_PAIRS = 3
        const val MICROS_PER_SECOND = 1_000_000L
        const val TIMESCALE_INDEX = 2
        const val FLAGS_INDEX = 3
        const val VALID_FLAG = 1u
        const val BUFFER_LIST_HEADER_BYTES = 8
        const val AUDIO_BUFFER_BYTES = 16
        const val DATA_POINTER_OFFSET = 8
    }
}

/**
 * Hangs a [LaneTapState] on an audio mix input as an `MTAudioProcessingTap`. The C callbacks are plain functions with no captured state; the state is passed in the
 * tap's client info as a [StableRef] and freed when the tap is finalized (the mix, the player item or the reader that held it let go). The tap is made after
 * the composition's effects (`PostEffects`), and the track's scaled edits are time-stretched with the Spectral algorithm (the P7-06a decision for speech and meme sounds, pitch kept).
 */
internal object AudioTaps {
    /** Debug binaries log the first block times after each prepare or seek and time every callback; a release binary does neither. */
    val debugLogging: Boolean = Platform.isDebugBinary

    /** Where the debug lines go; set by the engine. */
    var logger: Logger? = null

    @kotlin.concurrent.Volatile
    private var callbacks = 0L

    @kotlin.concurrent.Volatile
    private var slowCallbacks = 0L

    @kotlin.concurrent.Volatile
    private var slowestNanos = 0L

    fun debug(line: String) {
        logger?.debug(TAG, line)
    }

    internal fun noteCallback(nanos: Long) {
        callbacks++
        if (nanos > SLOW_CALLBACK_NANOS) slowCallbacks++
        if (nanos > slowestNanos) slowestNanos = nanos
    }

    /** Logs how long the tap's callbacks took since the last report (a preview's close calls it) and starts counting again. */
    fun reportTiming() {
        if (!debugLogging || callbacks == 0L) return
        debug("tap callbacks=$callbacks over2ms=$slowCallbacks slowest=${slowestNanos / NANOS_PER_MICRO} us")
        callbacks = 0L
        slowCallbacks = 0L
        slowestNanos = 0L
    }

    private const val TAG = "MemixAudioTap"
    private const val SLOW_CALLBACK_NANOS = 2_000_000L
    private const val NANOS_PER_MICRO = 1_000L

    /** Puts the tap for [state] on [parameters]; false, with the track playing unprocessed, when AVFoundation refuses it. */
    fun attach(parameters: AVMutableAudioMixInputParameters, state: LaneTapState): Boolean {
        val reference = StableRef.create(state)
        val tap = memScoped {
            val callbacks = alloc<MTAudioProcessingTapCallbacks>()
            callbacks.version = kMTAudioProcessingTapCallbacksVersion_0
            callbacks.clientInfo = reference.asCPointer()
            callbacks.init = staticCFunction(::onTapInit)
            callbacks.finalize = staticCFunction(::onTapFinalize)
            callbacks.prepare = staticCFunction(::onTapPrepare)
            callbacks.unprepare = staticCFunction(::onTapUnprepare)
            callbacks.process = staticCFunction(::onTapProcess)
            val out = alloc<MTAudioProcessingTapRefVar>()
            val status = MTAudioProcessingTapCreate(null, callbacks.ptr, kMTAudioProcessingTapCreationFlag_PostEffects, out.ptr)
            if (status == 0) out.value else null
        }
        if (tap == null) {
            reference.dispose()
            return false
        }
        parameters.setAudioTapProcessor(tap)
        // The parameters hold the tap now; this is the reference Create gave us.
        CFRelease(tap)
        return true
    }

    /** The audio mix input for [track]: its scaled edits time-stretched with Spectral, and [state]'s tap when there is one. */
    fun parametersFor(track: AVAssetTrack, state: LaneTapState?): AVMutableAudioMixInputParameters {
        val parameters = AVMutableAudioMixInputParameters.audioMixInputParametersWithTrack(track)
        parameters.setAudioTimePitchAlgorithm(AVAudioTimePitchAlgorithmSpectral)
        if (state != null) attach(parameters, state)
        return parameters
    }
}

private fun onTapInit(tap: MTAudioProcessingTapRef?, clientInfo: COpaquePointer?, storageOut: CPointer<COpaquePointerVar>?) {
    storageOut?.set(0, clientInfo)
}

private fun onTapFinalize(tap: MTAudioProcessingTapRef?) {
    val storage = MTAudioProcessingTapGetStorage(tap) ?: return
    val reference = storage.asStableRef<LaneTapState>()
    reference.get().dispose()
    reference.dispose()
}

private fun onTapPrepare(tap: MTAudioProcessingTapRef?, maxFrames: Long, format: CPointer<AudioStreamBasicDescription>?) {
    val state = stateOf(tap) ?: return
    if (format != null) state.prepare(maxFrames.toInt(), format.pointed)
}

private fun onTapUnprepare(tap: MTAudioProcessingTapRef?) {
    stateOf(tap)?.dispose()
}

private fun onTapProcess(
    tap: MTAudioProcessingTapRef?,
    frames: Long,
    flags: UInt,
    list: CPointer<AudioBufferList>?,
    framesOut: CPointer<CMItemCountVar>?,
    flagsOut: CPointer<MTAudioProcessingTapFlagsVar>?,
) {
    val state = stateOf(tap)
    val startedAt = if (AudioTaps.debugLogging) MonotonicClock.nowNanos() else 0L
    // The source sound goes straight into the system's own buffers: this tap works in place.
    val status = MTAudioProcessingTapGetSourceAudio(tap, frames, list, flagsOut, state?.timeRange, framesOut)
    if (status != 0 || state == null || list == null || framesOut == null) {
        framesOut?.set(0, 0L)
        return
    }
    // An exception must never leave a C callback (it would end the app): the sound goes on as the source made it.
    try {
        state.process(list, framesOut[0].toInt(), if (flagsOut != null) flagsOut[0] else 0u)
    } catch (e: Exception) {
        return
    }
    if (AudioTaps.debugLogging) AudioTaps.noteCallback(MonotonicClock.nowNanos() - startedAt)
}

private fun stateOf(tap: MTAudioProcessingTapRef?): LaneTapState? = MTAudioProcessingTapGetStorage(tap)?.asStableRef<LaneTapState>()?.get()
