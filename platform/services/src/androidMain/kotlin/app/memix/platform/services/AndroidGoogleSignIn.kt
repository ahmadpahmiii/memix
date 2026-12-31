package app.memix.platform.services

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import app.memix.core.domain.AppConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.account.GoogleAnswer
import app.memix.core.domain.account.GoogleSignIn
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Google's own window over the app (L-76), through Android's Credential Manager. Nothing here logs the proof or who the person is. */
internal class AndroidGoogleSignIn(
    private val context: Context,
    private val config: AppConfig,
    private val currentActivity: CurrentActivity,
    private val logger: Logger,
    private val mainDispatcher: CoroutineDispatcher,
) : GoogleSignIn {
    private val credentials by lazy { CredentialManager.create(context) }

    override suspend fun ask(): GoogleAnswer {
        val clientId = config.googleWebClientId
        if (clientId.isEmpty()) return GoogleAnswer.Unavailable
        // Google signs the hash into its proof and the server gets the number itself, so a proof that was caught on the way is worth nothing.
        val nonce = randomHex()
        val option = GetSignInWithGoogleOption.Builder(clientId).setNonce(sha256(nonce)).build()
        return withContext(mainDispatcher) {
            val activity = currentActivity.resumedActivity ?: return@withContext GoogleAnswer.Failed
            try {
                credentials.getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential.toAnswer(nonce)
            } catch (e: GetCredentialCancellationException) {
                GoogleAnswer.Closed
            } catch (e: NoCredentialException) {
                GoogleAnswer.NoAccountOnPhone
            } catch (e: GetCredentialProviderConfigurationException) {
                GoogleAnswer.Unavailable
            } catch (e: GetCredentialUnsupportedException) {
                GoogleAnswer.Unavailable
            } catch (e: GetCredentialException) {
                logger.error(TAG, "Google's window failed: ${e.type}")
                GoogleAnswer.Failed
            }
        }
    }

    override suspend fun forget() {
        try {
            credentials.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            logger.debug(TAG, "The last account wasn't forgotten: ${e.type}")
        }
    }

    private fun Credential.toAnswer(nonce: String): GoogleAnswer {
        if (this !is CustomCredential || type !in GOOGLE_TYPES) return GoogleAnswer.Failed
        return try {
            GoogleAnswer.Proof(GoogleIdTokenCredential.createFrom(data).idToken, nonce)
        } catch (e: GoogleIdTokenParsingException) {
            logger.error(TAG, "Google's answer couldn't be read")
            GoogleAnswer.Failed
        }
    }

    private fun randomHex(): String = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes).toHexString()

    private fun sha256(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).toHexString()

    private companion object {
        const val TAG = "GoogleSignIn"
        const val NONCE_BYTES = 32

        /** The library knows both names, for the button's window and for the sheet; which one an answer carries is up to the Play services on the phone. */
        val GOOGLE_TYPES = setOf(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL)
    }
}
