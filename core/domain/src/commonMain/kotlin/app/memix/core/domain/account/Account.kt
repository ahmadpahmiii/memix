package app.memix.core.domain.account

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.hub.HubAgeUseCase
import app.memix.core.domain.hub.HubOpenUseCase
import app.memix.core.domain.hub.HubProfile
import app.memix.core.domain.hub.SaveProfileResult
import app.memix.core.domain.sound.NetworkStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/*
 * Signing in with Google (L-76, spec docs/ux/specs/L-76-sign-in.md). Only two things need it: posting a meme to the hub and sharing a meme as a template, so that the server can
 * write down who sent what. The age question comes first; nobody below the age gets as far as Google. Everything else in Memix works without an account.
 */

/** The account somebody signed in with. Its [email] is shown to that person only; [profile] is what others see of them in the hub (L-77), null until it is known or chosen. */
data class Account(val email: String, val profile: HubProfile? = null)

sealed interface GoogleAnswer {
    /** Google's proof that the person at this phone owns an account, for the server to check. [nonce] ties it to this one attempt. */
    class Proof(val idToken: String, val nonce: String) : GoogleAnswer

    /** The person closed Google's window. */
    data object Closed : GoogleAnswer

    data object NoAccountOnPhone : GoogleAnswer

    /** This build has no client id, or the phone has no working Google Play services; on iPhone always, until Sign in with Apple is there too (Apple asks for both). */
    data object Unavailable : GoogleAnswer

    data object Failed : GoogleAnswer
}

/** Google's own sign-in window. Implemented in :platform:services. */
interface GoogleSignIn {
    suspend fun ask(): GoogleAnswer

    /** From now on Google asks again which account to use. */
    suspend fun forget()
}

/** The account on the server and the session on this phone. Implemented in :core:data. */
interface Accounts {
    /** Null: nobody is signed in. */
    fun observe(): Flow<Account?>

    /** Signs in, and makes the account the first time. */
    suspend fun signIn(proof: GoogleAnswer.Proof): Outcome<Unit>

    suspend fun signOut()

    /** Deletes the account with its username and photo, the memes it posted, what it said under its username and the templates that still wait. */
    suspend fun delete(): Outcome<Unit>

    /** Asks the server for the [Account.profile] again; without a connection it stays as it is. */
    suspend fun refreshProfile()

    /** [photoJpeg]: a new photo; null keeps the one there is, unless [removesPhoto]. */
    suspend fun saveProfile(username: String, photoJpeg: ByteArray?, removesPhoto: Boolean): SaveProfileResult
}

enum class SignInResult { SIGNED_IN, CLOSED, NEEDS_AGE, NO_ACCOUNT_ON_PHONE, UNAVAILABLE, OFFLINE, FAILED }

/** What is left to do before somebody may post a meme or share a template. */
enum class SignInStep { ASK_AGE, TOO_YOUNG, SIGN_IN, CHOOSE_USERNAME, DONE }

class SignInUseCase(private val google: GoogleSignIn, private val accounts: Accounts, private val age: HubAgeUseCase, private val hubOpen: HubOpenUseCase, private val network: NetworkStatus) {
    fun observeStep(): Flow<SignInStep> = combine(age.observe(), accounts.observe(), hubOpen()) { mayTakePart, account, isHubOpen ->
        when {
            mayTakePart == null -> SignInStep.ASK_AGE
            !mayTakePart -> SignInStep.TOO_YOUNG
            account == null -> SignInStep.SIGN_IN
            // Where there is no hub, nobody sees a username.
            isHubOpen && account.profile?.person == null -> SignInStep.CHOOSE_USERNAME
            else -> SignInStep.DONE
        }
    }.distinctUntilChanged()

    /** The age first: without a year that is old enough Google is never asked and no account is made. */
    suspend operator fun invoke(): SignInResult {
        if (age.mayTakePart() != true) return SignInResult.NEEDS_AGE
        // Google's window can't tell being offline from any other trouble.
        if (!network.observeOnline().first()) return SignInResult.OFFLINE
        return when (val answer = google.ask()) {
            is GoogleAnswer.Proof -> when (val result = accounts.signIn(answer)) {
                is Outcome.Success -> SignInResult.SIGNED_IN
                is Outcome.Failure -> if (result.error == AppError.Offline) SignInResult.OFFLINE else SignInResult.FAILED
            }
            GoogleAnswer.Closed -> SignInResult.CLOSED
            GoogleAnswer.NoAccountOnPhone -> SignInResult.NO_ACCOUNT_ON_PHONE
            GoogleAnswer.Unavailable -> SignInResult.UNAVAILABLE
            GoogleAnswer.Failed -> SignInResult.FAILED
        }
    }
}

/** The account in About: who is signed in, signing out and deleting it. */
class MyAccountUseCase(private val google: GoogleSignIn, private val accounts: Accounts) {
    fun observe(): Flow<Account?> = accounts.observe()

    suspend fun signOut() {
        accounts.signOut()
        google.forget()
    }

    suspend fun delete(): Outcome<Unit> {
        val result = accounts.delete()
        if (result is Outcome.Success) google.forget()
        return result
    }
}
