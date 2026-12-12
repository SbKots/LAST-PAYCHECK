package com.lastpaycheck.data

import com.lastpaycheck.data.auth.AuthStore
import com.lastpaycheck.data.auth.SupabaseAccountRepository
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.RemoteFailure
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseAccountRepositoryTest {
    @Test fun providerTokenRefreshesExpiredAuthAndIsUnavailableAfterSignOut() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore()
            var now = 0L
            val repo = SupabaseAccountRepository(
                server.url("/").toString(),
                "public",
                store,
                nowSeconds = { now }
            )
            assertNull(repo.providerToken())
            assertEquals(0, server.requestCount)
            server.enqueue(MockResponse().setBody(SESSION))
            repo.signIn("a@b.com", "password")
            server.takeRequest()
            now = 4000
            server.enqueue(MockResponse().setBody(SESSION.replace("access-1", "access-2")))
            server.enqueue(MockResponse().setBody("""{"id":"user-1","email":"a@b.com"}"""))
            assertEquals("access-2", repo.providerToken())
            assertTrue(server.takeRequest().path!!.contains("refresh_token"))
            assertEquals("Bearer access-2", server.takeRequest().getHeader("Authorization"))
            server.enqueue(MockResponse().setResponseCode(204))
            repo.signOut()
            server.takeRequest()
            assertNull(repo.providerToken())
        }
    }

    @Test
    fun damagedAccountSessionCanBeClearedWithoutTouchingGameStorage() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore().apply { value = "damaged-session" }
            val repo = SupabaseAccountRepository(server.url("/").toString(), "public", store)
            assertEquals(AuthResult.Failure(AuthError.STORAGE), repo.current())
            assertEquals(AuthResult.Success(Unit), repo.signOut())
            assertNull(store.value)
            assertEquals(0, server.requestCount)
        }
    }

    @Test fun realAuthContractStoresTokensWithoutPasswordAndRestoresProfile() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore()
            val repo =
                SupabaseAccountRepository(
                    server.url("/").toString(),
                    "public",
                    store,
                    nowSeconds = { 0 }
                )
            server.enqueue(MockResponse().setBody(SESSION))
            assertEquals(
                AuthResult.Success(AuthOutcome.SIGNED_IN),
                repo.signIn("a@b.com", "my-password")
            )
            val signIn = server.takeRequest()
            assertEquals("/auth/v1/token?grant_type=password", signIn.path)
            assertEquals("public", signIn.getHeader("apikey"))
            assertTrue(signIn.body.readUtf8().contains("my-password"))
            assertFalse(checkNotNull(store.value).contains("my-password"))
            server.enqueue(MockResponse().setBody("""{"id":"user-1","email":"a@b.com"}"""))
            val reopened =
                SupabaseAccountRepository(
                    server.url("/").toString(),
                    "public",
                    store,
                    nowSeconds = { 0 }
                )
            val profile = reopened.current() as AuthResult.Success
            assertEquals("a@b.com", profile.value?.email)
            assertEquals("Bearer access-1", server.takeRequest().getHeader("Authorization"))
            server.enqueue(MockResponse().setResponseCode(204))
            assertEquals(AuthResult.Success(Unit), reopened.signOut())
            assertNull(store.value)
            assertEquals("/auth/v1/logout?scope=local", server.takeRequest().path)
        }
    }

    @Test fun refreshesExpiredSessionBeforeFetchingUser() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore()
            var now = 0L
            val repo =
                SupabaseAccountRepository(
                    server.url("/").toString(),
                    "public",
                    store,
                    nowSeconds = { now }
                )
            server.enqueue(MockResponse().setBody(SESSION))
            repo.signIn("a@b.com", "password")
            server.takeRequest()
            now = 4000
            server.enqueue(MockResponse().setBody(SESSION.replace("access-1", "access-2")))
            server.enqueue(MockResponse().setBody("""{"id":"user-1","email":"a@b.com"}"""))
            assertTrue(repo.current() is AuthResult.Success)
            val refresh = server.takeRequest()
            assertEquals("/auth/v1/token?grant_type=refresh_token", refresh.path)
            assertTrue(refresh.body.readUtf8().contains("refresh-1"))
            assertEquals("Bearer access-2", server.takeRequest().getHeader("Authorization"))
        }
    }

    @Test fun confirmationRecoveryAndServerFailuresAreTyped() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore()
            val repo = SupabaseAccountRepository(server.url("/").toString(), "public", store)
            server.enqueue(MockResponse().setBody("""{"id":"pending"}"""))
            assertEquals(
                AuthResult.Success(AuthOutcome.CONFIRM_EMAIL),
                repo.signUp("a@b.com", "password")
            )
            assertNull(store.value)
            server.enqueue(MockResponse().setBody("{}"))
            assertEquals(AuthResult.Success(AuthOutcome.RECOVERY_SENT), repo.recover("a@b.com"))
            server.enqueue(
                MockResponse().setResponseCode(
                    400
                ).setBody("""{"error_code":"email_not_confirmed"}""")
            )
            assertEquals(
                AuthResult.Failure(AuthError.UNCONFIRMED),
                repo.signIn("a@b.com", "password")
            )
            server.enqueue(MockResponse().setResponseCode(400).setBody("{}"))
            assertEquals(AuthResult.Failure(AuthError.CREDENTIALS), repo.signIn("a@b.com", "wrong"))
            server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
            assertEquals(
                AuthResult.Failure(
                    AuthError.RATE_LIMIT,
                    GameError.Remote(RemoteFailure.RATE_LIMITED, 429)
                ),
                repo.recover("a@b.com")
            )
            server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
            assertEquals(
                AuthResult.Failure(
                    AuthError.SERVER,
                    GameError.Remote(RemoteFailure.SERVER, 503)
                ),
                repo.recover("a@b.com")
            )
        }
    }

    @Test fun obfuscatedExistingUserSignupNeverCreatesAnAuthenticatedSession() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore()
            val repo = SupabaseAccountRepository(server.url("/").toString(), "public", store)
            server.enqueue(
                MockResponse().setBody(
                    """{"id":"masked-user","email":"existing@example.invalid","identities":[]}"""
                )
            )
            assertEquals(
                AuthResult.Success(AuthOutcome.CONFIRM_EMAIL),
                repo.signUp("existing@example.invalid", "test-password")
            )
            assertNull(store.value)
            assertEquals(AuthResult.Success(null), repo.current())
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun currentSupabaseCodeFieldDistinguishesUnconfirmedFromBadCredentials() = runBlocking {
        MockWebServer().use { server ->
            val repo =
                SupabaseAccountRepository(server.url("/").toString(), "public", MemoryStore())
            for ((code, expected) in listOf(
                "email_not_confirmed" to AuthError.UNCONFIRMED,
                "invalid_credentials" to AuthError.CREDENTIALS,
                "unexpected_failure" to AuthError.SERVER
            )) {
                server.enqueue(MockResponse().setResponseCode(400).setBody("{\"code\":\"$code\"}"))
                assertEquals(
                    expected,
                    (
                        repo.signIn(
                            "qa@example.invalid",
                            "same-password"
                        ) as AuthResult.Failure
                        ).reason
                )
            }
        }
    }

    @Test fun revokedRefreshClearsAuthButOfflineRetainsItForRetry() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore()
            var now = 0L
            var online = true
            val repo = SupabaseAccountRepository(
                server.url("/").toString(),
                "public",
                store,
                nowSeconds = { now },
                hasConnection = { online }
            )
            server.enqueue(MockResponse().setBody(SESSION))
            repo.signIn("qa@example.invalid", "same-password")
            val saved = store.value
            now = 4000
            online = false
            assertEquals(AuthError.NETWORK, (repo.current() as AuthResult.Failure).reason)
            assertEquals(saved, store.value)
            online = true
            server.enqueue(
                MockResponse().setResponseCode(
                    400
                ).setBody("{\"code\":\"refresh_token_already_used\"}")
            )
            assertEquals(AuthError.AUTH_REQUIRED, (repo.current() as AuthResult.Failure).reason)
            assertNull(store.value)
            assertEquals(AuthResult.Success(null), repo.current())
            assertEquals(2, server.requestCount)
        }
    }

    @Test fun identicalPasswordsAcrossTwoAccountsNeverShareProtectedStorage() = runBlocking {
        MockWebServer().use { server ->
            val stores = listOf(MemoryStore(), MemoryStore())
            val profiles = stores.mapIndexed { index, store ->
                server.enqueue(MockResponse().setBody(SESSION.replace("access-1", "access-$index")))
                val repo = SupabaseAccountRepository(server.url("/").toString(), "public", store)
                assertEquals(
                    AuthResult.Success(AuthOutcome.SIGNED_IN),
                    repo.signIn("qa$index@example.invalid", "same-password")
                )
                server.enqueue(
                    MockResponse().setBody(
                        "{\"id\":\"owner-$index\",\"email\":\"qa$index@example.invalid\"}"
                    )
                )
                (repo.current() as AuthResult.Success).value
            }
            assertEquals("owner-0", profiles[0]?.id)
            assertEquals("owner-1", profiles[1]?.id)
            assertFalse(stores[0].value == stores[1].value)
            assertTrue(stores.all { !it.value!!.contains("same-password") })
        }
    }

    @Test fun expiredSessionRefreshIsSerializedAcrossConcurrentCallers() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore()
            var now = 0L
            val repo =
                SupabaseAccountRepository(
                    server.url("/").toString(),
                    "public",
                    store,
                    nowSeconds = { now }
                )
            server.enqueue(MockResponse().setBody(SESSION))
            repo.signIn("qa@example.invalid", "same-password")
            server.takeRequest()
            now = 4000
            server.enqueue(MockResponse().setBody(SESSION))
            repeat(2) { server.enqueue(MockResponse().setBody("{\"id\":\"owner\"}")) }
            val first = async { repo.current() }
            val second = async { repo.current() }
            assertTrue(first.await() is AuthResult.Success)
            assertTrue(second.await() is AuthResult.Success)
            val paths = List(3) { server.takeRequest().path!! }
            assertEquals(1, paths.count { it.contains("refresh_token") })
            assertEquals(2, paths.count { it.endsWith("/user") })
        }
    }

    @Test fun failedLoginDoesNotDestroyThePreviousAuthSession() = runBlocking {
        MockWebServer().use { server ->
            val store = MemoryStore()
            val repo = SupabaseAccountRepository(server.url("/").toString(), "public", store)
            server.enqueue(MockResponse().setBody(SESSION))
            repo.signIn("a@example.invalid", "same-password")
            val before = store.value
            server.enqueue(
                MockResponse().setResponseCode(400).setBody("{\"code\":\"invalid_credentials\"}")
            )
            assertEquals(
                AuthError.CREDENTIALS,
                (repo.signIn("b@example.invalid", "wrong-password") as AuthResult.Failure).reason
            )
            assertEquals(before, store.value)
        }
    }

    private class MemoryStore : AuthStore {
        var value: String? = null
        override fun read() = value
        override fun write(value: String) {
            this.value = value
        }
        override fun clear() {
            value = null
        }
    }

    private companion object {
        const val SESSION = """{"access_token":"access-1","refresh_token":"refresh-1",""" +
            """"expires_in":3600}"""
    }
}
