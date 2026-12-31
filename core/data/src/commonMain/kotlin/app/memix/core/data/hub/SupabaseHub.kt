package app.memix.core.data.hub

import app.memix.core.data.account.AccountSession
import app.memix.core.data.account.SessionToken
import app.memix.core.data.account.needsSignIn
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
import app.memix.core.domain.hub.HubComment
import app.memix.core.domain.hub.HubCommentResult
import app.memix.core.domain.hub.HubCommentText
import app.memix.core.domain.hub.HubFeed
import app.memix.core.domain.hub.HubName
import app.memix.core.domain.hub.HubPerson
import app.memix.core.domain.hub.HubPost
import app.memix.core.domain.hub.HubPostStatus
import app.memix.core.domain.hub.HubPostToSend
import app.memix.core.domain.hub.HubReaction
import app.memix.core.domain.hub.HubRecipe
import app.memix.core.domain.hub.HubRefusal
import app.memix.core.domain.hub.HubReportReason
import app.memix.core.domain.hub.HubSort
import app.memix.core.domain.hub.HubVideo
import app.memix.core.domain.hub.MyHub
import app.memix.core.domain.hub.MyHubComment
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
 * The meme hub on Supabase (L-73 to L-75). The live posts are read from the table with the publishable key, whose row rules show nothing else; everything that changes something goes
 * through the Edge Function `hub`, which checks it. The person's number goes in the body of those calls only: an address ends up in logs. A post also carries the session of the
 * signed-in person (L-76), and so does a comment of somebody who is signed in, which then shows their username (L-77); nothing else does.
 */
internal class SupabaseHub(
    private val source: SupabaseClientSource,
    private val config: Lazy<SupabaseConfig>,
    private val appConfig: AppConfig,
    private val files: SoundFileSource,
    private val account: AccountSession,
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
                if (sort == HubSort.BEST) order("reactions", Order.DESCENDING)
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

    override suspend fun madeFrom(postId: String): Outcome<List<HubPost>> = read("the versions and answers") {
        source.client.from(POSTS).select(COLUMNS) {
            filter { eq("parent", postId) }
            order("approved_at", Order.DESCENDING)
            limit(MAX_MADE_FROM)
        }.decodeList<Row>().map(::post)
    }

    override suspend fun commentsOn(postId: String): Outcome<List<HubComment>> = read("the comments") {
        source.client.from("hub_comments").select(Columns.raw("id,post,author,$PERSON,name,ready,words,created_at")) {
            filter { eq("post", postId) }
            order("created_at", Order.DESCENDING)
            limit(MAX_COMMENTS)
        }.decodeList<CommentRow>().map(::comment)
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

    override suspend fun fileOf(post: HubPost): Outcome<ByteArray> = withContext(ioDispatcher) {
        val address = (if (post.isVideo) post.video?.url else post.pictureUrl) ?: return@withContext Outcome.Failure(AppError.NotFound)
        try {
            Outcome.Success(files.fetch(address, MAX_FILE_BYTES, emptyMap()) { _, _ -> })
        } catch (e: CancellationException) {
            throw e
        } catch (e: SoundFileUnavailableException) {
            Outcome.Failure(AppError.NotFound)
        } catch (e: Exception) {
            logger.debug(TAG, "The file didn't arrive: ${e::class.simpleName}")
            Outcome.Failure(AppError.Offline)
        }
    }

    override suspend fun react(key: String, postId: String, reaction: HubReaction?, country: String): Outcome<Unit> = change(key, "react") {
        append("post", postId)
        append("kind", reaction?.code.orEmpty())
        append("country", country)
    }

    override suspend fun comment(key: String, postId: String, text: HubCommentText, name: HubName, language: String, country: String): HubCommentResult {
        val token = when (val token = account.token()) {
            SessionToken.Offline -> return HubCommentResult.Offline
            SessionToken.SignedOut -> null
            is SessionToken.Valid -> token
        }
        val answer = call(key, "comment", token) {
            append("post", postId)
            append("name", name.code)
            append("language", language)
            append("country", country)
            when (text) {
                is HubCommentText.Ready -> append("ready", text.number.toString())
                is HubCommentText.Words -> append("words", text.text)
            }
        }
        return when (answer) {
            is Answer.Offline -> HubCommentResult.Offline
            is Answer.Status -> when {
                answer.code == HTTP_TOO_MANY -> HubCommentResult.Limit
                // Not sent under the made-up name instead: the screen shows that one now, and the next tap is theirs.
                answer.code.needsSignIn(answer.body) -> {
                    account.ended()
                    HubCommentResult.Failed
                }
                answer.code != HTTP_OK || answer.isGone -> HubCommentResult.Failed
                else -> HubCommentResult.Sent(runCatching { json.decodeFromString(CommentAnswer.serializer(), answer.body).id }.getOrNull())
            }
        }
    }

    override suspend fun reportComment(key: String, commentId: String, reason: HubReportReason): Outcome<Unit> = change(key, "report") {
        append("comment", commentId)
        append("reason", reason.code)
    }

    override suspend fun reportPerson(key: String, personId: String): Outcome<Unit> = change(key, "report_person") { append("person", personId) }

    override suspend fun deleteComment(key: String, commentId: String): Outcome<Unit> = change(key, "delete_comment") { append("comment", commentId) }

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
        val token = when (val token = account.token()) {
            SessionToken.SignedOut -> return CommunityShareResult.SIGN_IN
            SessionToken.Offline -> return CommunityShareResult.OFFLINE
            is SessionToken.Valid -> token
        }
        val answer = call(key, "post", token) {
            append("country", country)
            append("name", name.code)
            append("language", language)
            append("words", meme.words)
            append("terms", HUB_TERMS_VERSION.toString())
            append("allow_versions", allowsVersions.toString())
            meme.parentId?.let { append("parent", it) }
            meme.spec?.let { append("preset", presetJson.encodeToString(TemplateSpec.serializer(), it)) }
            append("answer", meme.isAnswer.toString())
            append("picture", meme.pictureJpeg, fileHeaders("picture.jpg", "image/jpeg"))
            meme.baseJpeg?.let { append("base", it, fileHeaders("base.jpg", "image/jpeg")) }
            meme.video?.let {
                append("duration_ms", it.durationMs.toString())
                append("video", it.mp4, fileHeaders("video.mp4", "video/mp4"))
            }
        }
        return when (answer) {
            is Answer.Offline -> CommunityShareResult.OFFLINE
            is Answer.Status -> when {
                answer.code == HTTP_OK -> CommunityShareResult.SENT
                answer.code == HTTP_TOO_MANY -> CommunityShareResult.LIMIT
                answer.code.needsSignIn(answer.body) -> {
                    account.ended()
                    CommunityShareResult.SIGN_IN
                }
                else -> CommunityShareResult.FAILED
            }
        }
    }

    override suspend fun mine(key: String): Outcome<MyHub> {
        val answer = call(key, "mine") {}
        val body = when (answer) {
            is Answer.Offline -> return Outcome.Failure(AppError.Offline)
            is Answer.Status -> answer.takeIf { it.code == HTTP_OK }?.body ?: return Outcome.Failure(AppError.Unexpected(IllegalStateException("The server answered ${answer.code}")))
        }
        return withContext(ioDispatcher) {
            try {
                val mine = json.decodeFromString(MineAnswer.serializer(), body)
                Outcome.Success(MyHub(mine.posts.map(::myPost), mine.comments.map(::myComment)))
            } catch (e: IllegalArgumentException) {
                logger.error(TAG, "My posts can't be read", e)
                Outcome.Failure(AppError.Unexpected(e))
            }
        }
    }

    private fun myPost(row: Row) = MyHubPost(post(row), statusOf(row.status), refusalOf(row.reason))

    private fun myComment(row: CommentRow) = MyHubComment(comment(row), statusOf(row.status), refusalOf(row.reason))

    private fun statusOf(status: String?) = when (status) {
        "live" -> HubPostStatus.LIVE
        "hidden" -> HubPostStatus.HIDDEN
        "rejected" -> HubPostStatus.REFUSED
        else -> HubPostStatus.WAITING
    }

    private fun refusalOf(reason: String?): HubRefusal? = reason?.let { code -> HubRefusal.entries.firstOrNull { it.code == code } ?: HubRefusal.OTHER }

    private fun comment(row: CommentRow) = HubComment(row.id, row.post, row.author, HubName.of(row.name), row.ready, row.words, timeOf(row.createdAt), row.person?.toPerson())

    private fun timeOf(time: String?): Long = time?.let { runCatching { Instant.parse(it) }.getOrNull() }?.toEpochMilliseconds() ?: 0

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
        reactions = mapOf(HubReaction.LAUGH to row.laughs, HubReaction.LOVE to row.loves, HubReaction.WOW to row.wows, HubReaction.SAD to row.sads).filterValues { it > 0 },
        versions = row.versions,
        postedAtMs = timeOf(row.approvedAt ?: row.createdAt),
        isAnswer = row.isAnswer,
        answers = row.answers,
        comments = row.comments,
        isVideo = row.kind == "video",
        video = row.videoPath?.let { mediaUrl(appConfig.mediaBaseUrl, it) }?.let { HubVideo(it, row.durationMs ?: 0) },
        person = row.person?.toPerson(),
        parentPerson = row.source?.person?.toPerson(),
    )

    private fun PersonRow.toPerson() = HubPerson(id, username, photoPath?.let { mediaUrl(appConfig.mediaBaseUrl, it) })

    private suspend fun change(key: String, action: String, fields: FormBuilder.() -> Unit): Outcome<Unit> = when (val answer = call(key, action, fields = fields)) {
        is Answer.Offline -> Outcome.Failure(AppError.Offline)
        is Answer.Status -> when {
            // Also said of a post that isn't there: a "gone" must not look like a laugh that arrived.
            answer.code == HTTP_OK && answer.isGone -> Outcome.Failure(AppError.NotFound)
            answer.code == HTTP_OK -> Outcome.Success(Unit)
            else -> Outcome.Failure(AppError.Unexpected(IllegalStateException("The server answered ${answer.code}")))
        }
    }

    private suspend fun call(key: String, action: String, token: SessionToken.Valid? = null, fields: FormBuilder.() -> Unit): Answer {
        val server = config.value
        if (!server.isComplete) return Answer.Offline
        val form = formData {
            append("key", key)
            append("action", action)
            fields()
        }
        return try {
            val response = http.submitFormWithBinaryData("${server.url.trimEnd('/')}/functions/v1/hub", form) {
                header("apikey", server.publishableKey)
                if (token != null) header(HttpHeaders.Authorization, "Bearer ${token.value}")
            }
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

        class Status(val code: Int, val body: String) : Answer {
            val isGone: Boolean get() = "\"gone\"" in body
        }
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

    private fun fileHeaders(name: String, type: String) = Headers.build {
        append(HttpHeaders.ContentType, type)
        append(HttpHeaders.ContentDisposition, "filename=\"$name\"")
    }

    @Serializable
    private class MineAnswer(val posts: List<Row>, val comments: List<CommentRow> = emptyList())

    @Serializable
    private class CommentAnswer(val id: String? = null)

    /** A row of `hub_people`: only who has an accepted username is there. */
    @Serializable
    private class PersonRow(val id: String, val username: String, @SerialName("photo_path") val photoPath: String? = null)

    /** Of the meme a post was made from: who made that one. */
    @Serializable
    private class SourceRow(val person: PersonRow? = null)

    /** A row of `hub_comments` as the app may read it, and of the function's `mine`. */
    @Serializable
    private class CommentRow(
        val id: String,
        val post: String,
        val author: String,
        val name: String,
        val ready: Int? = null,
        val words: String? = null,
        val person: PersonRow? = null,
        @SerialName("created_at") val createdAt: String? = null,
        val status: String? = null,
        val reason: String? = null,
    )

    @Serializable
    private class RecipeRow(@SerialName("open_preset") val preset: JsonElement? = null, @SerialName("open_base_path") val basePath: String? = null, @SerialName("picture_path") val picturePath: String? = null)

    /** A row of `hub_posts` as the app may read it, and of the function's `mine`. What came later has a default, for the feed an older app saved. */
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
        val loves: Int = 0,
        val wows: Int = 0,
        val sads: Int = 0,
        val versions: Int,
        val comments: Int = 0,
        val answers: Int = 0,
        @SerialName("is_answer") val isAnswer: Boolean = false,
        val kind: String = "photo",
        @SerialName("video_path") val videoPath: String? = null,
        @SerialName("duration_ms") val durationMs: Long? = null,
        @SerialName("approved_at") val approvedAt: String? = null,
        @SerialName("created_at") val createdAt: String? = null,
        val status: String? = null,
        val reason: String? = null,
        val person: PersonRow? = null,
        val source: SourceRow? = null,
    )

    private companion object {
        const val TAG = "Hub"
        const val POSTS = "hub_posts"

        /** The username and photo behind a post or a comment, read along with it. */
        const val PERSON = "person:profile(id,username,photo_path)"
        val COLUMNS = Columns.raw("id,author,name,words,width,height,picture_path,allow_versions,is_version,parent,parent_name,laughs,loves,wows,sads,versions,comments,answers,is_answer,kind,video_path,duration_ms,approved_at,$PERSON,source:parent($PERSON)")

        // Saved on phones: never rename it.
        const val SAVED_FEED = "hub.feed"

        /** Only what is set: the server refuses a time that is null. */
        val presetJson = Json { encodeDefaults = false }
        const val HTTP_OK = 200
        const val HTTP_TOO_MANY = 429
        const val CONNECT_TIMEOUT_MILLIS = 8_000L
        const val REQUEST_TIMEOUT_MILLIS = 120_000L
        const val MAX_FILE_BYTES = 10_000_000L
        const val MAX_COMMENTS = 100L
        const val MAX_MADE_FROM = 80L
    }
}
