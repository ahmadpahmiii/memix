package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.voiceover.RecordedTake
import app.memix.core.domain.voiceover.TakeInterruption
import app.memix.core.domain.voiceover.TakeTiming
import app.memix.core.domain.voiceover.TimingSource
import app.memix.core.domain.voiceover.VoiceOpening
import app.memix.core.domain.voiceover.VoiceRecorder
import app.memix.core.domain.voiceover.VoiceRoute
import app.memix.core.domain.voiceover.VoiceTake
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.AVFAudio.AVAudioApplication
import platform.AVFAudio.AVAudioApplicationRecordPermissionGranted
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioEngineConfigurationChangeNotification
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.AVFAudio.AVAudioTime
import platform.AVFAudio.AVEncoderBitRateKey
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFAudio.inputLatency
import platform.AVFoundation.AVAssetWriter
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAssetWriterStatusCompleted
import platform.AVFoundation.AVFileTypeAppleM4A
import platform.AVFoundation.AVMediaTypeAudio
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreFoundation.CFRelease
import platform.Foundation.NSError
import platform.Foundation.NSLock
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNotification
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.darwin.NSObjectProtocol

/**
 * The iOS [VoiceRecorder] (P7-06a): the microphone through `AVAudioEngine`'s input node, written as AAC into an `.m4a` by an `AVAssetWriter` (a take's file is
 * finished only when the writer is, which `AVAudioFile` can't promise from Kotlin: it closes when released). The built-in microphone records mono
 * 16-bit; the session is taken in the play-and-record category only while the take runs ([IosAudioSession]) and a Bluetooth headset is used for playback only.
 *
 * Timing (spec P3-08 → Sync): the first buffer's `AVAudioTime.hostTime` is when that sample reached the app, and [MonotonicClock] reads the same clock the
 * preview's [app.memix.core.domain.voiceover.ClockSample] uses, so the take is placed at the playhead of that instant. The microphone hardware's own delay stays
 * in the clap test's correction (`VoiceoverTuning`), as on Android. The file is `<destination>.part` until the take finishes.
 *
 * Interruptions end the take but keep what was written: a call or Siri (`AVAudioSessionInterruptionNotification`), a headset that went away, the engine's
 * configuration changing (the route changed under it) and the media services being reset.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosVoiceRecorder(private val logger: Logger) : VoiceRecorder {
    override fun route(): VoiceRoute = IosAudioSession.route()

    override suspend fun open(destination: String): VoiceOpening {
        if (AVAudioApplication.sharedInstance.recordPermission != AVAudioApplicationRecordPermissionGranted) return VoiceOpening.PermissionMissing
        val lease = IosAudioSession.acquire(SessionUse.RECORD)
        val askedAtNanos = MonotonicClock.nowNanos()
        // Kept outside the blocks that can be cancelled, so a cancel at any point lets go of the lease, the microphone and the engine.
        var take: IosVoiceTake? = null
        try {
            if (!IosAudioSession.activateForRecording()) return VoiceOpening.Busy.also { lease.close() }
            val files = TakeFiles.of(destination) ?: return VoiceOpening.Failed.also { lease.close() }
            // Assigned inside the block: withContext throws on return when the caller was cancelled meanwhile, and the take must still be found to be discarded.
            withContext(Dispatchers.Default) { IosVoiceTake.start(files, lease, askedAtNanos, logger).also { take = it } }
            val started = take ?: return VoiceOpening.Failed.also { lease.close() }
            // Like Android: the take is open once the first sample has arrived; a microphone that never delivers one is busy (a call, another recorder).
            val heard = withTimeoutOrNull(FIRST_SAMPLE_TIMEOUT_MS) { started.firstSample.await() } ?: false
            if (!heard) {
                started.discard()
                return VoiceOpening.Busy
            }
            return VoiceOpening.Opened(started)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                take?.discard() ?: lease.close()
            }
            throw e
        }
    }

    private companion object {
        const val FIRST_SAMPLE_TIMEOUT_MS = 2_000L
    }
}

/** The two places a take is written: the unfinished file and the name it gets when the take is whole. */
@OptIn(ExperimentalForeignApi::class)
private class TakeFiles(val relativePath: String, val part: NSURL, val final: NSURL) {
    companion object {
        fun of(relativePath: String): TakeFiles? {
            val final = IosAppFiles.newFile(relativePath) ?: return null
            val part = NSURL.fileURLWithPath(final.path.orEmpty() + MediaPaths.UNFINISHED_SUFFIX)
            NSFileManager.defaultManager.removeItemAtURL(part, null)
            return TakeFiles(relativePath, part, final)
        }
    }
}

/**
 * One take being recorded. The engine's tap block runs on an audio queue of the system's and writes into [TakeSink]; this object, on the main thread, finishes or
 * discards it. The tap block captures only the sink, and the notification observers only the sink and the state flows, never the take or the engine.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosVoiceTake private constructor(
    private val files: TakeFiles,
    private val lease: IosAudioSession.Lease,
    private val engine: AVAudioEngine,
    private val sink: TakeSink,
    private val observers: List<NSObjectProtocol>,
    private val askedAtNanos: Long,
    private val mutableInterruption: MutableStateFlow<TakeInterruption?>,
) : VoiceTake {
    override val level: StateFlow<Float> = sink.level.asStateFlow()
    override val interruption: StateFlow<TakeInterruption?> = mutableInterruption.asStateFlow()
    val firstSample: CompletableDeferred<Boolean> get() = sink.firstSample

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var finishing: CompletableDeferred<RecordedTake>? = null

    init {
        // A call or Siri, or the media services resetting, end the take; the session owner is the one place that listens for them.
        scope.launch(Dispatchers.Main) {
            IosAudioSession.events.collect { event ->
                mutableInterruption.compareAndSet(null, if (event == SessionEvent.INTERRUPTED) TakeInterruption.SILENCED else TakeInterruption.FAILED)
            }
        }
    }

    override suspend fun finish(): RecordedTake {
        val running = finishing ?: CompletableDeferred<RecordedTake>().also { deferred ->
            finishing = deferred
            scope.launch { deferred.complete(wrapUp(keep = true)) }
        }
        return running.await()
    }

    override fun discard() {
        if (finishing != null) return
        val deferred = CompletableDeferred<RecordedTake>()
        finishing = deferred
        scope.launch { deferred.complete(wrapUp(keep = false)) }
    }

    // Stops the microphone first, then the writer, then gives the session back (which returns it to playback), and says what came out.
    private suspend fun wrapUp(keep: Boolean): RecordedTake {
        stopEngine()
        observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
        sink.close()
        val timing = sink.timing(askedAtNanos)
        val result = try {
            if (keep && sink.framesWritten > 0) sink.finishFile(files, timing) else sink.abandonFile(files, timing)
        } finally {
            withContext(Dispatchers.Main) { lease.close() }
            scope.cancel()
        }
        return result
    }

    private fun stopEngine() {
        engine.inputNode.removeTapOnBus(0u)
        engine.stop()
    }

    companion object {
        /** Opens the microphone and starts the file; null when there is no input, no encoder or no file. */
        fun start(files: TakeFiles, lease: IosAudioSession.Lease, askedAtNanos: Long, logger: Logger): IosVoiceTake? {
            val engine = AVAudioEngine()
            val format = engine.inputNode.outputFormatForBus(0u)
            val sampleRate = format.sampleRate.toInt()
            if (sampleRate <= 0 || format.channelCount == 0u) return null
            val sink = TakeSink.open(files, sampleRate, logger) ?: return null
            val interruption = MutableStateFlow<TakeInterruption?>(null)
            val observers = observersFor(interruption)
            engine.inputNode.installTapOnBus(0u, TAP_FRAMES, format) { buffer, time -> if (buffer != null) sink.onBuffer(buffer, time) }
            val started = memScoped {
                val error = alloc<ObjCObjectVar<NSError?>>()
                engine.startAndReturnError(error.ptr).also { if (!it) logger.error(TAG, "The microphone couldn't start: ${error.value?.code}") }
            }
            if (!started) {
                engine.inputNode.removeTapOnBus(0u)
                observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
                sink.close()
                sink.abandonFile(files, sink.timing(askedAtNanos))
                return null
            }
            return IosVoiceTake(files, lease, engine, sink, observers, askedAtNanos, interruption)
        }

        // What can take the microphone away from a running take. The blocks run on the main queue and set a flow; they hold nothing else.
        private fun observersFor(interruption: MutableStateFlow<TakeInterruption?>): List<NSObjectProtocol> {
            val center = NSNotificationCenter.defaultCenter
            val queue = NSOperationQueue.mainQueue
            fun end(reason: TakeInterruption) = interruption.compareAndSet(null, reason)
            return listOf(
                center.addObserverForName(AVAudioSessionRouteChangeNotification, null, queue) { note ->
                    if (note.numberInfo(AVAudioSessionRouteChangeReasonKey) == AVAudioSessionRouteChangeReasonOldDeviceUnavailable.toLong()) end(TakeInterruption.ROUTE_CHANGED)
                },
                // The engine stops itself when the hardware format changes under it (a headset plugged in or out).
                center.addObserverForName(AVAudioEngineConfigurationChangeNotification, null, queue) { _ -> end(TakeInterruption.ROUTE_CHANGED) },
            )
        }

        private fun NSNotification?.numberInfo(key: String?): Long? = (this?.userInfo?.get(key) as? Number)?.toLong()

        /** About 21 ms at 48 kHz: the system may deliver larger buffers, which is fine. */
        private const val TAP_FRAMES = 1024u
        private const val TAG = "MemixVoice"
    }
}

/**
 * Where the tap's buffers go: converted to 16-bit mono, handed to the AAC encoder through the writer input, metered and counted. Written by the audio queue and
 * read by whoever finishes the take once [close] has been called. A buffer the encoder isn't ready for is dropped and counted.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class TakeSink private constructor(
    private val writer: AVAssetWriter,
    private val input: AVAssetWriterInput,
    private val buffers: PcmSampleBuffers,
    private val sampleRate: Int,
    private val logger: Logger,
) {
    val level = MutableStateFlow(0f)
    val firstSample = CompletableDeferred<Boolean>()

    @kotlin.concurrent.Volatile
    var framesWritten = 0L
        private set

    private var peak = 0
    private var meterPeak = 0
    private var lastMeterNanos = 0L
    private var firstFrameNanos = 0L
    private var firstFrameMeasured = false
    private var droppedBuffers = 0
    private val lock = NSLock()
    private var closed = false

    fun onBuffer(buffer: AVAudioPCMBuffer, time: AVAudioTime?) {
        val frames = buffer.frameLength.toInt()
        val channel = buffer.floatChannelData?.get(0) ?: return
        if (frames <= 0) return
        val bytes = ByteArray(frames * 2)
        var bufferPeak = 0
        for (index in 0 until frames) {
            val sample = (channel[index] * SHORT_SCALE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            bufferPeak = maxOf(bufferPeak, abs(sample))
            bytes[index * 2] = sample.toByte()
            bytes[index * 2 + 1] = (sample shr 8).toByte()
        }
        // Appending to a writer input after markAsFinished or cancelWriting raises an NSException, which Kotlin can't catch: the lock and the flag keep a buffer
        // that was in flight when the take ended from reaching the writer. This is an audio queue of the system's, not a real-time thread, so a lock is fine.
        lock.lock()
        try {
            if (closed) return
            if (framesWritten == 0L) noteFirstBuffer(time, frames)
            peak = maxOf(peak, bufferPeak)
            meter(bufferPeak)
            val sample = buffers.make(bytes, frames, framesWritten)
            if (sample == null || !input.readyForMoreMediaData) {
                droppedBuffers++
                sample?.let { CFRelease(it) }
                return
            }
            if (input.appendSampleBuffer(sample)) framesWritten += frames
            CFRelease(sample)
            firstSample.complete(true)
        } finally {
            lock.unlock()
        }
    }

    /**
     * No buffer reaches the writer after this returns (one that is being appended finishes first). Everything the tap wrote ([peak], [droppedBuffers], the first
     * frame's time) is read only after it, which the lock makes safe.
     */
    fun close() {
        lock.lock()
        closed = true
        lock.unlock()
    }

    // The take's first frame is when the first buffer reached the app (the audio time's host clock), or, with no host time, now minus the buffer's length.
    private fun noteFirstBuffer(time: AVAudioTime?, frames: Int) {
        if (time != null && time.hostTimeValid) {
            firstFrameNanos = MonotonicClock.hostTimeToNanos(time.hostTime)
            firstFrameMeasured = true
        } else {
            firstFrameNanos = MonotonicClock.nowNanos() - frames * NANOS_PER_SECOND / sampleRate
        }
    }

    private fun meter(bufferPeak: Int) {
        meterPeak = maxOf(meterPeak, bufferPeak)
        val now = MonotonicClock.nowNanos()
        if (now - lastMeterNanos < METER_EVERY_NANOS) return
        lastMeterNanos = now
        level.value = meterPeak / SHORT_SCALE
        meterPeak = 0
    }

    /** Read after [close]. */
    fun timing(askedAtNanos: Long): TakeTiming {
        val source = if (firstFrameMeasured) TimingSource.DEVICE_TIMESTAMP else TimingSource.ESTIMATED
        val first = if (framesWritten > 0 || firstFrameNanos != 0L) firstFrameNanos else askedAtNanos
        val inputLatencyUs = (AVAudioSession.sharedInstance().inputLatency * MICROS_PER_SECOND).toLong().coerceAtLeast(0L)
        return TakeTiming(first, source, (first - askedAtNanos) / NANOS_PER_MICRO, inputLatencyUs)
    }

    /** Finishes the file, renames it into place and says what came out; an empty take if the writer failed. */
    suspend fun finishFile(files: TakeFiles, timing: TakeTiming): RecordedTake {
        close()
        input.markAsFinished()
        suspendCancellableCoroutine { continuation -> writer.finishWritingWithCompletionHandler { continuation.resume(Unit) } }
        if (droppedBuffers > 0) logger.debug(TAG, "The encoder wasn't ready for $droppedBuffers buffer(s)")
        val renamed = writer.status == AVAssetWriterStatusCompleted && NSFileManager.defaultManager.moveItemAtURL(files.part, files.final, null)
        buffers.release()
        if (!renamed) {
            logger.error(TAG, "Finishing the take failed: ${writer.error?.code}")
            NSFileManager.defaultManager.removeItemAtURL(files.part, null)
            return RecordedTake(null, 0, timing, 0f)
        }
        // AVAssetWriter's m4a carries its encoder delay in the file's own edit list, which the reader and the composition honor: no priming to subtract.
        return RecordedTake(files.relativePath, framesWritten * MICROS_PER_SECOND / sampleRate, timing, peak / SHORT_SCALE, primingUs = 0)
    }

    /** Throws the file away (a discarded take, or one that never got a sample). */
    fun abandonFile(files: TakeFiles, timing: TakeTiming): RecordedTake {
        close()
        writer.cancelWriting()
        buffers.release()
        NSFileManager.defaultManager.removeItemAtURL(files.part, null)
        return RecordedTake(null, 0, timing, 0f)
    }

    companion object {
        fun open(files: TakeFiles, sampleRate: Int, logger: Logger): TakeSink? {
            val buffers = PcmSampleBuffers(sampleRate, channelCount = 1)
            val sink = openWith(buffers, files, sampleRate, logger)
            if (sink == null) buffers.release()
            return sink
        }

        private fun openWith(buffers: PcmSampleBuffers, files: TakeFiles, sampleRate: Int, logger: Logger): TakeSink? {
            val hint = buffers.format ?: return null
            val writer = memScoped {
                val error = alloc<ObjCObjectVar<NSError?>>()
                AVAssetWriter(files.part, AVFileTypeAppleM4A, error.ptr)
            } ?: return null
            val settings = mapOf<Any?, Any?>(
                AVFormatIDKey to kAudioFormatMPEG4AAC,
                AVSampleRateKey to sampleRate.toDouble(),
                AVNumberOfChannelsKey to 1,
                AVEncoderBitRateKey to AAC_BITRATE_BPS,
            )
            val input = AVAssetWriterInput.assetWriterInputWithMediaType(AVMediaTypeAudio, settings, sourceFormatHint = hint)
            input.setExpectsMediaDataInRealTime(true)
            if (!writer.canAddInput(input)) return null
            writer.addInput(input)
            if (!writer.startWriting()) return null
            writer.startSessionAtSourceTime(microsToCMTime(0L))
            return TakeSink(writer, input, buffers, sampleRate, logger)
        }

        private const val TAG = "MemixVoice"
        private const val AAC_BITRATE_BPS = 96_000
        private const val SHORT_SCALE = 32768f
        private const val MICROS_PER_SECOND = 1_000_000L
        private const val NANOS_PER_SECOND = 1_000_000_000L
        private const val NANOS_PER_MICRO = 1_000L
        private const val METER_EVERY_NANOS = 50_000_000L
    }
}
