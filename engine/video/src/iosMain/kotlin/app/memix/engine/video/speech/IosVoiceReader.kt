package app.memix.engine.video.speech

import app.memix.core.domain.Logger
import app.memix.core.domain.speech.ReadingLine
import app.memix.core.domain.speech.ReadingVoice
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.core.domain.speech.VoiceReader
import app.memix.core.domain.speech.sortedForUser
import app.memix.engine.video.IosAppFiles
import app.memix.engine.video.wavHeader
import kotlin.time.Duration.Companion.seconds
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesisVoiceTraitIsNoveltyVoice
import platform.AVFAudio.AVSpeechSynthesisVoiceTraitIsPersonalVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.Foundation.NSData
import platform.Foundation.NSLocale
import platform.Foundation.dataWithBytes
import platform.Foundation.localizedStringForLocaleIdentifier
import platform.Foundation.preferredLanguages
import platform.Foundation.writeToURL

/**
 * Read aloud on iPhone (L-57), with the voices iOS has on the phone; all of them work without a connection. The user's own Personal Voice is never offered. The funny voices (Bells, Bubbles) come last.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosVoiceReader(private val logger: Logger) : VoiceReader {
    override suspend fun voices(): Map<SpeechLanguage, List<ReadingVoice>> = withContext(Dispatchers.Default) {
        val byTag = AVSpeechSynthesisVoice.speechVoices().filterIsInstance<AVSpeechSynthesisVoice>()
            .filterNot { it.has(AVSpeechSynthesisVoiceTraitIsPersonalVoice) }
            .sortedWith(compareBy<AVSpeechSynthesisVoice> { it.has(AVSpeechSynthesisVoiceTraitIsNoveltyVoice) }.thenByDescending { it.quality }.thenBy { it.name })
            .groupBy { it.language }
        byTag.keys.map { SpeechLanguage(it, nameOf(it), isReady = true) }
            .sortedForUser(NSLocale.preferredLanguages.filterIsInstance<String>())
            .associateWith { language -> byTag.getValue(language.tag).map { ReadingVoice(it.identifier, it.name) } }
    }

    override suspend fun read(lines: List<ReadingLine>, voice: ReadingVoice, onProgress: (Float) -> Unit) = withContext(Dispatchers.Main) {
        val chosen = AVSpeechSynthesisVoice.voiceWithIdentifier(voice.id) ?: return@withContext logger.debug(TAG, "The voice is gone")
        val synthesizer = AVSpeechSynthesizer()
        try {
            for ((index, line) in lines.withIndex()) {
                onProgress(index.toFloat() / lines.size)
                val sound = synthesizer.say(line.text, chosen) ?: continue
                val file = IosAppFiles.newFile(line.destination)
                if (file == null || !sound.usePinned { NSData.dataWithBytes(it.addressOf(0), sound.size.convert()) }.writeToURL(file, atomically = true)) logger.debug(TAG, "The reading can't be written")
            }
        } finally {
            synthesizer.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
        }
    }

    // The whole WAV file, or null when the voice said nothing. The voice comes in pieces on a thread of the system's; an empty one is the end.
    private suspend fun AVSpeechSynthesizer.say(text: String, voice: AVSpeechSynthesisVoice): ByteArray? {
        val pieces = Channel<Piece>(Channel.UNLIMITED)
        writeUtterance(AVSpeechUtterance(string = text).apply { this.voice = voice }) { buffer -> pieces.trySend((buffer as? AVAudioPCMBuffer).toPiece()) }
        val said = mutableListOf<Piece>()
        while (true) {
            // Some voices never say that they are done.
            val piece = withTimeoutOrNull(if (said.isEmpty()) FIRST_ANSWER else NEXT_ANSWER) { pieces.receive() } ?: break
            if (piece.samples.isEmpty()) break
            said += piece
        }
        val rate = said.firstOrNull()?.rate ?: return null
        val header = wavHeader(said.sumOf { it.samples.size }, rate, channels = 1)
        val file = header.copyOf(header.size + said.sumOf { it.samples.size })
        said.fold(header.size) { at, piece ->
            piece.samples.copyInto(file, at)
            at + piece.samples.size
        }
        return file
    }

    // 16-bit samples of the first channel; a voice speaks in one.
    private fun AVAudioPCMBuffer?.toPiece(): Piece {
        val whole = this?.int16ChannelData?.get(0)
        val parts = this?.floatChannelData?.get(0)
        val sampleAt: (Int) -> Int = when {
            whole != null -> { index -> whole[index].toInt() }
            parts != null -> { index -> (parts[index] * SHORT_SCALE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()) }
            else -> return Piece(ByteArray(0), rate = 0)
        }
        val frames = this?.frameLength?.toInt() ?: 0
        val bytes = ByteArray(frames * 2)
        for (index in 0 until frames) {
            val sample = sampleAt(index)
            bytes[index * 2] = sample.toByte()
            bytes[index * 2 + 1] = (sample shr 8).toByte()
        }
        return Piece(bytes, this?.format?.sampleRate?.toInt() ?: 0)
    }

    private class Piece(val samples: ByteArray, val rate: Int)

    private fun AVSpeechSynthesisVoice.has(trait: ULong): Boolean = voiceTraits and trait != 0uL

    private fun nameOf(tag: String): String = NSLocale(tag).let { it.localizedStringForLocaleIdentifier(tag).replaceFirstChar { first -> first.titlecase() } }

    private companion object {
        const val TAG = "VoiceReader"
        const val SHORT_SCALE = 32_767f
        val FIRST_ANSWER = 10.seconds
        val NEXT_ANSWER = 2.seconds
    }
}
