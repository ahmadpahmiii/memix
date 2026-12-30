package app.memix.engine.video.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import app.memix.core.domain.Logger
import app.memix.core.domain.speech.ReadingLine
import app.memix.core.domain.speech.ReadingVoice
import app.memix.core.domain.speech.SpeechLanguage
import app.memix.core.domain.speech.VoiceReader
import app.memix.core.domain.speech.sortedForUser
import java.io.File
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Read aloud on Android (L-57), with Google's text-to-speech engine and only with its voices that need no connection. Other makers' engines are left out: nobody read their terms
 * (docs/ux/specs/L-57-read-aloud.md → The switch). The engine runs for one call and is let go again: it is another app's service.
 */
internal class AndroidVoiceReader(private val context: Context, private val ioDispatcher: CoroutineDispatcher, private val logger: Logger) : VoiceReader {
    override suspend fun voices(): Map<SpeechLanguage, List<ReadingVoice>> = withEngine { engine ->
        val byTag = engine.voicesOnPhone().sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.name }).groupBy { tagOf(it.locale) }
        val locales = context.resources.configuration.locales
        byTag.keys.map { SpeechLanguage(it, nameOf(it), isReady = true) }
            .sortedForUser(List(locales.size()) { locales[it].toLanguageTag() })
            .associateWith { language -> byTag.getValue(language.tag).map { ReadingVoice(it.name, name = null) } }
    } ?: emptyMap()

    override suspend fun read(lines: List<ReadingLine>, voice: ReadingVoice, onProgress: (Float) -> Unit) {
        withEngine { engine ->
            val chosen = engine.voicesOnPhone().firstOrNull { it.name == voice.id }
            if (chosen == null || engine.setVoice(chosen) != TextToSpeech.SUCCESS) return@withEngine logger.debug(TAG, "The voice is gone")
            val ends = Ends()
            engine.setOnUtteranceProgressListener(ends)
            for ((index, line) in lines.withIndex()) {
                onProgress(index.toFloat() / lines.size)
                val file = File(context.filesDir, line.destination).also { it.parentFile?.mkdirs() }
                if (!engine.say(line.text, file, ends)) file.delete()
            }
        }
    }

    // Whether the whole line is in the file. An engine that never answers doesn't hold the user for longer than ANSWER_TIME.
    private suspend fun TextToSpeech.say(text: String, file: File, ends: Ends): Boolean {
        val end = ends.waitFor(file.name)
        if (synthesizeToFile(text.take(TextToSpeech.getMaxSpeechInputLength()), null, file, file.name) != TextToSpeech.SUCCESS) return false
        return withTimeoutOrNull(ANSWER_TIME) { end.await() } ?: false
    }

    private suspend fun <T> withEngine(work: suspend (TextToSpeech) -> T): T? = withContext(ioDispatcher) {
        val started = CompletableDeferred<Boolean>()
        val engine = TextToSpeech(context, { status -> started.complete(status == TextToSpeech.SUCCESS) }, GOOGLE)
        try {
            // On a phone without it Android starts another one instead. shortcut: it also does when Google's is there but can't be reached, which an app isn't told; until Android tells it.
            val isGoogle = withTimeoutOrNull(START_TIME) { started.await() } == true && engine.engines.any { it.name == GOOGLE }
            if (isGoogle) work(engine) else null.also { logger.debug(TAG, "Google's text-to-speech engine didn't start") }
        } finally {
            engine.shutdown()
        }
    }

    // An engine that breaks answers null.
    @Suppress("USELESS_ELVIS")
    private fun TextToSpeech.voicesOnPhone(): List<Voice> {
        val found = (voices ?: emptySet<Voice>()).filter { !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
        // Google's engine lists the default voice of a language a second time under the name of the language.
        return found.groupBy { tagOf(it.locale) }.values.flatMap { all -> all.filterNot { LANGUAGE_ONLY in it.features.orEmpty() }.ifEmpty { all } }
    }

    // Some engines still name languages and countries with three letters.
    private fun tagOf(locale: Locale): String {
        val language = if (locale.language.length == 3) TWO_LETTERS[locale.language] ?: locale.language else locale.language
        val country = if (locale.country.length == 3) TWO_LETTER_COUNTRIES[locale.country] ?: locale.country else locale.country
        return Locale.forLanguageTag("$language-$country".removeSuffix("-")).toLanguageTag()
    }

    private fun nameOf(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }

    /** Hears from the engine, on its own thread, how each line ended. */
    private class Ends : UtteranceProgressListener() {
        @Volatile
        private var waiting: Pair<String, CompletableDeferred<Boolean>>? = null

        fun waitFor(id: String): CompletableDeferred<Boolean> = CompletableDeferred<Boolean>().also { waiting = id to it }

        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) = end(utteranceId, isRead = true)

        override fun onStop(utteranceId: String?, interrupted: Boolean) = end(utteranceId, isRead = false)

        override fun onError(utteranceId: String?, errorCode: Int) = end(utteranceId, isRead = false)

        @Deprecated("Old engines still call it.")
        override fun onError(utteranceId: String?) = end(utteranceId, isRead = false)

        private fun end(id: String?, isRead: Boolean) {
            waiting?.takeIf { it.first == id }?.second?.complete(isRead)
        }
    }

    private companion object {
        const val TAG = "VoiceReader"
        const val GOOGLE = "com.google.android.tts"

        /** The feature Google's engine gives the voices that only stand for a language. */
        const val LANGUAGE_ONLY = "legacySetLanguageVoice"
        val START_TIME = 10.seconds
        val ANSWER_TIME = 60.seconds
        val TWO_LETTERS by lazy { Locale.getISOLanguages().filter { it.length == 2 }.associateBy { Locale.forLanguageTag(it).isO3Language } }
        val TWO_LETTER_COUNTRIES by lazy { Locale.getISOCountries().associateBy { Locale.forLanguageTag("und-$it").isO3Country } }
    }
}
