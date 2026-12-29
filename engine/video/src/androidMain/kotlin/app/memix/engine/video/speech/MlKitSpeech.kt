package app.memix.engine.video.speech

import android.os.ParcelFileDescriptor
import app.memix.core.domain.Logger
import app.memix.core.domain.speech.Heard
import app.memix.core.model.project.SpeechCatalog
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ML Kit's speech recognition (beta), which runs in Google's speech app on the phone and tells when each word is said. It can't list its languages, so each is asked for. Word times need the sound
 * as a stream, and a stream that comes too fast overflows, so it starts at [FASTEST] times the speed of talking and slows down when the phone says so.
 */
internal class MlKitSpeech(private val ioDispatcher: CoroutineDispatcher, private val logger: Logger) : SpeechRoute {
    override val asksMicrophone = false
    private val modeOf = ConcurrentHashMap<String, Int>()
    private var timesFasterThanSpoken = FASTEST

    override suspend fun languages(): Map<String, Boolean> = coroutineScope {
        SpeechCatalog.ASKED.map { tag -> async { statusOf(tag)?.let { tag to (it == FeatureStatus.AVAILABLE) } } }.awaitAll().filterNotNull().toMap()
    }

    // The basic recognizer runs on most phones; the advanced one only on a few, with more languages.
    private suspend fun statusOf(tag: String): Int? = MODES.firstNotNullOfOrNull { mode ->
        val status = with(tag, mode) { recognizer -> withTimeoutOrNull(ANSWER_TIME) { recognizer.checkStatus() } }
        status?.takeIf { it != FeatureStatus.UNAVAILABLE }?.also { modeOf[tag] = mode }
    }

    override suspend fun download(tag: String, onProgress: (Float) -> Unit): Boolean = with(tag, modeOf[tag] ?: return false) { recognizer ->
        var wholeBytes = 0L
        var isDone = false
        recognizer.download().catch { logger.debug(TAG, "Download failed (${it::class.simpleName})") }.collect { status ->
            when (status) {
                is DownloadStatus.DownloadStarted -> wholeBytes = status.bytesToDownload
                is DownloadStatus.DownloadProgress -> if (wholeBytes > 0) onProgress((status.totalBytesDownloaded.toFloat() / wholeBytes).coerceIn(0f, 1f))
                is DownloadStatus.DownloadFailed -> logger.debug(TAG, "Download failed (${status.e.errorCode})")
                is DownloadStatus.DownloadCompleted -> isDone = true
            }
        }
        isDone
    } ?: false

    override suspend fun listen(pcm: ShortArray, tag: String): Heard? = with(tag, modeOf[tag] ?: return null) { recognizer ->
        var withTimes = true
        repeat(TRIES) {
            val answer = hear(recognizer, pcm, withTimes)
            when (answer.errorCode) {
                null -> return@with answer.heard
                GenAiException.ErrorCode.AUDIO_BUFFER_OVERFLOW -> timesFasterThanSpoken = (timesFasterThanSpoken / 2).coerceAtLeast(1f)
                // Whatever else it was, words without their times are better than none.
                else -> withTimes = false
            }
            logger.debug(TAG, "Piece not heard (${answer.errorCode}), again at $timesFasterThanSpoken")
        }
        null
    }

    private class Answer(val heard: Heard?, val errorCode: Int?)

    private suspend fun hear(recognizer: SpeechRecognizer, pcm: ShortArray, withTimes: Boolean): Answer = coroutineScope {
        val (readEnd, writeEnd) = ParcelFileDescriptor.createPipe()
        val source = AudioSource.fromPfd(readEnd, AudioSource.Mode.STREAMING)
        val feeding = launch {
            writeEnd.feed(pcm, ioDispatcher, timesFasterThanSpoken)
            // The closed pipe ends it. Should that not be enough, it is told so.
            delay(END_TIME)
            recognizer.stopRecognition()
        }
        val words = mutableListOf<String>()
        val startsUs = mutableListOf<Long>()
        var errorCode: Int? = null
        try {
            val request = speechRecognizerRequest {
                audioSource = source
                recognitionOptions { enableWordTiming = withTimes }
            }
            val longest = (pcm.size / SAMPLES_PER_MS / timesFasterThanSpoken).toLong().milliseconds + ANSWER_TIME * 2
            withTimeoutOrNull(longest) {
                recognizer.startRecognition(request).catch { emit(SpeechRecognizerResponse.ErrorResponse(it as? GenAiException ?: GenAiException(it, GenAiException.ErrorCode.UNKNOWN))) }
                    .transformWhile { response ->
                        emit(response)
                        response !is SpeechRecognizerResponse.CompletedResponse && response !is SpeechRecognizerResponse.ErrorResponse
                    }.collect { response ->
                        when (response) {
                            is SpeechRecognizerResponse.FinalTextResponse -> {
                                val timed = response.wordTimings
                                if (timed.isEmpty()) words += response.text.split(BLANK).filter { it.isNotEmpty() } else timed.forEach {
                                    words += it.text
                                    startsUs += it.timestampMs * US_PER_MS
                                }
                            }
                            is SpeechRecognizerResponse.ErrorResponse -> errorCode = response.e.errorCode
                            else -> Unit
                        }
                    }
            } ?: run { if (words.isEmpty()) errorCode = GenAiException.ErrorCode.UNKNOWN }
        } finally {
            feeding.cancel()
            try {
                source.close()
            } catch (_: IOException) {
                // Closed already.
            }
        }
        // Some sentences with times and some without can't be told apart, so then none has.
        Answer(Heard(words, startsUs.takeIf { it.size == words.size }.orEmpty()), errorCode)
    }

    private suspend fun <T : Any> with(tag: String, mode: Int, use: suspend (SpeechRecognizer) -> T?): T? {
        val recognizer = SpeechRecognition.getClient(speechRecognizerOptions {
            locale = Locale.forLanguageTag(tag)
            preferredMode = mode
        })
        return try {
            use(recognizer)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Whatever a beta library throws means that this phone can't do it, never a crash.
            logger.debug(TAG, "Not for $tag (${(e as? GenAiException)?.errorCode ?: e::class.simpleName})")
            null
        } finally {
            recognizer.close()
        }
    }

    private companion object {
        const val TAG = "MemixMlKitSpeech"
        val MODES = listOf(SpeechRecognizerOptions.Mode.MODE_BASIC, SpeechRecognizerOptions.Mode.MODE_ADVANCED)
        const val FASTEST = 4f
        const val TRIES = 4
        const val SAMPLES_PER_MS = 16
        const val US_PER_MS = 1_000L
        val ANSWER_TIME = 10.seconds
        val END_TIME = 3.seconds
        val BLANK = Regex("\\s+")
    }
}
