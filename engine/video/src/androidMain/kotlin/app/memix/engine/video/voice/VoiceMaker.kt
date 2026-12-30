package app.memix.engine.video.voice

import android.net.Uri
import app.memix.core.domain.Logger
import app.memix.core.domain.speech.VoiceLoudness
import app.memix.engine.video.SoundDecoder
import app.memix.engine.video.copies.CopyException
import app.memix.engine.video.copies.CopyKey
import app.memix.engine.video.copies.CopyMaker
import memix.engine.video.generated.resources.Res
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers

/** Finds where the voice is in a part of a file and writes it down for [MappedVoiceRows] (L-61), or tells how loud it is (L-67). Fails with a [CopyException]. */
internal class VoiceMaker(private val logger: Logger) {
    /** Through a ".tmp" file next to [target], renamed when whole. [onProgress] gets 0 to 1. Cancelling leaves nothing behind. */
    suspend fun make(key: CopyKey, sourceUri: Uri, target: File, onProgress: (Float) -> Unit) {
        val source = File(sourceUri.path ?: throw CopyException("Not a file: ${sourceUri.scheme}"))
        val part = File(target.path + ".tmp")
        target.parentFile?.mkdirs()
        try {
            part.outputStream().buffered().use { out -> finder().find(key.startUs, key.endUs, reader(source), write = out::write, onProgress = onProgress) }
            if (!part.renameTo(target)) throw CopyException("The voice file couldn't be named")
        } catch (e: IOException) {
            throw CopyException("The voice file couldn't be written", noSpace = CopyMaker.isLowOnSpace(part), cause = e)
        } finally {
            part.delete()
        }
    }

    /** How loud the voice is in a part of [source] (L-67). Fails with a [CopyException]. */
    suspend fun loudness(source: File, fromUs: Long, untilUs: Long, onProgress: (Float) -> Unit): VoiceLoudness = finder().loudness(fromUs, untilUs, reader(source), onProgress)

    // Loaded for one sound: it takes about 45 MB while it is there.
    private suspend fun finder() = VoiceFinder(VoiceNet(Res.readBytes("files/voice_net.bin"), Dispatchers.Default, WORKERS))

    private fun reader(source: File): suspend (SoundStretch, Long) -> Unit {
        val decoder = SoundDecoder(logger)
        return { stretch, fromUs -> if (!decoder.decode(source, fromUs, stretch::format, stretch::add)) throw CopyException("The sound can't be read") }
    }

    private companion object {
        /** The fast cores of a phone; more only wait for the slow ones. */
        const val WORKERS = 4
    }
}
