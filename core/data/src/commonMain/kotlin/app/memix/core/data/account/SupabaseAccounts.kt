package app.memix.core.data.account

import app.memix.core.data.supabase.SupabaseConfig
import app.memix.core.domain.AppConfig
import app.memix.core.domain.AppError
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.account.Account
import app.memix.core.domain.account.Accounts
import app.memix.core.domain.account.GoogleAnswer
import app.memix.core.domain.hub.HubProfile
import app.memix.core.domain.hub.SaveProfileResult
import app.memix.core.domain.media.mediaUrl
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.FormBuilder
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal sealed interface SessionToken {
    /** Goes along as `Authorization: Bearer`, next to the app's own key. */
    class Valid(val value: String) : SessionToken

    data object SignedOut : SessionToken

    data object Offline : SessionToken
}

/** What the calls that need an account ask for (sending a template, posting a meme). */
internal interface AccountSession {
    suspend fun token(): SessionToken

    /** The server doesn't take the session any more: the person signs in again. */
    suspend fun ended()
}

/**
 * Accounts on Supabase Auth (L-76), with plain requests. Not the library's Auth plugin on the one shared client: every read of the catalog would then go out in the person's name.
 * The session is kept in a [settings] file of its own, which no backup takes along, with the username and photo of the hub (L-77). None of it is ever logged.
 */
internal class SupabaseAccounts(
    private val config: Lazy<SupabaseConfig>,
    private val appConfig: AppConfig,
    private val settings: Lazy<Settings>,
    private val clock: Clock,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) : Accounts, AccountSession {
    private val http by lazy {
        HttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }
    }
    private val json = Json { ignoreUnknownKeys = true }

    // Null until storage was read once.
    private val saved = MutableStateFlow<Saved?>(null)

    // One at a time: a refresh token works once, so two calls must not both use it.
    private val lock = Mutex()

    override fun observe(): Flow<Account?> = flow {
        lock.withLock { load() }
        emitAll(saved.filterNotNull().map { it.session?.let { session -> Account(session.email, session.profile?.toHubProfile()) } })
    }

    override suspend fun signIn(proof: GoogleAnswer.Proof): Outcome<Unit> = lock.withLock {
        val body = json.encodeToString(GoogleGrant.serializer(), GoogleGrant("google", proof.idToken, proof.nonce))
        when (val answer = ask("token?grant_type=id_token", body)) {
            is Answer.Offline -> Outcome.Failure(AppError.Offline)
            is Answer.Status -> {
                val session = answer.session(knownEmail = "")
                if (session == null) {
                    logger.error(TAG, "Signing in failed: the server answered ${answer.code} ${answer.reason()}")
                    Outcome.Failure(AppError.NotAllowed)
                } else {
                    // With it at once, so nobody who has a username is asked for one.
                    save(session.copy(profile = readProfile(askAccount(session.accessToken, "profile"))))
                    Outcome.Success(Unit)
                }
            }
        }
    }

    /** Signed out on this phone whatever the server says; it is told so that nobody else can use the session. */
    override suspend fun signOut() = lock.withLock {
        val session = load()
        save(null)
        if (session != null) ask("logout?scope=local", "{}", session.accessToken)
        Unit
    }

    override suspend fun delete(): Outcome<Unit> {
        val token = when (val token = token()) {
            is SessionToken.Valid -> token.value
            SessionToken.Offline -> return Outcome.Failure(AppError.Offline)
            SessionToken.SignedOut -> return Outcome.Failure(AppError.NotAllowed)
        }
        val answer = askAccount(token, "delete")
        return when {
            answer is Answer.Offline -> Outcome.Failure(AppError.Offline)
            answer is Answer.Status && answer.code == HTTP_OK -> {
                ended()
                Outcome.Success(Unit)
            }
            answer is Answer.Status && answer.needsSignIn() -> {
                ended()
                Outcome.Failure(AppError.NotAllowed)
            }
            else -> Outcome.Failure(AppError.Unexpected(IllegalStateException("The account wasn't deleted")))
        }
    }

    override suspend fun refreshProfile() {
        val token = token() as? SessionToken.Valid ?: return
        val answer = askAccount(token.value, "profile")
        if (answer is Answer.Status && answer.needsSignIn()) ended() else readProfile(answer)?.let { keep(it) }
    }

    override suspend fun saveProfile(username: String, photoJpeg: ByteArray?, removesPhoto: Boolean): SaveProfileResult {
        val token = when (val token = token()) {
            is SessionToken.Valid -> token.value
            SessionToken.Offline -> return SaveProfileResult.OFFLINE
            SessionToken.SignedOut -> return SaveProfileResult.SIGN_IN
        }
        val answer = askAccount(token, "save_profile") {
            append("username", username)
            append("remove_photo", removesPhoto.toString())
            photoJpeg?.let {
                append("photo", it, Headers.build {
                    append(HttpHeaders.ContentType, "image/jpeg")
                    append(HttpHeaders.ContentDisposition, "filename=\"photo.jpg\"")
                })
            }
        }
        val said = when (answer) {
            is Answer.Offline -> return SaveProfileResult.OFFLINE
            is Answer.Status -> answer
        }
        readProfile(said)?.let {
            keep(it)
            return SaveProfileResult.SAVED
        }
        return when {
            said.code == HTTP_OK && "\"taken\"" in said.body -> SaveProfileResult.TAKEN
            said.code == HTTP_OK && "\"not_allowed\"" in said.body -> SaveProfileResult.NOT_ALLOWED
            said.code == HTTP_TOO_MANY -> SaveProfileResult.LIMIT
            said.needsSignIn() -> {
                ended()
                SaveProfileResult.SIGN_IN
            }
            else -> SaveProfileResult.FAILED
        }
    }

    // Whoever signed out meanwhile stays signed out.
    private suspend fun keep(profile: Profile) = lock.withLock { load()?.let { save(it.copy(profile = profile)) } }

    /** Null when the answer isn't one: the hub is off, or something went wrong. */
    private fun readProfile(answer: Answer): Profile? =
        (answer as? Answer.Status)?.takeIf { it.code == HTTP_OK && "\"ok\"" in it.body }?.let { runCatching { json.decodeFromString(Profile.serializer(), it.body) }.getOrNull() }

    private fun Profile.toHubProfile() = HubProfile(id, username, photoPath?.let { mediaUrl(appConfig.mediaBaseUrl, it) }, nextUsername, photoWaits, refused)

    private suspend fun askAccount(token: String, action: String, fields: FormBuilder.() -> Unit = {}): Answer {
        val server = config.value
        if (!server.isComplete) return Answer.Offline
        val form = formData {
            append("action", action)
            fields()
        }
        return request {
            submitFormWithBinaryData("${server.url.trimEnd('/')}/functions/v1/account", form) {
                header("apikey", server.publishableKey)
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        }
    }

    override suspend fun token(): SessionToken = lock.withLock {
        val session = load() ?: return@withLock SessionToken.SignedOut
        if (session.expiresAt - EARLY_SECONDS > clock.now().epochSeconds) return@withLock SessionToken.Valid(session.accessToken)
        when (val answer = ask("token?grant_type=refresh_token", json.encodeToString(RefreshGrant.serializer(), RefreshGrant(session.refreshToken)))) {
            is Answer.Offline -> SessionToken.Offline
            is Answer.Status -> {
                val next = answer.session(knownEmail = session.email)
                when {
                    next != null -> {
                        save(next.copy(profile = session.profile))
                        SessionToken.Valid(next.accessToken)
                    }
                    answer.code in CLIENT_ERRORS && answer.code != HTTP_TOO_MANY -> {
                        logger.debug(TAG, "The session ended: ${answer.code} ${answer.reason()}")
                        save(null)
                        SessionToken.SignedOut
                    }
                    // Its own trouble, not ours: the session may still be good.
                    else -> SessionToken.Offline
                }
            }
        }
    }

    override suspend fun ended() = lock.withLock { save(null) }

    private suspend fun ask(path: String, body: String, token: String? = null): Answer {
        val server = config.value
        if (!server.isComplete) return Answer.Offline
        return request {
            post("${server.url.trimEnd('/')}/auth/v1/$path") {
                header("apikey", server.publishableKey)
                if (token != null) header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
    }

    private suspend fun request(send: suspend HttpClient.() -> HttpResponse): Answer = try {
        val response = http.send()
        Answer.Status(response.status.value, response.bodyAsText())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Answer.Offline
    } catch (e: Exception) {
        // Only its kind: the message of a network error can hold what was sent.
        logger.error(TAG, "A request failed: ${e::class.simpleName}")
        Answer.Status(0, "")
    }

    private fun Answer.Status.session(knownEmail: String): Session? {
        if (code != HTTP_OK) return null
        val grant = runCatching { json.decodeFromString(Grant.serializer(), body) }.getOrNull() ?: return null
        return Session(grant.accessToken, grant.refreshToken, clock.now().epochSeconds + grant.expiresIn, grant.user?.email ?: knownEmail)
    }

    /** Supabase's name for what went wrong, such as `bad_jwt`: words of its own, never the person's. */
    private fun Answer.Status.reason(): String = runCatching { json.decodeFromString(Problem.serializer(), body).code }.getOrNull().orEmpty()

    // Both are only called with the lock held.
    private suspend fun load(): Session? = (saved.value ?: withContext(ioDispatcher) {
        Saved(settings.value.getStringOrNull(SESSION)?.let { text -> runCatching { json.decodeFromString(Session.serializer(), text) }.getOrNull() })
    }.also { saved.value = it }).session

    private suspend fun save(session: Session?) {
        withContext(ioDispatcher) { if (session == null) settings.value.remove(SESSION) else settings.value.putString(SESSION, json.encodeToString(Session.serializer(), session)) }
        saved.value = Saved(session)
    }

    private sealed interface Answer {
        data object Offline : Answer

        class Status(val code: Int, val body: String) : Answer {
            fun needsSignIn() = code.needsSignIn(body)
        }
    }

    private class Saved(val session: Session?)

    @Serializable
    private data class Session(val accessToken: String, val refreshToken: String, val expiresAt: Long, val email: String, val profile: Profile? = null)

    /** As the Edge Function `account` answers, and as it is kept with the session. */
    @Serializable
    private class Profile(
        val id: String? = null,
        val username: String? = null,
        @SerialName("photo_path") val photoPath: String? = null,
        @SerialName("next_username") val nextUsername: String? = null,
        @SerialName("photo_waits") val photoWaits: Boolean = false,
        val refused: Boolean = false,
    )

    @Serializable
    private class GoogleGrant(val provider: String, @SerialName("id_token") val idToken: String, val nonce: String)

    @Serializable
    private class RefreshGrant(@SerialName("refresh_token") val refreshToken: String)

    @Serializable
    private class Grant(
        @SerialName("access_token") val accessToken: String,
        @SerialName("refresh_token") val refreshToken: String,
        @SerialName("expires_in") val expiresIn: Long,
        val user: User? = null,
    )

    @Serializable
    private class User(val email: String? = null)

    @Serializable
    private class Problem(@SerialName("error_code") val code: String? = null)

    private companion object {
        const val TAG = "Account"

        // Saved on phones: never rename it.
        const val SESSION = "account.session"
        const val HTTP_OK = 200
        const val HTTP_TOO_MANY = 429
        val CLIENT_ERRORS = 400..499

        /** A session about to run out is renewed first, so it holds until the last byte of a video is up. */
        const val EARLY_SECONDS = 300L
        const val CONNECT_TIMEOUT_MILLIS = 8_000L
        const val REQUEST_TIMEOUT_MILLIS = 30_000L
    }
}

/** Whether an Edge Function refused a request for want of a session: a 401 alone can also mean a wrong app key. */
internal fun Int.needsSignIn(body: String): Boolean = this == 401 && "\"sign_in\"" in body
