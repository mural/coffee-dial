package com.coffeedial.admin

import com.coffeedial.auth.AuthProvider
import com.coffeedial.auth.AuthRepository
import com.coffeedial.auth.AuthState
import com.coffeedial.auth.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

class AdminClientTest {
    private class Auth : AuthRepository {
        override val state = MutableStateFlow<AuthState>(
            AuthState.LoggedIn(User("subject", provider = AuthProvider.GOOGLE))
        )
        override suspend fun syncCredential() = "credential"
        override suspend fun signInWithGoogle() {}
        override suspend fun signInWithApple() {}
        override suspend fun signOut() {
            state.value = AuthState.LoggedOut
        }
    }

    @Test fun requiresServerPermissionAndDoesNotSendEmailAsAuthority() = runTest {
        val client = AdminClient(Auth()) { url, headers ->
            assertEquals("https://auth-coffee.muralooo.win/api/admin/access", url)
            assertEquals(mapOf("Authorization" to "Bearer credential"), headers)
            """{"allowed":false}"""
        }
        assertFalse(client.allowed())
    }

    @Test fun discardsAdminResponseIfAccountChangesDuringRequest() = runTest {
        val auth = Auth()
        val client = AdminClient(auth) { _, _ ->
            auth.signOut()
            """{"allowed":true}"""
        }
        assertFailsWith<IllegalStateException> { client.allowed() }
    }

    @Test fun loggedOutCannotFetchData() = runTest {
        val auth = Auth()
        auth.signOut()
        val client = AdminClient(auth) { _, _ -> error("must not request") }
        assertFailsWith<IllegalStateException> { client.overview() }
    }

    @Test fun missingSyncCredentialFailsBeforeRequest() = runTest {
        val noCredAuth = object : AuthRepository {
            override val state = MutableStateFlow<AuthState>(
                AuthState.LoggedIn(User("subject", provider = AuthProvider.GOOGLE))
            )
            override suspend fun syncCredential(): String? = null
            override suspend fun signInWithGoogle() {}
            override suspend fun signInWithApple() {}
            override suspend fun signOut() {}
        }
        val client = AdminClient(noCredAuth) { _, _ -> error("must not request") }
        assertFailsWith<IllegalStateException> { client.allowed() }
    }

    @Test fun overviewAndDetailEncodeQueryParamsAndDecodePayloads() = runTest {
        val urls = mutableListOf<String>()
        val client = AdminClient(Auth()) { url, _ ->
            urls += url
            if (url.contains("/overview?")) {
                """
                {
                  "accounts": 2,
                  "shots": 10,
                  "ratingSum": 42,
                  "shots7Days": 3,
                  "accountsPage": [
                    {"subject":"sub/1","email":"a@b.com","revision":5,"confirmedAt":100,"shots":4,"ratingSum":16}
                  ],
                  "next": "cursor 2",
                  "daily": [{"label":"2026-12-10","count":3}],
                  "styles": [{"label":"Espresso","count":7}]
                }
                """.trimIndent()
            } else {
                """
                {
                  "account": {"subject":"sub/1","email":"a@b.com","revision":5,"confirmedAt":100,"shots":4,"ratingSum":16},
                  "revision": 5,
                  "beans": [],
                  "shots": []
                }
                """.trimIndent()
            }
        }

        val overview = client.overview(after = "cur+1/2")
        val detail = client.detail(subject = "sub/1")

        assertEquals(
            "https://auth-coffee.muralooo.win/api/admin/overview?after=cur%2b1%2f2",
            urls[0]
        )
        assertEquals(
            "https://auth-coffee.muralooo.win/api/admin/account?subject=sub%2f1",
            urls[1]
        )
        assertEquals(2, overview.accounts)
        assertEquals("cursor 2", overview.next)
        assertEquals("sub/1", detail.account.subject)
        assertEquals(5L, detail.revision)
    }
}
