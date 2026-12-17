package app.memix.engine.video

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeMake

/**
 * One tick of every [CMTime] this engine makes is a microsecond, the project's own unit (CLAUDE.md rule 4), so a trim or a clip start never
 * rounds on its way into AVFoundation. (Apple's own advice is a timescale that divides the frame rate; the compositor of P7-04a1 snaps to frames itself.)
 */
private const val MICROS_TIMESCALE = 1_000_000

@OptIn(ExperimentalForeignApi::class)
internal fun microsToCMTime(timeUs: Long): CValue<CMTime> = CMTimeMake(timeUs, MICROS_TIMESCALE)

/** An invalid or indefinite time (timescale 0) reads as 0. */
@OptIn(ExperimentalForeignApi::class)
internal fun cmTimeToMicros(time: CValue<CMTime>): Long = time.useContents {
    if (timescale <= 0) 0L else value * MICROS_TIMESCALE / timescale
}
