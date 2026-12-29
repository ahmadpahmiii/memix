package app.memix.engine.video.speech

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
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * Auto captions on Android (L-56), always on the phone itself. Two routes lead to Google's recognizers: ML Kit ([MlKitSpeech]), made for files, and for the languages it doesn't have the phone's
 * own on-device recognizer ([PhoneSpeech], Android 13). The one that goes to a server is never asked.
 */
internal class AndroidSpeechWriter(private val context: Context, private val ioDispatcher: CoroutineDispatcher, private val logger: Logger) : SpeechWriter {
    private val routes = listOfNotNull(MlKitSpeech(ioDispatcher, logger), if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) PhoneSpeech(context, ioDispatcher, logger) else null)

    // Which route has a language, by its tag.
    private var routeOf = emptyMap<String, SpeechRoute>()

    override suspend fun languages(): List<SpeechLanguage> = withContext(ioDispatcher) {
        val found = linkedMapOf<String, Pair<SpeechRoute, Boolean>>()
        for (route in routes) for ((tag, isReady) in route.languages()) if (tag !in found) found[tag] = route to isReady
        routeOf = found.mapValues { it.value.first }
        val locales = context.resources.configuration.locales
        found.map { (tag, how) -> SpeechLanguage(tag, nameOf(tag), how.second, how.first.asksMicrophone) }.sortedForUser(List(locales.size()) { locales[it].toLanguageTag() })
    }

    override suspend fun download(language: SpeechLanguage, onProgress: (Float) -> Unit): Outcome<Unit> {
        val route = routeOf[language.tag] ?: return Outcome.Failure(AppError.NotFound)
        return if (route.download(language.tag, onProgress)) Outcome.Success(Unit) else Outcome.Failure(AppError.Offline)
    }

    override suspend fun write(source: MediaRef, piece: SoundPiece, language: SpeechLanguage): Outcome<Heard> {
        val route = routeOf[language.tag] ?: return Outcome.Failure(AppError.NotFound)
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

/** One way to a recognizer on the phone. */
internal interface SpeechRoute {
    /** Whether the phone wants the microphone permission for it, though it only reads what it is given. */
    val asksMicrophone: Boolean

    /** Its languages (BCP 47), and whether each is on the phone already. */
    suspend fun languages(): Map<String, Boolean>

    /** True once [tag] is on the phone. */
    suspend fun download(tag: String, onProgress: (Float) -> Unit): Boolean

    /** What is said in [pcm] ([SpeechSamples.RATE], one channel); null when it can't be told. */
    suspend fun listen(pcm: ShortArray, tag: String): Heard?
}

/**
 * Writes [pcm] into this end of a pipe, then closes it, which tells the other side that the sound is over. [timesFasterThanSpoken] holds it back; null is as fast as the other side reads.
 * [onWritten] tells how many bytes went in so far. Does nothing more once the other side has closed.
 */
internal suspend fun ParcelFileDescriptor.feed(pcm: ShortArray, ioDispatcher: CoroutineDispatcher, timesFasterThanSpoken: Float? = null, onWritten: (Int) -> Unit = {}) {
    val bytes = ByteBuffer.allocate(pcm.size * Short.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).also { it.asShortBuffer().put(pcm) }.array()
    try {
        ParcelFileDescriptor.AutoCloseOutputStream(this).use { stream ->
            for (from in bytes.indices step CHUNK_BYTES) {
                val count = minOf(CHUNK_BYTES, bytes.size - from)
                runInterruptible(ioDispatcher) { stream.write(bytes, from, count) }
                onWritten(from + count)
                if (timesFasterThanSpoken != null) delay((CHUNK_MS / timesFasterThanSpoken).toLong().milliseconds)
            }
        }
    } catch (_: IOException) {
        // The recognizer has closed its end: it has heard enough, or failed and says so itself.
    }
}

private const val CHUNK_MS = 100
private const val CHUNK_BYTES = SpeechSamples.RATE / 1000 * CHUNK_MS * Short.SIZE_BYTES
