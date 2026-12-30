package app.memix.platform.services

import android.content.Context
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.sound.NetworkStatus
import app.memix.core.domain.translate.TextTranslator
import app.memix.core.domain.translate.TranslationLanguage
import app.memix.core.domain.translate.sortedForUser
import com.google.mlkit.common.MlKitException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Google's ML Kit translation (L-63). It works on the phone; only a language (about 30 MB, from Google) is downloaded, once. English is always there, and any other two languages go through English.
 */
internal class AndroidTextTranslator(
    private val context: Context,
    private val network: NetworkStatus,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : TextTranslator {
    override val isGoogle = true

    override suspend fun languages(): List<TranslationLanguage> = withContext(ioDispatcher) {
        val ready = try {
            RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java).await().map { it.language }
        } catch (error: MlKitException) {
            logger.error(TAG, "Can't tell which languages are on the phone", error)
            emptyList()
        }
        val locales = context.resources.configuration.locales
        TranslateLanguage.getAllLanguages()
            .map { tag -> TranslationLanguage(tag, nameOf(tag), isReady = tag == TranslateLanguage.ENGLISH || tag in ready) }
            .sortedForUser(List(locales.size()) { locales[it].toLanguageTag() })
    }

    // Android's own language finder: it is on every phone from Android 10, so nothing is added to the app for it.
    override suspend fun languageOf(text: String): String? = withContext(ioDispatcher) {
        val found = context.getSystemService(TextClassificationManager::class.java)?.textClassifier?.detectLanguage(TextLanguage.Request.Builder(text).build())
        found?.takeIf { it.localeHypothesisCount > 0 }?.getLocale(0)?.toLanguageTag()
    }

    override suspend fun download(from: String, to: String): Outcome<Unit> {
        // Google's downloader waits without a word for a connection.
        if (!network.observeOnline().first()) return Outcome.Failure(AppError.Offline)
        return withTranslator(from, to) { it.downloadModelIfNeeded(DownloadConditions.Builder().build()).await() }
    }

    override suspend fun translate(texts: List<String>, from: String, to: String, onProgress: (Float) -> Unit): Outcome<List<String>> = withTranslator(from, to) { translator ->
        texts.mapIndexed { index, text ->
            onProgress(index.toFloat() / texts.size)
            translator.translate(text).await()
        }
    }

    private suspend fun <T> withTranslator(from: String, to: String, work: suspend (Translator) -> T): Outcome<T> {
        val translator = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build())
        return try {
            Outcome.Success(work(translator))
        } catch (error: MlKitException) {
            logger.error(TAG, "Can't translate from $from to $to", error)
            Outcome.Failure(if (error.errorCode == MlKitException.NOT_ENOUGH_SPACE) AppError.StorageFull else AppError.Unexpected(error))
        } finally {
            translator.close()
        }
    }

    private fun nameOf(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }

    private companion object {
        const val TAG = "MemixTranslate"
    }
}
