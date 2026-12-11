package com.coffeedial.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class AuthTest {
    @Test fun emailValidationRejectsInvalidFormatsAndAcceptsTrimmedValidEmail() {
        assertTrue(isValidEmail("barista@example.com"))
        assertTrue(isValidEmail("  user@domain.co  "))
        assertFalse(isValidEmail(""))
        assertFalse(isValidEmail("a@b."))
        assertFalse(isValidEmail("a@bc"))
        assertFalse(isValidEmail("user.example.com"))
        assertFalse(isValidEmail("bad user@example.com"))
    }

    @Test fun inMemoryAuthRepositoryDefaultsAndSignOut() = runTest {
        val initial = AuthState.LoggedIn(
            User(id = "u1", email = "u@example.com", provider = AuthProvider.GOOGLE)
        )
        val repo = InMemoryAuthRepository(initial)

        assertEquals(initial, repo.state.value)
        assertNull(repo.syncCredential())
        assertNull(repo.refreshSyncCredential("tok"))
        assertFalse(repo.isWebPlatform)
        assertFalse(repo.supportsBrowserSignIn)

        repo.signInWithGoogle()
        repo.signInWithApple()
        repo.signInWithBrowser()
        repo.authenticationRequired("tok")
        assertEquals(initial, repo.state.value)

        repo.signOut()
        assertEquals(AuthState.LoggedOut, repo.state.value)
    }

    @Test fun revokeSyncCredentialSkipsNonSessionTokens() = runTest {
        revokeSyncCredential(null)
        revokeSyncCredential("")
        revokeSyncCredential("eyJ.google.id.token")
    }
}
