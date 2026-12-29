package app.memix.engine.video.speech

import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.speech.Heard
import app.memix.core.domain.speech.SoundPiece
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.core.domain.speech.SpeechWriter
import app.memix.core.domain.speech.sortedForUser
import app.memix.core.model.project.MediaRef
import app.memix.engine.video.IosAppFiles
import app.memix.engine.video.SpeechSamples
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVLinearPCMBitDepthKey
import platform.AVFAudio.AVLinearPCMIsBigEndianKey
import platform.AVFAudio.AVLinearPCMIsFloatKey
import platform.AVFAudio.AVLinearPCMIsNonInterleavedKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderTrackOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.tracksWithMediaType
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.CoreFoundation.CFRelease
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeRangeMake
import platform.Foundation.NSError
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.localeIdentifier
import platform.Foundation.localizedStringForLocaleIdentifier
import platform.Foundation.preferredLanguages
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.Speech.SFTranscriptionSegment

/**
 * Auto captions on iPhone (L-56) with Apple's speech recognition, only in the languages it knows on the phone itself: a request that would go to Apple's servers is never made. iOS asks the user
 * once whether the app may write down speech; nothing can be downloaded from here, a language comes with its keyboard in the phone's Settings.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosSpeechWriter(private val logger: Logger) : SpeechWriter {
    override suspend fun languages(): List<SpeechLanguage> = withContext(Dispatchers.Default) {
        SFSpeechRecognizer.supportedLocales().filterIsInstance<NSLocale>()
            .filter { SFSpeechRecognizer(it).supportsOnDeviceRecognition }
            .map { locale -> SpeechLanguage(locale.localeIdentifier.replace('_', '-'), nameOf(locale), isReady = true) }
            .sortedForUser(NSLocale.preferredLanguages.filterIsInstance<String>())
    }

    override suspend fun download(language: SpeechLanguage, onProgress: (Float) -> Unit): Outcome<Unit> = Outcome.Failure(AppError.NotFound)

    override suspend fun write(source: MediaRef, piece: SoundPiece, language: SpeechLanguage): Outcome<Heard> = withContext(Dispatchers.Default) {
        val url = source.cachedCopyPath?.let { IosAppFiles.existingFile(it) } ?: return@withContext Outcome.Failure(AppError.NotFound)
        if (!isAllowed()) return@withContext Outcome.Failure(AppError.NotAllowed)
        val recognizer = SFSpeechRecognizer(NSLocale(language.tag))
        val request = SFSpeechAudioBufferRecognitionRequest().apply {
            requiresOnDeviceRecognition = true
            shouldReportPartialResults = false
            addsPunctuation = true
        }
        val answer = CompletableDeferred<Heard?>()
        val task = recognizer.recognitionTaskWithRequest(request) { result, error ->
            when {
                result != null && result.isFinal() -> {
                    val segments = result.bestTranscription.segments.filterIsInstance<SFTranscriptionSegment>()
                    answer.complete(Heard(segments.map { it.substring }, segments.map { (it.timestamp * MICROS_PER_SECOND).toLong() }))
                }
                error != null -> {
                    logger.debug(TAG, "Piece ended (${error.domain} ${error.code})")
                    answer.complete(if (error.code == NO_SPEECH) Heard(emptyList()) else null)
                }
            }
        }
        try {
            val isRead = feed(url, piece, request)
            request.endAudio()
            val heard = if (isRead) withTimeoutOrNull(ANSWER_TIME) { answer.await() } else null
            if (heard != null) Outcome.Success(heard) else Outcome.Failure(AppError.Unexpected(IllegalStateException("The sound can't be written down")))
        } finally {
            task.cancel()
        }
    }

    // The answer is remembered by iOS, so only the very first time shows its question.
    private suspend fun isAllowed(): Boolean = suspendCancellableCoroutine { waiting ->
        SFSpeechRecognizer.requestAuthorization { status -> waiting.resume(status == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized) }
    }

    private suspend fun feed(url: NSURL, piece: SoundPiece, request: SFSpeechAudioBufferRecognitionRequest): Boolean {
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        val track = asset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack ?: return false
        val reader = memScoped { AVAssetReader(asset, alloc<ObjCObjectVar<NSError?>>().ptr) } ?: return false
        val output = AVAssetReaderTrackOutput(track, pcmSettings())
        if (!reader.canAddOutput(output)) return false
        reader.addOutput(output)
        reader.timeRange = CMTimeRangeMake(CMTimeMake(piece.fromUs, MICROS_PER_SECOND.toInt()), CMTimeMake(piece.untilUs - piece.fromUs, MICROS_PER_SECOND.toInt()))
        if (!reader.startReading()) return false
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val isMore = autoreleasepool {
                    val sample = output.copyNextSampleBuffer() ?: return@autoreleasepool false
                    request.appendAudioSampleBuffer(sample)
                    CFRelease(sample)
                    true
                }
                if (!isMore) return true
            }
        } finally {
            reader.cancelReading()
        }
    }

    private fun pcmSettings(): Map<Any?, Any?> = mapOf(
        AVFormatIDKey to kAudioFormatLinearPCM,
        AVLinearPCMBitDepthKey to 16,
        AVLinearPCMIsFloatKey to false,
        AVLinearPCMIsBigEndianKey to false,
        AVLinearPCMIsNonInterleavedKey to false,
        AVSampleRateKey to SpeechSamples.RATE.toDouble(),
        AVNumberOfChannelsKey to 1,
    )

    private fun nameOf(locale: NSLocale): String = locale.localizedStringForLocaleIdentifier(locale.localeIdentifier).replaceFirstChar { it.titlecase() }

    private companion object {
        const val TAG = "MemixSpeech"
        const val MICROS_PER_SECOND = 1_000_000L

        // "No speech detected", the way Apple's recognizer says that a piece holds no words.
        const val NO_SPEECH = 1110L
        val ANSWER_TIME = 30.seconds
    }
}
