package app.memix.platform.services

import app.memix.core.domain.account.GoogleAnswer
import app.memix.core.domain.account.GoogleSignIn

/**
 * No signing in on iPhone yet (L-76): Apple lets an app offer Google's sign-in only next to an equal one such as Sign in with Apple (App Review Guideline 4.8), so both come together.
 * Until then nobody can post to the hub or share a template from an iPhone, and the screen says so.
 */
internal class IosGoogleSignIn : GoogleSignIn {
    override suspend fun ask(): GoogleAnswer = GoogleAnswer.Unavailable

    override suspend fun forget() = Unit
}
