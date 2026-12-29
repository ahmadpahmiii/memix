package app.memix.engine.video.voice

import android.net.Uri
import app.memix.core.domain.Logger
import app.memix.engine.video.SoundDecoder
import app.memix.engine.video.copies.CopyException
import app.memix.engine.video.copies.CopyKey
import app.memix.engine.video.copies.CopyMaker
import memix.engine.video.generated.resources.Res
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers

/** Finds where the voice is in a part of a file (L-61) and writes it down for [MappedVoiceRows]. Fails with a [CopyException]. */
internal class VoiceMaker(private val logger: Logger) {
    /** Through a ".tmp" file next to [target], renamed when whole. [onProgress] gets 0 to 1. Cancelling leaves nothing behind. */
    suspend fun make(key: CopyKey, sourceUri: Uri, target: File, onProgress: (Float) -> Unit) {
        val source = File(sourceUri.path ?: throw CopyException("Not a file: ${sourceUri.scheme}"))
        val part = File(target.path + ".tmp")
        target.parentFile?.mkdirs()
        // Loaded for this one sound: it takes about 45 MB while it is there.
        val net = VoiceNet(Res.readBytes("files/voice_net.bin"), Dispatchers.Default, WORKERS)
        val decoder = SoundDecoder(logger)
        try {
            part.outputStream().buffered().use { out ->
                VoiceFinder(net).find(
                    key.startUs,
                    key.endUs,
                    read = { stretch, fromUs -> if (!decoder.decode(source, fromUs, stretch::format, stretch::add)) throw CopyException("The sound can't be read") },
                    write = out::write,
                    onProgress = onProgress,
                )
            }
            if (!part.renameTo(target)) throw CopyException("The voice file couldn't be named")
        } catch (e: IOException) {
            throw CopyException("The voice file couldn't be written", noSpace = CopyMaker.isLowOnSpace(part), cause = e)
        } finally {
            part.delete()
        }
    }

    private companion object {
        /** The fast cores of a phone; more only wait for the slow ones. */
        const val WORKERS = 4
    }
}
