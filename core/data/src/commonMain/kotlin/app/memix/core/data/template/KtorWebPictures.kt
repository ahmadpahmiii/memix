package app.memix.core.data.template

import app.memix.core.data.sound.SoundFileSource
import app.memix.core.data.sound.SoundFileUnavailableException
import app.memix.core.data.withStallWatch
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.template.WebPictures
import kotlin.coroutines.cancellation.CancellationException
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Asks for the picture the way the page the user has open did: many sites answer only a browser that comes from a page. */
internal class KtorWebPictures(private val source: SoundFileSource, private val logger: Logger, private val ioDispatcher: CoroutineDispatcher) : WebPictures {
    override suspend fun fetch(address: String, browser: String): Outcome<ByteArray> = withContext(ioDispatcher) {
        try {
            when {
                // The page holds the file itself.
                address.startsWith(IN_PAGE) -> Outcome.Success(Base64.decode(address.substringAfter(BASE64, missingDelimiterValue = "")))
                address.startsWith("https://") -> Outcome.Success(
                    withStallWatch(STALL_TIME) { sawBytes ->
                        source.fetch(address, MAX_BYTES, mapOf("User-Agent" to browser, "Referer" to PAGE)) { received, _ -> sawBytes(received) }
                    },
                )
                else -> Outcome.Failure(AppError.NotFound)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SoundFileUnavailableException) {
            Outcome.Failure(AppError.NotFound)
        } catch (e: IllegalArgumentException) {
            // Not base64, or an address or a name no request can hold.
            Outcome.Failure(AppError.NotFound)
        } catch (e: Exception) {
            // The class only: a message can hold the address.
            logger.debug(TAG, "A picture didn't arrive: ${e::class.simpleName}")
            Outcome.Failure(AppError.Offline)
        }
    }

    private companion object {
        const val TAG = "WebPictures"
        const val IN_PAGE = "data:image/"
        const val BASE64 = ";base64,"
        const val PAGE = "https://www.google.com/"

        /** A phone photo at full size is under this. */
        const val MAX_BYTES = 20_000_000L
        val STALL_TIME = 15.seconds
    }
}
