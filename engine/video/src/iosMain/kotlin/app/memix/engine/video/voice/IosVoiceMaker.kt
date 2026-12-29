package app.memix.engine.video.voice

import app.memix.core.domain.speech.VoiceLoudness
import app.memix.core.model.project.KeptSound
import app.memix.engine.video.cmTimeToMicros
import app.memix.engine.video.copies.CopyException
import app.memix.engine.video.copies.CopyKey
import app.memix.engine.video.copies.readPcm
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.plus
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import memix.engine.video.generated.resources.Res
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.CoreMedia.CMBlockBufferCopyDataBytes
import platform.CoreMedia.CMSampleBufferGetDataBuffer
import platform.CoreMedia.CMSampleBufferGetNumSamples
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingMappedAlways
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfFile
import platform.posix.ENOSPC
import platform.posix.FILE
import platform.posix.SEEK_SET
import platform.posix.errno
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fseek
import platform.posix.fwrite
import platform.posix.memcpy

/**
 * Makes the sound of a clip that keeps only its voice or only the rest (L-61): finds where the voice is ([VoiceFinder], kept beside it for the other choice), then writes the sound that is
 * left as a WAV file. Android filters while it plays; the system's audio tap here can't look ahead, and the sound would come 85 ms late. Fails with a [CopyException].
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosVoiceMaker {
    /**
     * Writes what [key] asks for of [source] to [targetPath]; [foundPath] is where the voice of [found]'s part is written down, or will be. Cancelling leaves nothing half done behind.
     * [onProgress] gets 0 to 1.
     */
    suspend fun make(key: CopyKey, kept: KeptSound, source: NSURL, found: CopyKey, foundPath: String, targetPath: String, onProgress: (Float) -> Unit) = withContext(Dispatchers.Default) {
        val asset = AVURLAsset(source, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val isFound = NSFileManager.defaultManager.fileExistsAtPath(foundPath)
        if (!isFound) writeWhole(foundPath) { file -> find(asset, found, file) { onProgress(it * FINDING_SHARE) } }
        val before = if (isFound) 0f else FINDING_SHARE
        val rows = MappedVoiceRows(NSData.dataWithContentsOfFile(foundPath, NSDataReadingMappedAlways, null) ?: throw CopyException("Where the voice is can't be read"))
        writeWhole(targetPath) { file -> filter(asset, key, kept, found, rows, file) { onProgress(before + it * (1f - before)) } }
    }

    /** How loud the voice is in a part of [source] (L-67). */
    suspend fun loudness(source: NSURL, fromUs: Long, untilUs: Long, onProgress: (Float) -> Unit): VoiceLoudness = withContext(Dispatchers.Default) {
        val asset = AVURLAsset(source, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        finder().loudness(fromUs, untilUs, { stretch, atUs -> read(asset, stretch, atUs) }, onProgress)
    }

    // Loaded for one sound: it takes about 45 MB while it is there.
    private suspend fun finder() = VoiceFinder(VoiceNet(Res.readBytes("files/voice_net.bin"), Dispatchers.Default, WORKERS))

    private suspend fun find(asset: AVURLAsset, part: CopyKey, file: OpenFile, onProgress: (Float) -> Unit) {
        finder().find(part.startUs, part.endUs, { stretch, fromUs -> read(asset, stretch, fromUs) }, { rows, from, count -> file.write(rows, from, count) }, onProgress)
    }

    private suspend fun filter(asset: AVURLAsset, key: CopyKey, kept: KeptSound, found: CopyKey, rows: VoiceRows, file: OpenFile, onProgress: (Float) -> Unit) {
        // One more than fits, so the file is never a hair shorter than the clip.
        val total = (key.spanUs * SoundStretch.RATE / MICROS_PER_SECOND).toInt() + 1
        file.write(wavHeader(total), 0, HEADER_BYTES)
        val filter = VoiceFilter(kept, rows, SoundStretch.RATE, 2) { frame -> key.startUs - found.startUs + frame * MICROS_PER_SECOND / SoundStretch.RATE }
        var written = 0
        fun write(samples: FloatArray, frames: Int) {
            // Of a clip that plays backward the first sound comes last.
            file.seek(HEADER_BYTES + (if (key.reversed) total - written - frames else written) * BYTES_PER_FRAME.toLong())
            file.write(ByteArray(frames * BYTES_PER_FRAME).also { bytes ->
                for (frame in 0 until frames) for (side in 0 until 2) {
                    val sample = (samples[frame * 2 + side] * FULL).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    val at = (if (key.reversed) frames - 1 - frame else frame) * BYTES_PER_FRAME + side * 2
                    bytes[at] = sample.toByte()
                    bytes[at + 1] = (sample shr 8).toByte()
                }
            }, 0, frames * BYTES_PER_FRAME)
            written += frames
        }
        for (from in 0 until total step CHUNK_FRAMES) {
            val fromUs = key.startUs + from * MICROS_PER_SECOND / SoundStretch.RATE
            val stretch = SoundStretch(fromUs, fromUs + CHUNK_FRAMES * MICROS_PER_SECOND / SoundStretch.RATE)
            read(asset, stretch, fromUs)
            val sides = stretch.sides(min(CHUNK_FRAMES, total - from))
            val samples = FloatArray(sides[0].size * 2) { sides[it % 2][it / 2] }
            write(samples, filter.process(samples, sides[0].size))
            onProgress(min(1f, (from + CHUNK_FRAMES).toFloat() / total))
        }
        val last = FloatArray(filter.delayFrames * 2)
        write(last, filter.drain(last))
    }

    private suspend fun read(asset: AVURLAsset, stretch: SoundStretch, fromUs: Long) {
        coroutineContext.ensureActive()
        stretch.format(SoundStretch.RATE, 2)
        var samples = ShortArray(0)
        val hasSound = readPcm(asset, fromUs, stretch.untilUs - fromUs) { buffer ->
            val count = CMSampleBufferGetNumSamples(buffer).toInt() * 2
            if (samples.size < count) samples = ShortArray(count)
            val block = CMSampleBufferGetDataBuffer(buffer)
            if (count == 0 || block == null) return@readPcm true
            if (samples.usePinned { CMBlockBufferCopyDataBytes(block, 0u, (count * 2).convert(), it.addressOf(0)) } != 0) throw CopyException("The sound can't be read")
            stretch.add(samples, count, cmTimeToMicros(CMSampleBufferGetPresentationTimeStamp(buffer)))
        }
        if (!hasSound) throw CopyException("The file has no sound")
    }

    // Through a ".part" file that gets its name when it is whole.
    private inline fun writeWhole(path: String, write: (OpenFile) -> Unit) {
        val part = "$path.part"
        val files = NSFileManager.defaultManager
        try {
            val file = OpenFile(part)
            try {
                write(file)
            } finally {
                file.close()
            }
            files.removeItemAtPath(path, null)
            if (!files.moveItemAtPath(part, toPath = path, error = null)) throw CopyException("The sound couldn't be named")
        } finally {
            files.removeItemAtPath(part, null)
        }
    }

    // 16-bit stereo; the sizes are filled in before the samples.
    private fun wavHeader(frames: Int): ByteArray {
        val bytes = ByteArray(HEADER_BYTES)
        var at = 0
        fun text(value: String) = value.forEach { bytes[at++] = it.code.toByte() }
        fun number(value: Int, size: Int) = repeat(size) { bytes[at++] = (value shr (it * 8)).toByte() }
        val dataBytes = frames * BYTES_PER_FRAME
        text("RIFF"); number(HEADER_BYTES - 8 + dataBytes, 4); text("WAVE")
        text("fmt "); number(16, 4); number(1, 2); number(2, 2)
        number(SoundStretch.RATE, 4); number(SoundStretch.RATE * BYTES_PER_FRAME, 4); number(BYTES_PER_FRAME, 2); number(16, 2)
        text("data"); number(dataBytes, 4)
        return bytes
    }

    private class OpenFile(path: String) {
        private val file: CPointer<FILE> = fopen(path, "wb") ?: throw failure()

        fun seek(at: Long) {
            if (fseek(file, at.convert(), SEEK_SET) != 0) throw failure()
        }

        fun write(bytes: ByteArray, from: Int, count: Int) {
            if (count == 0) return
            if (bytes.usePinned { fwrite(it.addressOf(from), 1u, count.convert(), file) } != count.convert<platform.posix.size_t>()) throw failure()
        }

        fun close() {
            fclose(file)
        }

        private fun failure() = errno.let { CopyException("The sound couldn't be written ($it)", noSpace = it == ENOSPC) }
    }

    private class MappedVoiceRows(private val data: NSData) : VoiceRows {
        private val bytes = checkNotNull(data.bytes) { "An empty voice file" }.reinterpret<kotlinx.cinterop.ByteVar>()
        override val rows: Int = data.length.toInt() / VoiceNet.PITCHES

        override fun read(row: Int, into: ByteArray) {
            into.usePinned { memcpy(it.addressOf(0), bytes + row.toLong() * VoiceNet.PITCHES, VoiceNet.PITCHES.convert()) }
        }
    }

    private companion object {
        const val WORKERS = 4
        const val FINDING_SHARE = 0.9f
        const val MICROS_PER_SECOND = 1_000_000L
        const val HEADER_BYTES = 44
        const val BYTES_PER_FRAME = 4
        const val FULL = 32_768f

        /** Ten seconds, so every chunk starts on a whole µs. */
        const val CHUNK_FRAMES = 10 * SoundStretch.RATE
    }
}
