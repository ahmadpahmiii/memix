package app.memix.core.data.hub

import app.memix.core.data.catalog.CatalogGate
import app.memix.core.data.catalog.CatalogUnreachableException
import app.memix.core.data.sound.SoundFileSource
import app.memix.core.data.sound.SoundFileUnavailableException
import app.memix.core.data.supabase.SupabaseClientSource
import app.memix.core.data.supabase.SupabaseConfig
import app.memix.core.data.template.parseTemplateSpec
import app.memix.core.domain.AppConfig
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.domain.hub.HUB_FEED_SIZE
import app.memix.core.domain.hub.HUB_TERMS_VERSION
import app.memix.core.domain.hub.Hub
import app.memix.core.domain.hub.HubFeed
import app.memix.core.domain.hub.HubName
import app.memix.core.domain.hub.HubPost
import app.memix.core.domain.hub.HubPostStatus
import app.memix.core.domain.hub.HubPostToSend
import app.memix.core.domain.hub.HubRecipe
import app.memix.core.domain.hub.HubRefusal
import app.memix.core.domain.hub.HubReportReason
import app.memix.core.domain.hub.HubSort
import app.memix.core.domain.hub.MyHubPost
import app.memix.core.domain.media.mediaUrl
import app.memix.core.model.template.TemplateSpec
import com.russhwolf.settings.Settings
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.FormBuilder
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * The meme hub on Supabase (L-73). The live posts are read from the table with the publishable key, whose row rules show nothing else; everything that changes something goes
 * through the Edge Function `hub`, which checks it. The person's number goes in the body of those calls only: an address ends up in logs.
 */
internal class SupabaseHub(
    private val source: SupabaseClientSource,
    private val config: Lazy<SupabaseConfig>,
    private val appConfig: AppConfig,
    private val files: SoundFileSource,
    private val settings: Settings,
    private val clock: Clock,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) : Hub {
    private val gate = CatalogGate(source, logger, TAG)
    private val json = Json { ignoreUnknownKeys = true }

    private val http by lazy {
        HttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }
    }

    override suspend fun isOpen(country: String): Outcome<Boolean> = read("the switch") {
        source.client.from("hub_countries").select { filter { eq("country", country) } }.decodeList<JsonObject>().isNotEmpty()
    }

    override suspend fun feed(sort: HubSort, languages: List<String>): Outcome<HubFeed> {
        val fresh = read("the feed") {
            source.client.from(POSTS).select(COLUMNS) {
                filter {
                    isIn("language", languages)
                    if (sort == HubSort.BEST) gte("approved_at", (clock.now() - 7.days).toString())
                }
                if (sort == HubSort.BEST) order("laughs", Order.DESCENDING)
                order(if (sort == HubSort.HOT) "hot" else "approved_at", Order.DESCENDING)
                limit(HUB_FEED_SIZE.toLong())
            }.decodeList<Row>()
        }
        return withContext(ioDispatcher) {
            when (fresh) {
                is Outcome.Success -> {
                    // Only the first list is kept: it is the one people open the app with.
                    if (sort == HubSort.HOT) settings.putString(SAVED_FEED, json.encodeToString(ListSerializer(Row.serializer()), fresh.value))
                    Outcome.Success(HubFeed(fresh.value.map(::post)))
                }
                is Outcome.Failure -> savedFeed().takeIf { sort == HubSort.HOT && fresh.error == AppError.Offline && it.isNotEmpty() }?.let { Outcome.Success(HubFeed(it, isSaved = true)) } ?: fresh
            }
        }
    }

    private fun savedFeed(): List<HubPost> =
        runCatching { json.decodeFromString(ListSerializer(Row.serializer()), settings.getString(SAVED_FEED, "[]")).map(::post) }.getOrDefault(emptyList())

    override suspend fun post(id: String): Outcome<HubPost> {
        val rows = read("a post") { source.client.from(POSTS).select(COLUMNS) { filter { eq("id", id) } }.decodeList<Row>() }
        return when (rows) {
            is Outcome.Success -> rows.value.firstOrNull()?.let { Outcome.Success(post(it)) } ?: Outcome.Failure(AppError.NotFound)
            is Outcome.Failure -> rows
        }
    }

    override suspend fun versionsOf(postId: String): Outcome<List<HubPost>> = read("the versions") {
        source.client.from(POSTS).select(COLUMNS) {
            filter { eq("parent", postId) }
            order("approved_at", Order.DESCENDING)
            limit(HUB_FEED_SIZE.toLong())
        }.decodeList<Row>().map(::post)
    }

    override suspend fun recipeOf(postId: String): Outcome<HubRecipe> {
        val rows = read("a recipe") {
            source.client.from(POSTS).select(Columns.raw("open_preset,open_base_path,picture_path")) {
                filter {
                    eq("id", postId)
                    eq("allow_versions", true)
                }
            }.decodeList<RecipeRow>()
        }
        return when (rows) {
            is Outcome.Success -> rows.value.firstOrNull()?.toRecipe()?.let { Outcome.Success(it) } ?: Outcome.Failure(AppError.NotFound)
            is Outcome.Failure -> rows
        }
    }

    // With no words to change, the version starts from the whole picture.
    private fun RecipeRow.toRecipe(): HubRecipe? {
        val spec = if (preset == null) TemplateSpec(version = 1) else parseTemplateSpec(preset) ?: return null
        return (basePath ?: picturePath)?.let { HubRecipe(if (basePath == null) TemplateSpec(version = 1) else spec, it) }
    }

    override suspend fun pictureOf(post: HubPost): Outcome<ByteArray> = withContext(ioDispatcher) {
        val address = post.pictureUrl ?: return@withContext Outcome.Failure(AppError.NotFound)
        try {
            Outcome.Success(files.fetch(address, MAX_PICTURE_BYTES, emptyMap()) { _, _ -> })
        } catch (e: CancellationException) {
            throw e
        } catch (e: SoundFileUnavailableException) {
            Outcome.Failure(AppError.NotFound)
        } catch (e: Exception) {
            logger.debug(TAG, "The picture didn't arrive: ${e::class.simpleName}")
            Outcome.Failure(AppError.Offline)
        }
    }

    override suspend fun laugh(key: String, postId: String, laughs: Boolean, country: String): Outcome<Unit> = change(key, "laugh") {
        append("post", postId)
        append("on", laughs.toString())
        append("country", country)
    }

    override suspend fun report(key: String, postId: String, reason: HubReportReason): Outcome<Unit> = change(key, "report") {
        append("post", postId)
        append("reason", reason.code)
    }

    override suspend fun allowVersions(key: String, postId: String, allow: Boolean): Outcome<Unit> = change(key, "versions") {
        append("post", postId)
        append("on", allow.toString())
    }

    override suspend fun delete(key: String, postId: String): Outcome<Unit> = change(key, "delete") { append("post", postId) }

    override suspend fun deleteEverything(key: String): Outcome<Unit> = change(key, "delete_all") {}

    override suspend fun send(key: String, meme: HubPostToSend, name: HubName, language: String, country: String, allowsVersions: Boolean): CommunityShareResult {
        val answer = call(key, "post") {
            append("country", country)
            append("name", name.code)
            append("language", language)
            append("words", meme.words)
            append("terms", HUB_TERMS_VERSION.toString())
            append("allow_versions", allowsVersions.toString())
            meme.parentId?.let { append("parent", it) }
            meme.spec?.let { append("preset", presetJson.encodeToString(TemplateSpec.serializer(), it)) }
            append("picture", meme.pictureJpeg, jpegHeaders("picture.jpg"))
            meme.baseJpeg?.let { append("base", it, jpegHeaders("base.jpg")) }
        }
        return when (answer) {
            is Answer.Offline -> CommunityShareResult.OFFLINE
            is Answer.Status -> when (answer.code) {
                HTTP_OK -> CommunityShareResult.SENT
                HTTP_TOO_MANY -> CommunityShareResult.LIMIT
                else -> CommunityShareResult.FAILED
            }
        }
    }

    override suspend fun mine(key: String): Outcome<List<MyHubPost>> {
        val answer = call(key, "mine") {}
        val body = when (answer) {
            is Answer.Offline -> return Outcome.Failure(AppError.Offline)
            is Answer.Status -> answer.takeIf { it.code == HTTP_OK }?.body ?: return Outcome.Failure(AppError.Unexpected(IllegalStateException("The server answered ${answer.code}")))
        }
        return withContext(ioDispatcher) {
            try {
                Outcome.Success(json.decodeFromString(MineAnswer.serializer(), body).posts.map(::myPost))
            } catch (e: IllegalArgumentException) {
                logger.error(TAG, "My posts can't be read", e)
                Outcome.Failure(AppError.Unexpected(e))
            }
        }
    }

    private fun myPost(row: Row) = MyHubPost(
        post = post(row),
        status = when (row.status) {
            "live" -> HubPostStatus.LIVE
            "hidden" -> HubPostStatus.HIDDEN
            "rejected" -> HubPostStatus.REFUSED
            else -> HubPostStatus.WAITING
        },
        refusal = row.reason?.let { code -> HubRefusal.entries.firstOrNull { it.code == code } ?: HubRefusal.OTHER },
    )

    private fun post(row: Row) = HubPost(
        id = row.id,
        authorId = row.author,
        name = HubName.of(row.name),
        words = row.words,
        widthPx = row.width,
        heightPx = row.height,
        pictureUrl = row.picturePath?.let { mediaUrl(appConfig.mediaBaseUrl, it) },
        allowsVersions = row.allowVersions,
        isVersion = row.isVersion,
        parentId = row.parent,
        parentName = row.parentName?.let(HubName::of),
        laughs = row.laughs,
        versions = row.versions,
        postedAtMs = (row.approvedAt ?: row.createdAt)?.let { runCatching { Instant.parse(it) }.getOrNull() }?.toEpochMilliseconds() ?: 0,
    )

    private suspend fun change(key: String, action: String, fields: FormBuilder.() -> Unit): Outcome<Unit> = when (val answer = call(key, action, fields)) {
        is Answer.Offline -> Outcome.Failure(AppError.Offline)
        is Answer.Status -> when {
            // Also said of a post that isn't there: a "gone" must not look like a laugh that arrived.
            answer.code == HTTP_OK && "\"gone\"" in answer.body -> Outcome.Failure(AppError.NotFound)
            answer.code == HTTP_OK -> Outcome.Success(Unit)
            else -> Outcome.Failure(AppError.Unexpected(IllegalStateException("The server answered ${answer.code}")))
        }
    }

    private suspend fun call(key: String, action: String, fields: FormBuilder.() -> Unit): Answer {
        val server = config.value
        if (!server.isComplete) return Answer.Offline
        val form = formData {
            append("key", key)
            append("action", action)
            fields()
        }
        return try {
            val response = http.submitFormWithBinaryData("${server.url.trimEnd('/')}/functions/v1/hub", form) { header("apikey", server.publishableKey) }
            if (response.status.value != HTTP_OK) logger.debug(TAG, "$action: the server answered ${response.status.value}")
            Answer.Status(response.status.value, response.bodyAsText())
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Answer.Offline
        } catch (e: Exception) {
            logger.error(TAG, "$action failed: ${e::class.simpleName}")
            Answer.Status(0, "")
        }
    }

    private sealed interface Answer {
        data object Offline : Answer

        class Status(val code: Int, val body: String) : Answer
    }

    private suspend fun <T> read(what: String, call: suspend () -> T): Outcome<T> = withContext(ioDispatcher) {
        try {
            Outcome.Success(gate.reachable(call))
        } catch (e: CancellationException) {
            throw e
        } catch (e: CatalogUnreachableException) {
            Outcome.Failure(AppError.Offline)
        } catch (e: Exception) {
            logger.error(TAG, "Couldn't read $what", e)
            Outcome.Failure(AppError.Unexpected(e))
        }
    }

    private fun jpegHeaders(name: String) = Headers.build {
        append(HttpHeaders.ContentType, "image/jpeg")
        append(HttpHeaders.ContentDisposition, "filename=\"$name\"")
    }

    @Serializable
    private class MineAnswer(val posts: List<Row>)

    @Serializable
    private class RecipeRow(@SerialName("open_preset") val preset: JsonElement? = null, @SerialName("open_base_path") val basePath: String? = null, @SerialName("picture_path") val picturePath: String? = null)

    /** A row of `hub_posts` as the app may read it, and of the function's `mine`. */
    @Serializable
    private class Row(
        val id: String,
        val author: String,
        val name: String,
        val words: String,
        val width: Int,
        val height: Int,
        @SerialName("picture_path") val picturePath: String? = null,
        @SerialName("allow_versions") val allowVersions: Boolean,
        @SerialName("is_version") val isVersion: Boolean,
        val parent: String? = null,
        @SerialName("parent_name") val parentName: String? = null,
        val laughs: Int,
        val versions: Int,
        @SerialName("approved_at") val approvedAt: String? = null,
        @SerialName("created_at") val createdAt: String? = null,
        val status: String? = null,
        val reason: String? = null,
    )

    private companion object {
        const val TAG = "Hub"
        const val POSTS = "hub_posts"
        val COLUMNS = Columns.raw("id,author,name,words,width,height,picture_path,allow_versions,is_version,parent,parent_name,laughs,versions,approved_at")

        // Saved on phones: never rename it.
        const val SAVED_FEED = "hub.feed"

        /** Only what is set: the server refuses a time that is null. */
        val presetJson = Json { encodeDefaults = false }
        const val HTTP_OK = 200
        const val HTTP_TOO_MANY = 429
        const val CONNECT_TIMEOUT_MILLIS = 8_000L
        const val REQUEST_TIMEOUT_MILLIS = 120_000L
        const val MAX_PICTURE_BYTES = 8_000_000L
    }
}
