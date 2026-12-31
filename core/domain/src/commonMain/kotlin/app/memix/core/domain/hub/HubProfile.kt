package app.memix.core.domain.hub

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.account.Accounts
import app.memix.core.domain.community.ReadSquarePictureUseCase
import app.memix.core.model.project.MediaOrigin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/*
 * The username and photo of a signed-in person in the hub (L-77, spec docs/ux/specs/L-77-username-and-photo.md). They choose both; nothing of their Google account is shown. The owner
 * looks at them before anyone else sees them; until then, and for whoever isn't signed in, the made-up name ([HubName]) shows.
 */

/** Who posted or said something, when they have a username. */
data class HubPerson(val id: String, val username: String, val photoUrl: String?)

/** The user's own username and photo. [nextUsername] and [photoWaits]: what the owner hasn't looked at yet; [refused]: the owner said no to the last change. */
data class HubProfile(val id: String?, val username: String?, val photoUrl: String?, val nextUsername: String?, val photoWaits: Boolean, val refused: Boolean) {
    val isWaiting: Boolean get() = nextUsername != null || photoWaits

    /** As the user sees themselves: by the username they chose last. Null before they chose one. */
    val person: HubPerson? get() = (nextUsername ?: username)?.let { HubPerson(id.orEmpty(), it, photoUrl) }
}

enum class SaveProfileResult { SAVED, TAKEN, NOT_ALLOWED, LIMIT, OFFLINE, SIGN_IN, FAILED }

/** Which way a typed username can't be one; the server has the same rules (supabase/functions/account). */
enum class UsernameProblem { FORM, NOT_ALLOWED }

const val MAX_USERNAME_CHARACTERS = 20

/** What of [typed] can be in a username: small letters, digits and _. */
fun cleanUsername(typed: String): String = typed.lowercase().map { if (it == ' ') '_' else it }.filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.joinToString("").take(MAX_USERNAME_CHARACTERS)

fun usernameProblem(username: String): UsernameProblem? = when {
    username.length !in MIN_USERNAME_CHARACTERS..MAX_USERNAME_CHARACTERS || cleanUsername(username) != username || username.none { it in 'a'..'z' } -> UsernameProblem.FORM
    // Seven digits are a phone number.
    RESERVED.containsMatchIn(username) || username.count { it.isDigit() } >= PHONE_NUMBER_DIGITS -> UsernameProblem.NOT_ALLOWED
    else -> null
}

private const val MIN_USERNAME_CHARACTERS = 3
private const val PHONE_NUMBER_DIGITS = 7
private val RESERVED = Regex("memix|admin|official|moderator|support|^mod$|^staff$|^system$")

/** The side of the square photo, in pixels: sharp in the largest place it is shown. */
private const val PHOTO_PX = 288

/** Choosing and changing the username and the photo. */
class HubProfileUseCase(private val accounts: Accounts, private val hubOpen: HubOpenUseCase, private val readPicture: ReadSquarePictureUseCase, private val analytics: Analytics) {
    /** Null: nobody is signed in, or they chose nothing yet. */
    fun observe(): Flow<HubProfile?> = accounts.observe().map { it?.profile }

    /** The same, and whether there is a hub to have a username for. */
    fun observeWithHub(): Flow<Pair<HubProfile?, Boolean>> = combine(observe(), hubOpen()) { profile, open -> profile to open }

    /** Asks the server what became of the last change. */
    suspend fun refresh() = accounts.refreshProfile()

    /** The picked photo as it would be sent, or null when it can't be read. */
    suspend fun readPhoto(origin: MediaOrigin): ByteArray? = readPicture(origin, PHOTO_PX)

    /** [photoJpeg]: a new photo; null keeps the one there is, unless [removesPhoto]. */
    suspend fun save(username: String, photoJpeg: ByteArray?, removesPhoto: Boolean): SaveProfileResult {
        val result = accounts.saveProfile(username, photoJpeg, removesPhoto)
        if (result == SaveProfileResult.SAVED) analytics.log(AnalyticsEvent.HubProfileSave(hasNewPhoto = photoJpeg != null))
        return result
    }
}
