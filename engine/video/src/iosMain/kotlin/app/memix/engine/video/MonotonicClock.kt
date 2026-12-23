package app.memix.engine.video

import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioTime
import platform.posix.CLOCK_UPTIME_RAW
import platform.posix.clock_gettime_nsec_np

/**
 * The monotonic clock the voiceover is placed with (P3-08): the preview's `sampleClock()` and the recorder's first-sample time are both read from it, so
 * their difference is real time. It is `CLOCK_UPTIME_RAW`, which counts the same ticks as `mach_absolute_time` (the unit of `AVAudioTime.hostTime`) in
 * nanoseconds and doesn't tick while the phone sleeps, which no take or preview spans.
 */
@OptIn(ExperimentalForeignApi::class)
internal object MonotonicClock {
    fun nowNanos(): Long = clock_gettime_nsec_np(CLOCK_UPTIME_RAW.toUInt()).toLong()

    /** [hostTime], as an `AVAudioTime` reports it (mach ticks), in nanoseconds on this clock. */
    fun hostTimeToNanos(hostTime: ULong): Long = (AVAudioTime.secondsForHostTime(hostTime) * NANOS_PER_SECOND).toLong()

    private const val NANOS_PER_SECOND = 1_000_000_000.0
}
