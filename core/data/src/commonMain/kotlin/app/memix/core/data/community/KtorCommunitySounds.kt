package app.memix.core.data.community

import app.memix.core.data.supabase.SupabaseConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.community.COMMUNITY_TERMS_VERSION
import app.memix.core.domain.community.CommunitySounds
import app.memix.core.domain.community.SoundShareResult
import app.memix.core.domain.community.SoundToShare
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.header
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.io.IOException

/**
 * Sends a sound to the Edge Function `submit-sound`, which checks it and puts it in the owner's private inbox (L-22). The publishable key can
 * only knock there: it can't read, list or write the inbox. Nothing about the person or the phone is sent.
 */
internal class KtorCommunitySounds(private val config: Lazy<SupabaseConfig>, private val logger: Logger) : CommunitySounds {
    private val http by lazy {
        HttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }
    }

    override suspend fun send(sound: SoundToShare): SoundShareResult {
        val server = config.value
        if (!server.isComplete) return SoundShareResult.FAILED
        val form = formData {
            append("title", sound.title)
            append("language", sound.language)
            append("terms", COMMUNITY_TERMS_VERSION.toString())
            append("sound", sound.audio, fileHeaders("audio/mp4", "sound.m4a"))
            append("picture", sound.picturePng, fileHeaders("image/png", "picture.png"))
        }
        val status = try {
            http.submitFormWithBinaryData("${server.url.trimEnd('/')}/functions/v1/submit-sound", form) { header("apikey", server.publishableKey) }.status
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            // No connection, or it was too slow (a timeout is one of these).
            return SoundShareResult.OFFLINE
        } catch (e: Exception) {
            logger.error(TAG, "Sending failed: ${e::class.simpleName}")
            return SoundShareResult.FAILED
        }
        if (status != HttpStatusCode.OK) logger.debug(TAG, "The server answered ${status.value}")
        return when (status) {
            HttpStatusCode.OK -> SoundShareResult.SENT
            HttpStatusCode.TooManyRequests -> SoundShareResult.LIMIT
            else -> SoundShareResult.FAILED
        }
    }

    private fun fileHeaders(type: String, name: String) = Headers.build {
        append(HttpHeaders.ContentType, type)
        append(HttpHeaders.ContentDisposition, "filename=\"$name\"")
    }

    private companion object {
        const val TAG = "CommunitySounds"
        const val CONNECT_TIMEOUT_MILLIS = 8_000L

        /** At most 1.7 MB goes up; a slow phone connection needs a while. */
        const val REQUEST_TIMEOUT_MILLIS = 60_000L
    }
}
