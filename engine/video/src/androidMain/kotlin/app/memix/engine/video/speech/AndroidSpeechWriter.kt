package app.memix.engine.video.speech

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.speech.Heard
import app.memix.core.domain.speech.SoundPiece
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.core.domain.speech.SpeechWriter
import app.memix.core.domain.speech.sortedForUser
import app.memix.core.model.project.MediaRef
import app.memix.engine.video.SoundDecoder
import app.memix.engine.video.SpeechSamples
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * Auto captions on Android (L-56), always on the phone itself, with its own on-device recognizer ([PhoneSpeech], Android 13). The one that goes to a server is never asked. ML Kit's speech
 * recognition isn't used: its terms want an app for adults only (docs/ux/specs/L-56-auto-captions.md → How it listens).
 */
@SuppressLint("NewApi") // [phone] is there from Android 13 on, which lint can't tell from it not being null.
internal class AndroidSpeechWriter(private val context: Context, private val ioDispatcher: CoroutineDispatcher, private val logger: Logger) : SpeechWriter {
    private val phone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) PhoneSpeech(context, ioDispatcher, logger) else null

    override suspend fun languages(): List<SpeechLanguage> = withContext(ioDispatcher) {
        val locales = context.resources.configuration.locales
        phone?.languages().orEmpty().map { (tag, isReady) -> SpeechLanguage(tag, nameOf(tag), isReady, asksMicrophone = true) }.sortedForUser(List(locales.size()) { locales[it].toLanguageTag() })
    }

    override suspend fun download(language: SpeechLanguage, onProgress: (Float) -> Unit): Outcome<Unit> {
        val route = phone ?: return Outcome.Failure(AppError.NotFound)
        return if (route.download(language.tag, onProgress)) Outcome.Success(Unit) else Outcome.Failure(AppError.Offline)
    }

    override suspend fun write(source: MediaRef, piece: SoundPiece, language: SpeechLanguage): Outcome<Heard> {
        val route = phone ?: return Outcome.Failure(AppError.NotFound)
        val file = source.cachedCopyPath?.let { File(context.filesDir, it) }?.takeIf { it.isFile } ?: return Outcome.Failure(AppError.NotFound)
        val samples = SpeechSamples(piece.fromUs, piece.untilUs)
        val isDecoded = withContext(ioDispatcher) { SoundDecoder(logger).decode(file, piece.fromUs, samples::format, samples::add) }
        val heard = if (isDecoded) route.listen(samples.pcm(SILENCE_AFTER), language.tag) else null
        return if (heard != null) Outcome.Success(heard) else Outcome.Failure(AppError.Unexpected(IllegalStateException("The sound can't be written down")))
    }

    private fun nameOf(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }

    private companion object {
        const val SILENCE_AFTER = SpeechSamples.RATE / 2
    }
}

/**
 * Writes [pcm] into this end of a pipe, as fast as the other side reads, then closes it, which tells the other side that the sound is over. [onWritten] tells how many bytes went in so far. Does nothing more once the other side has closed.
 */
internal suspend fun ParcelFileDescriptor.feed(pcm: ShortArray, ioDispatcher: CoroutineDispatcher, onWritten: (Int) -> Unit) {
    val bytes = ByteBuffer.allocate(pcm.size * Short.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).also { it.asShortBuffer().put(pcm) }.array()
    try {
        ParcelFileDescriptor.AutoCloseOutputStream(this).use { stream ->
            for (from in bytes.indices step CHUNK_BYTES) {
                val count = minOf(CHUNK_BYTES, bytes.size - from)
                runInterruptible(ioDispatcher) { stream.write(bytes, from, count) }
                onWritten(from + count)
            }
        }
    } catch (_: IOException) {
        // The recognizer has closed its end: it has heard enough, or failed and says so itself.
    }
}

private const val CHUNK_MS = 100
private const val CHUNK_BYTES = SpeechSamples.RATE / 1000 * CHUNK_MS * Short.SIZE_BYTES
