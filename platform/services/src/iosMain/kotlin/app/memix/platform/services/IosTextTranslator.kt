package app.memix.platform.services

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.translate.TextTranslator
import app.memix.core.domain.translate.TranslationLanguage
import app.memix.core.domain.translate.sortedForUser
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSLocale
import platform.Foundation.localizedStringForLocaleIdentifier
import platform.Foundation.preferredLanguages
import platform.NaturalLanguage.NLLanguageRecognizer

/** Apple's Translation framework through the Swift bridge ([NativeTranslation], L-63). It works on the phone and asks by itself before it downloads a language. No languages before iOS 18. */
internal class IosTextTranslator(private val bridge: NativeTranslation?) : TextTranslator {
    override val isGoogle = false

    override suspend fun languages(): List<TranslationLanguage> {
        val native = bridge ?: return emptyList()
        val tags = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                native.languages(object : NativeLanguages {
                    override fun found(tags: List<String>) {
                        if (continuation.isActive) continuation.resume(tags)
                    }
                })
            }
        }
        return tags.distinct().map { TranslationLanguage(it, nameOf(it), isReady = true) }.sortedForUser(NSLocale.preferredLanguages.filterIsInstance<String>())
    }

    override suspend fun languageOf(text: String): String? = withContext(Dispatchers.Default) { NLLanguageRecognizer.dominantLanguageForString(text) }

    override suspend fun download(from: String, to: String): Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun translate(texts: List<String>, from: String, to: String, onProgress: (Float) -> Unit): Outcome<List<String>> {
        val native = bridge ?: return Outcome.Failure(AppError.NotFound)
        return withContext(Dispatchers.Main) {
            try {
                suspendCancellableCoroutine { continuation ->
                    native.translate(texts, from, to, topViewController(), object : NativeTranslated {
                        override fun finished(texts: List<String>?, error: NativeError?) {
                            if (continuation.isActive) continuation.resume(answerOf(texts, error))
                        }
                    })
                }
            } finally {
                native.stop()
            }
        }
    }

    private fun answerOf(texts: List<String>?, error: NativeError?): Outcome<List<String>> = when {
        texts != null -> Outcome.Success(texts)
        error == null -> Outcome.Failure(AppError.NotAllowed)
        error.offline -> Outcome.Failure(AppError.Offline)
        else -> Outcome.Failure(AppError.Unexpected(IllegalStateException(error.message)))
    }

    private fun nameOf(tag: String): String = NSLocale(tag).localizedStringForLocaleIdentifier(tag).replaceFirstChar { it.titlecase() }
}
