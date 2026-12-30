package app.memix.engine.video.speech

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionPart
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.system.Os
import androidx.annotation.RequiresApi
import app.memix.core.domain.Logger
import app.memix.core.domain.speech.Heard
import app.memix.engine.video.SpeechSamples
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The phone's own on-device recognizer (Android 13). Android asks for the microphone permission for it, whatever it listens to. Some recognizers leave the
 * file they are given alone and open the microphone instead: one that doesn't read is stopped at once and never asked again.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class PhoneSpeech(private val context: Context, private val ioDispatcher: CoroutineDispatcher, private val logger: Logger) {
    private var readsFiles = true

    /** Its languages (BCP 47), and whether each is on the phone already. */
    suspend fun languages(): Map<String, Boolean> {
        if (!readsFiles || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return emptyMap()
        val support = with { recognizer ->
            val answer = CompletableDeferred<RecognitionSupport?>()
            recognizer.checkRecognitionSupport(intent(), context.mainExecutor, object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) = answer.complete(support).let { }
                override fun onError(error: Int) = answer.complete(null).let { logger.debug(TAG, "No languages ($error)") }
            })
            withTimeoutOrNull(ANSWER_TIME) { answer.await() }
        } ?: return emptyMap()
        return (support.supportedOnDeviceLanguages + support.pendingOnDeviceLanguages).associateWith { false } + support.installedOnDeviceLanguages.associateWith { true }
    }

    /** True once [tag] is on the phone. */
    suspend fun download(tag: String, onProgress: (Float) -> Unit): Boolean = with { recognizer ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 13 gets it when it likes and doesn't tell; the language is there the next time.
            recognizer.triggerModelDownload(intent(tag))
            return@with false
        }
        val answer = CompletableDeferred<Boolean>()
        recognizer.triggerModelDownload(intent(tag), context.mainExecutor, object : ModelDownloadListener {
            override fun onProgress(completedPercent: Int) = onProgress(completedPercent / PERCENT)
            override fun onSuccess() = answer.complete(true).let { }
            override fun onScheduled() = answer.complete(false).let { }
            override fun onError(error: Int) = answer.complete(false).let { logger.debug(TAG, "Download failed ($error)") }
        })
        answer.await()
    } ?: false

    /** What is said in [pcm] ([SpeechSamples.RATE], one channel); null when it can't be told. */
    suspend fun listen(pcm: ShortArray, tag: String): Heard? = if (!readsFiles) null else with { recognizer ->
        coroutineScope {
            val (readEnd, writeEnd) = ParcelFileDescriptor.createPipe()
            // Phones with bigger memory pages give a pipe four times as much, so the whole sound could wait in it unread.
            Os.fcntlInt(writeEnd.fileDescriptor, SET_PIPE_SIZE, PIPE_BYTES)
            val answer = CompletableDeferred<Heard?>()
            var writtenBytes = 0
            // Long enough that a pipe nobody reads fills up, which is how one that listens to the room is found out.
            val sound = if (pcm.size < SHORTEST_SAMPLES) pcm.copyOf(SHORTEST_SAMPLES) else pcm
            recognizer.setRecognitionListener(Listener(answer))
            recognizer.startListening(
                intent(tag)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readEnd)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SpeechSamples.RATE)
                    .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE),
            )
            val feeding = launch { writeEnd.feed(sound, ioDispatcher) { writtenBytes = it } }
            val watching = launch {
                while (feeding.isActive) {
                    val before = writtenBytes
                    delay(READ_TIME)
                    if (feeding.isActive && writtenBytes == before) {
                        logger.debug(TAG, "The phone's recognizer doesn't read files")
                        readsFiles = false
                        answer.complete(null)
                    }
                }
            }
            try {
                val heard = withTimeoutOrNull(ANSWER_TIME * 3) { answer.await() }
                // An answer from a recognizer that has taken nothing out of the pipe yet, words or silence, is about the room.
                if (heard == null || writtenBytes > PIPE_BYTES) heard else null.also { readsFiles = false }
            } finally {
                recognizer.cancel()
                // Its end first: a writer that waits for a reader then ends.
                readEnd.close()
                feeding.cancel()
                watching.cancel()
            }
        }
    }

    private inner class Listener(private val answer: CompletableDeferred<Heard?>) : RecognitionListener {
        private val words = mutableListOf<String>()
        private val startsUs = mutableListOf<Long>()

        private fun take(results: Bundle) {
            val parts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) results.getParcelableArrayList(SpeechRecognizer.RECOGNITION_PARTS, RecognitionPart::class.java).orEmpty() else emptyList()
            if (parts.isEmpty()) {
                words += results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().split(BLANK).filter { it.isNotEmpty() }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                for (part in parts) {
                    words += part.formattedText ?: part.rawText
                    startsUs += part.timestampMillis * US_PER_MS
                }
            }
        }

        private fun end() = answer.complete(Heard(words.toList(), startsUs.takeIf { it.size == words.size }.orEmpty())).let { }

        override fun onSegmentResults(segmentResults: Bundle) = take(segmentResults)
        override fun onEndOfSegmentedSession() = end()

        // One that doesn't know sessions ends after the first sentence, like this.
        override fun onResults(results: Bundle) {
            take(results)
            end()
        }

        override fun onError(error: Int) {
            logger.debug(TAG, "Piece ended ($error)")
            val isSilent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (isSilent || words.isNotEmpty()) end() else answer.complete(null)
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun intent(tag: String? = null) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
        .apply {
            if (tag != null) putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) putExtra(RecognizerIntent.EXTRA_REQUEST_WORD_TIMING, true)
        }

    // Android's recognizers may only be used from the main thread, and each holds a connection until it is let go.
    // What it throws differs by phone (no permission, no such recognizer): null then, as for one that fails.
    private suspend fun <T : Any> with(use: suspend (SpeechRecognizer) -> T?): T? = withContext(Dispatchers.Main) {
        var recognizer: SpeechRecognizer? = null
        try {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            use(recognizer)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.debug(TAG, "Not on this phone (${e::class.simpleName})")
            null
        } finally {
            recognizer?.destroy()
        }
    }

    private companion object {
        const val TAG = "MemixPhoneSpeech"
        const val PERCENT = 100f
        const val US_PER_MS = 1_000L

        // Linux's F_SETPIPE_SZ, which Android doesn't name.
        const val SET_PIPE_SIZE = 1031
        const val PIPE_BYTES = 64 * 1024

        // Three seconds: 96 KB, more than the pipe holds.
        const val SHORTEST_SAMPLES = 3 * SpeechSamples.RATE
        val ANSWER_TIME = 10.seconds
        val READ_TIME = 3.seconds
        val BLANK = Regex("\\s+")
    }
}
