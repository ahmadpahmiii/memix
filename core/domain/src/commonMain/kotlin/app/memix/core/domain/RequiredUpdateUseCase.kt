package app.memix.core.domain

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The store page to update from, while this version is too old to be used (P6-17); null when it may go on. Reads what the phone last got from
 * Remote Config, so an old version stays shut offline too. Anything unclear (no value, a typo, no store page) lets the user in.
 */
class RequiredUpdateUseCase(private val appConfig: AppConfig, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(): String? = withContext(dispatcher) {
        val version = appConfig.versionCode
        appConfig.storePageUrl.takeIf { it.isNotEmpty() && version != AppConfig.LOCAL_VERSION_CODE && version < appConfig.minVersionCode }
    }
}
