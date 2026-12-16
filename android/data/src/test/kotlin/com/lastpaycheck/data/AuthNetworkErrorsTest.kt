package com.lastpaycheck.data

import com.lastpaycheck.data.auth.AuthStore
import com.lastpaycheck.data.auth.SupabaseAccountRepository
import com.lastpaycheck.data.remote.error.RemoteCalls
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.RemoteFailure
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AuthNetworkErrorsTest {
    private class Store : AuthStore {
        var value: String? = null
        var fail = false
        override fun read() = value
        override fun write(value: String) {
            if (fail) throw IOException()
            this.value = value
        }
        override fun clear() {
            value = null
        }
    }

    @Test fun authHttpErrorsKeepTheirTypedCategoryWithoutErasingStoredTokens() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            val repo = SupabaseAccountRepository(
                server.url("/").toString(),
                "public",
                store,
                nowSeconds = { 0 }
            )
            server.enqueue(MockResponse().setBody(SESSION))
            assertTrue(repo.signIn("a@b.com", "password") is AuthResult.Success)
            val saved = store.value
            val cases = mapOf(
                400 to RemoteFailure.BAD_REQUEST, 401 to RemoteFailure.AUTH_REQUIRED,
                403 to RemoteFailure.FORBIDDEN, 404 to RemoteFailure.NOT_FOUND,
                429 to RemoteFailure.RATE_LIMITED, 500 to RemoteFailure.SERVER,
                502 to RemoteFailure.SERVER, 503 to RemoteFailure.SERVER,
                504 to RemoteFailure.SERVER
            )
            for ((status, expected) in cases) {
                server.enqueue(MockResponse().setResponseCode(status).setBody("{}"))
                val result = repo.current() as AuthResult.Failure
                assertEquals(GameError.Remote(expected, status), result.detail)
                assertEquals(saved, store.value)
            }
            assertEquals(cases.size + 1, server.requestCount)
        }
    }

    @Test fun badJsonAndUnexpectedSuccessAreResponseErrorsNotStorageFailures() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            val repo = SupabaseAccountRepository(server.url("/").toString(), "public", store)
            for (payload in listOf("{", "[]", "{}", "null", "<html>failure</html>")) {
                server.enqueue(MockResponse().setBody(payload))
                assertEquals(
                    AuthError.INVALID_RESPONSE,
                    (
                        repo.signIn(
                            "a@b.com",
                            "pass"
                        ) as AuthResult.Failure
                        ).reason
                )
                assertNull(store.value)
            }
        }
    }

    @Test fun offlineAndStorageErrorsAreDistinct() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            var connected = false
            val repo = SupabaseAccountRepository(
                server.url("/").toString(),
                "public",
                store,
                hasConnection = { connected }
            )
            val failure = repo.signIn("a@b.com", "pass") as AuthResult.Failure
            assertEquals(GameError.Remote(RemoteFailure.OFFLINE), failure.detail)
            assertEquals(0, server.requestCount)
            connected = true
            store.fail = true
            server.enqueue(MockResponse().setBody(SESSION))
            assertEquals(AuthResult.Failure(AuthError.STORAGE), repo.signIn("a@b.com", "pass"))
            assertNull(store.value)
        }
    }

    @Test fun timeoutsDnsDisconnectAndUnknownAreTypedAndCancellationIsNotAnError() = runBlocking {
        val calls = RemoteCalls(Json) { true }
        for ((error, reason) in listOf(
            SocketTimeoutException() to RemoteFailure.TIMEOUT,
            UnknownHostException() to RemoteFailure.DNS,
            IOException() to RemoteFailure.CONNECTION
        )) {
            assertEquals(
                DomainResult.Failure(GameError.Remote(reason)),
                calls.execute<Unit> { throw error }
            )
        }
        assertEquals(
            DomainResult.Failure(GameError.Remote(RemoteFailure.UNKNOWN)),
            calls.execute<Unit> { throw IllegalStateException("private details") }
        )
        try {
            calls.execute<Unit> { throw kotlinx.coroutines.CancellationException() }
            fail()
        } catch (
            _: kotlinx.coroutines.CancellationException
        ) {
            Unit
        }
    }

    companion object {
        const val SESSION = """{"access_token":"access","refresh_token":"refresh",""" +
            """"expires_in":3600}"""
    }
}
