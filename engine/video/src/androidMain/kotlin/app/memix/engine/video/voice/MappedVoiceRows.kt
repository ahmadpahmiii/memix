package app.memix.engine.video.voice

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.io.UncheckedIOException
import java.nio.channels.FileChannel

/** What [VoiceFinder] wrote, read from its file as if it were memory: the audio thread never waits for more than a page of it. */
internal class MappedVoiceRows(path: String) : VoiceRows {
    private val bytes = try {
        RandomAccessFile(File(path), "r").use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.length()) }
    } catch (e: IOException) {
        throw UncheckedIOException(e)
    }
    override val rows: Int = bytes.capacity() / VoiceNet.PITCHES

    override fun read(row: Int, into: ByteArray) {
        val from = row * VoiceNet.PITCHES
        for (pitch in into.indices) into[pitch] = bytes.get(from + pitch)
    }
}
