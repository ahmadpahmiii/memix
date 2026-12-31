package app.memix.core.data.community

import app.memix.core.data.account.AccountSession
import app.memix.core.data.account.SessionToken
import app.memix.core.data.account.needsSignIn
import app.memix.core.data.supabase.SupabaseConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.community.COMMUNITY_TERMS_VERSION
import app.memix.core.domain.community.CommunitySounds
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.domain.community.CommunityStickers
import app.memix.core.domain.community.CommunityTemplates
import app.memix.core.domain.community.STICKER_TERMS_VERSION
import app.memix.core.domain.community.SoundToShare
import app.memix.core.domain.community.StickerToShare
import app.memix.core.domain.community.TEMPLATE_TERMS_VERSION
import app.memix.core.domain.community.TemplateToShare
import app.memix.core.model.template.TemplateSpec
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.FormBuilder
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

/**
 * Sends a sound (L-22), a template (L-27) or a sticker (L-33) to the Edge Function `submit-sound`, `submit-template` or `submit-sticker`, which checks it and puts it in the owner's
 * private inbox. The publishable key can only knock there: it can't read, list or write the inbox. Nothing about the person or the phone is sent, except with a template: that one
 * comes from a signed-in person (L-76).
 */
internal class KtorCommunityInbox(private val config: Lazy<SupabaseConfig>, private val account: AccountSession, private val logger: Logger) : CommunitySounds, CommunityTemplates, CommunityStickers {
    private val http by lazy {
        HttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }
    }

    override suspend fun send(sound: SoundToShare): CommunityShareResult = submit("submit-sound") {
        append("title", sound.title)
        append("language", sound.language)
        append("terms", COMMUNITY_TERMS_VERSION.toString())
        append("sound", sound.audio, fileHeaders("audio/mp4", "sound.m4a"))
        append("picture", sound.picturePng, fileHeaders("image/png", "picture.png"))
    }

    override suspend fun send(template: TemplateToShare, title: String, language: String): CommunityShareResult = when (val token = account.token()) {
        SessionToken.SignedOut -> CommunityShareResult.SIGN_IN
        SessionToken.Offline -> CommunityShareResult.OFFLINE
        is SessionToken.Valid -> submit("submit-template", token) { template(template, title, language) }.also { if (it == CommunityShareResult.SIGN_IN) account.ended() }
    }

    private fun FormBuilder.template(template: TemplateToShare, title: String, language: String) {
        append("kind", template.kind.wireName)
        append("title", title)
        append("language", language)
        append("terms", TEMPLATE_TERMS_VERSION.toString())
        append("preset", presetJson.encodeToString(TemplateSpec.serializer(), template.spec))
        append("poster", template.posterJpeg, fileHeaders("image/jpeg", "poster.jpg"))
        template.pictureJpeg?.let { append("picture", it, fileHeaders("image/jpeg", "picture.jpg")) }
    }

    override suspend fun send(sticker: StickerToShare, title: String, language: String): CommunityShareResult = submit("submit-sticker") {
        append("title", title)
        append("language", language)
        append("terms", STICKER_TERMS_VERSION.toString())
        append("sticker", sticker.bytes, fileHeaders(sticker.format.mimeType, "sticker.${sticker.format.extension}"))
    }

    private suspend fun submit(function: String, token: SessionToken.Valid? = null, fields: FormBuilder.() -> Unit): CommunityShareResult {
        val server = config.value
        if (!server.isComplete) return CommunityShareResult.FAILED
        val (status, body) = try {
            val response = http.submitFormWithBinaryData("${server.url.trimEnd('/')}/functions/v1/$function", formData(fields)) {
                header("apikey", server.publishableKey)
                if (token != null) header(HttpHeaders.Authorization, "Bearer ${token.value}")
            }
            response.status to response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            // No connection, or it was too slow (a timeout is one of these).
            return CommunityShareResult.OFFLINE
        } catch (e: Exception) {
            logger.error(TAG, "Sending failed: ${e::class.simpleName}")
            return CommunityShareResult.FAILED
        }
        if (status != HttpStatusCode.OK) logger.debug(TAG, "The server answered ${status.value}")
        return when {
            status == HttpStatusCode.OK -> CommunityShareResult.SENT
            status == HttpStatusCode.TooManyRequests -> CommunityShareResult.LIMIT
            status.value.needsSignIn(body) -> CommunityShareResult.SIGN_IN
            else -> CommunityShareResult.FAILED
        }
    }

    private fun fileHeaders(type: String, name: String) = Headers.build {
        append(HttpHeaders.ContentType, type)
        append(HttpHeaders.ContentDisposition, "filename=\"$name\"")
    }

    private companion object {
        /** Only what is set: the server refuses a time that is null. */
        val presetJson = Json { encodeDefaults = false }

        const val TAG = "CommunityInbox"
        const val CONNECT_TIMEOUT_MILLIS = 8_000L

        /** At most 3 MB goes up; a slow phone connection needs a while. */
        const val REQUEST_TIMEOUT_MILLIS = 120_000L
    }
}
