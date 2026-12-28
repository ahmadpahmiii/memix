package app.memix.core.data.sticker

import app.memix.core.domain.AppConfig
import app.memix.core.domain.AppError
import app.memix.core.domain.DeviceRegion
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.region.AppLanguageSwitch
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.domain.sticker.ShelfPage
import app.memix.core.domain.sticker.ShelfSticker
import app.memix.core.domain.sticker.StickerShelf
import app.memix.core.domain.sticker.StickerShelfKind
import app.memix.core.model.project.StickerAnimationCatalog
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put

/**
 * The moving stickers of the GIF service KLIPY (L-34, docs.klipy.com), asked for straight from the phone as its rules say: the results in its own order, its file
 * addresses as given, no copy kept. It gets the words typed, the app's language, the country and, as every server does, the phone's address; never an id of the person.
 * The key sits in the path of every address, so no address and no message of an exception is logged.
 */
internal class KlipyStickerShelf(
    private val appConfig: AppConfig,
    private val languages: AppLanguageSwitch,
    private val region: DeviceRegion,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) : StickerShelf {
    override val kind = StickerShelfKind.GIFS

    private val http by lazy {
        HttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }
    }

    override fun observeOpen(): Flow<Boolean> = flow { emit(appConfig.gifSearchKey.isNotEmpty()) }

    override suspend fun page(query: String, page: Int): ShelfPage {
        val answer = answered("a page") {
            http.get(API) {
                url.appendPathSegments(appConfig.gifSearchKey, "stickers", if (query.isEmpty()) "trending" else "search")
                if (query.isNotEmpty()) parameter("q", query)
                parameter("page", page + 1)
                parameter("per_page", PAGE_SIZE)
                parameter("locale", "${languages.current.value.code}_${region.regionCode() ?: "US"}")
                parameter("content_filter", "high")
            }
        }
        return when (answer) {
            is Outcome.Success -> pageOf(answer.value)
            is Outcome.Failure -> if (answer.error is AppError.Offline) ShelfPage.Offline else ShelfPage.Failed
        }
    }

    override suspend fun report(sticker: ShelfSticker, reason: SoundReportReason): Outcome<Unit> =
        when (val answer = send("report", sticker) { put("reason", reason.word) }) {
            is Outcome.Success -> Outcome.Success(Unit)
            is Outcome.Failure -> answer
        }

    override suspend fun used(sticker: ShelfSticker, query: String) {
        send("share", sticker) { put("q", query) }
    }

    private suspend fun send(what: String, sticker: ShelfSticker, body: JsonObjectBuilder.() -> Unit) = answered(what) {
        http.post(API) {
            url.appendPathSegments(appConfig.gifSearchKey, "stickers", what, sticker.id)
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject(body).toString())
        }
    }

    private suspend fun answered(what: String, request: suspend () -> HttpResponse): Outcome<String> = withContext(ioDispatcher) {
        try {
            val response = request()
            if (response.status.isSuccess()) return@withContext Outcome.Success(response.bodyAsText())
            logger.debug(TAG, "The server answered ${response.status.value} to $what")
            Outcome.Failure(AppError.Unexpected(IllegalStateException("Status ${response.status.value}")))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            // No connection, or it was too slow (a timeout is one of these).
            Outcome.Failure(AppError.Offline)
        } catch (e: Exception) {
            logger.debug(TAG, "Couldn't ask for $what: ${e::class.simpleName}")
            Outcome.Failure(AppError.Unexpected(e))
        }
    }

    private fun pageOf(text: String): ShelfPage = try {
        val found = json.decodeFromString<Answer>(text).data
        ShelfPage.Loaded(found.items.mapNotNull(::sticker), hasMore = found.hasNext)
    } catch (e: IllegalArgumentException) {
        logger.debug(TAG, "The answer can't be read: ${e::class.simpleName}")
        ShelfPage.Failed
    }

    // One that has no picture the app can show is left out; so is anything new the service may put between them.
    private fun sticker(row: JsonObject): ShelfSticker? {
        val item = try {
            json.decodeFromJsonElement<Item>(row)
        } catch (e: IllegalArgumentException) {
            return null
        }
        val preview = item.fileOf("sm", "xs", "md") ?: return null
        val file = item.fileOf("hd", "md", "sm") ?: return null
        return ShelfSticker(item.slug, item.title, animated = true, preview, file)
    }

    // The first of [sizes] that is small enough for a meme; WebP before GIF, which has hard edges.
    private fun Item.fileOf(vararg sizes: String): String? = sizes.firstNotNullOfOrNull { size ->
        FORMATS.firstNotNullOfOrNull { format ->
            file[size]?.get(format)?.takeIf { it.size <= MAX_FILE_BYTES && maxOf(it.width, it.height) <= StickerAnimationCatalog.MAX_ANIMATED_LONG_SIDE_PX }?.url
        }
    }

    private val SoundReportReason.word: String
        get() = when (this) {
            SoundReportReason.RIGHTS -> "copyright"
            SoundReportReason.OFFENSIVE -> "offensive"
            SoundReportReason.BROKEN -> "broken"
            SoundReportReason.OTHER -> "other"
        }

    @Serializable
    private class Answer(val data: Found)

    @Serializable
    private class Found(@SerialName("data") val items: List<JsonObject> = emptyList(), @SerialName("has_next") val hasNext: Boolean = false)

    /** [file] holds the same sticker in several sizes ("hd" to "xs"), each in several formats. */
    @Serializable
    private class Item(val slug: String, val title: String = "", val file: Map<String, Map<String, Media?>?>)

    @Serializable
    private class Media(val url: String, val width: Int = 0, val height: Int = 0, val size: Long = 0)

    private companion object {
        const val TAG = "Gifs"
        const val API = "https://api.klipy.com/api/v1"
        const val PAGE_SIZE = 30
        const val MAX_FILE_BYTES = 5_000_000L
        const val CONNECT_TIMEOUT_MILLIS = 10_000L
        const val REQUEST_TIMEOUT_MILLIS = 20_000L
        val FORMATS = listOf("webp", "gif")
        val json = Json { ignoreUnknownKeys = true }
    }
}
