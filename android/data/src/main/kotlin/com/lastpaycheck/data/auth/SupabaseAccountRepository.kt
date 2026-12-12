package com.lastpaycheck.data.auth

import android.content.Context
import com.lastpaycheck.data.remote.error.httpFailure
import com.lastpaycheck.data.remote.error.networkFailure
import com.lastpaycheck.domain.model.Account
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.RemoteFailure
import com.lastpaycheck.domain.repository.AccountRepository
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Serializes authentication and refresh against protected local session storage. Network failures are
 * typed outcomes; credentials and server response bodies are not suitable for user-facing messages.
 */
class SupabaseAccountRepository internal constructor(
    baseUrl: String,
    private val publicKey: String,
    private val store: AuthStore,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(25, TimeUnit.SECONDS).followRedirects(false)
        .retryOnConnectionFailure(false).build(),
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
    private val hasConnection: () -> Boolean = { true }
) : AccountRepository {
    constructor(context: Context, baseUrl: String, publicKey: String) : this(
        baseUrl,
        publicKey,
        ProtectedAuthStore(context.applicationContext),
        hasConnection = {
            val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
            manager?.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(
                android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET
            ) == true
        }
    )

    private val base = baseUrl.toHttpUrl()
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun providerToken(): String? {
        val account = current()
        if (account !is AuthResult.Success || account.value == null) return null
        val result = guarded { AuthResult.Success(readSession()?.accessToken) }
        return (result as? AuthResult.Success)?.value
    }

    override suspend fun current(): AuthResult<Account?> = guarded {
        val saved = readSession()
            ?: return@guarded AuthResult.Success(null)
        val session = if (saved.expiresAt <= nowSeconds() + 60) {
            when (
                val refreshed = request(
                    "token?grant_type=refresh_token",
                    buildJsonObject {
                        put("refresh_token", saved.refreshToken)
                    }
                )
            ) {
                is HttpResult.Ok -> saveSession(refreshed.body)
                is HttpResult.Error -> {
                    if (refreshed.reason == AuthError.AUTH_REQUIRED) clearSession()
                    return@guarded AuthResult.Failure(refreshed.reason, refreshed.detail)
                }
            }
        } else {
            saved
        }
        when (val result = request("user", token = session.accessToken, get = true)) {
            is HttpResult.Ok -> {
                val user = json.decodeFromString<RemoteUser>(result.body.toString())
                require(user.id.isNotBlank())
                AuthResult.Success(Account(user.id, user.email))
            }
            is HttpResult.Error -> AuthResult.Failure(result.reason, result.detail)
        }
    }

    override suspend fun signIn(email: String, password: String) = authenticate(
        "token?grant_type=password",
        email,
        password
    )

    override suspend fun signUp(email: String, password: String) = authenticate(
        "signup",
        email,
        password
    )

    private suspend fun authenticate(path: String, email: String, password: String) = guarded {
        when (
            val result = request(
                path,
                buildJsonObject {
                    put("email", email)
                    put("password", password)
                }
            )
        ) {
            is HttpResult.Ok -> {
                if (!result.body["access_token"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) {
                    saveSession(result.body)
                    AuthResult.Success(AuthOutcome.SIGNED_IN)
                } else if (path == "signup" && (
                        !result.body["id"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() ||
                            !(result.body["user"] as? JsonObject)?.get("id")
                                ?.jsonPrimitive?.contentOrNull.isNullOrBlank()
                        )
                ) {
                    AuthResult.Success(AuthOutcome.CONFIRM_EMAIL)
                } else {
                    AuthResult.Failure(AuthError.INVALID_RESPONSE)
                }
            }
            is HttpResult.Error -> AuthResult.Failure(result.reason, result.detail)
        }
    }

    override suspend fun recover(email: String) = guarded {
        when (val result = request("recover", buildJsonObject { put("email", email) })) {
            is HttpResult.Ok -> AuthResult.Success(AuthOutcome.RECOVERY_SENT)
            is HttpResult.Error -> AuthResult.Failure(result.reason, result.detail)
        }
    }

    override suspend fun signOut(): AuthResult<Unit> = guarded {
        val saved = runCatching {
            store.read()?.let { json.decodeFromString<StoredAuthSession>(it) }
        }.getOrNull()
        try {
            store.clear()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw AuthStorageException(e)
        }
        if (saved != null) {
            try {
                request("logout?scope=local", token = saved.accessToken)
            } catch (_: IOException) {
                Unit
            }
        }
        AuthResult.Success(Unit)
    }

    private fun saveSession(body: JsonObject): StoredAuthSession {
        val remote = json.decodeFromString<RemoteSession>(body.toString())
        require(remote.access_token.isNotBlank() && remote.refresh_token.isNotBlank())
        val session = StoredAuthSession(
            remote.access_token,
            remote.refresh_token,
            Math.addExact(nowSeconds(), remote.expires_in.also { require(it > 0) })
        )
        try {
            store.write(json.encodeToString(session))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw AuthStorageException(e)
        }
        return session
    }

    private fun request(
        path: String,
        body: JsonObject = buildJsonObject {},
        token: String? = null,
        get: Boolean = false
    ): HttpResult {
        if (!hasConnection()) {
            return HttpResult.Error(
                AuthError.NETWORK,
                GameError.Remote(RemoteFailure.OFFLINE)
            )
        }
        if (publicKey.isBlank()) return HttpResult.Error(AuthError.CONFIGURATION)
        val url = checkNotNull(base.resolve("auth/v1/$path"))
        val request = Request.Builder().url(url).header("apikey", publicKey).apply {
            token?.let { header("Authorization", "Bearer $it") }
            if (get) {
                get()
            } else {
                post(
                    body.toString().toRequestBody("application/json".toMediaType())
                )
            }
        }.build()
        return client.newCall(request).execute().use { response ->
            val source = response.body?.source()
            if (source?.request(1_048_577L) == true) {
                return@use HttpResult.Error(
                    AuthError.INVALID_RESPONSE,
                    GameError.Remote(RemoteFailure.INVALID_RESPONSE)
                )
            }
            val raw = source?.readUtf8().orEmpty()
            val objectBody = if (response.isSuccessful && raw.isNotBlank()) {
                json.parseToJsonElement(raw).jsonObject
            } else {
                runCatching { json.parseToJsonElement(raw).jsonObject }
                    .getOrDefault(buildJsonObject {})
            }
            if (response.isSuccessful) return@use HttpResult.Ok(objectBody)
            val code = ((objectBody["code"] ?: objectBody["error_code"]) as? JsonPrimitive)
                ?.contentOrNull
            val reason = when {
                code == "email_not_confirmed" -> AuthError.UNCONFIRMED
                code == "invalid_credentials" || (
                    response.code == 400 &&
                        path.startsWith("token?grant_type=password") && code == null
                    ) ->
                    AuthError.CREDENTIALS
                response.code == 429 || code in setOf(
                    "over_email_send_rate_limit", "over_request_rate_limit"
                ) -> AuthError.RATE_LIMIT
                response.code == 401 || (
                    response.code == 400 &&
                        path.contains("refresh_token")
                    ) -> AuthError.AUTH_REQUIRED
                response.code == 403 -> AuthError.FORBIDDEN
                response.code == 404 -> AuthError.NOT_FOUND
                else -> AuthError.SERVER
            }
            HttpResult.Error(
                reason,
                if (reason in listOf(
                        AuthError.CREDENTIALS,
                        AuthError.UNCONFIRMED
                    )
                ) {
                    null
                } else {
                    GameError.Remote(httpFailure(response.code), response.code)
                }
            )
        }
    }

    private fun clearSession() {
        try {
            store.clear()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw AuthStorageException(e)
        }
    }

    private fun readSession(): StoredAuthSession? = try {
        store.read()?.let { json.decodeFromString<StoredAuthSession>(it) }?.also {
            require(
                it.accessToken.isNotBlank() && it.refreshToken.isNotBlank() &&
                    it.expiresAt >= 0
            )
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        throw AuthStorageException(e)
    }

    private suspend fun <T> guarded(block: () -> AuthResult<T>): AuthResult<T> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: AuthStorageException) {
                    AuthResult.Failure(AuthError.STORAGE)
                } catch (error: IOException) {
                    currentCoroutineContext().ensureActive()
                    val reason = networkFailure(error, hasConnection())
                    AuthResult.Failure(
                        if (reason == RemoteFailure.TIMEOUT) {
                            AuthError.TIMEOUT
                        } else {
                            AuthError.NETWORK
                        },
                        GameError.Remote(reason)
                    )
                } catch (_: SerializationException) {
                    AuthResult.Failure(
                        AuthError.INVALID_RESPONSE,
                        GameError.Remote(RemoteFailure.INVALID_RESPONSE)
                    )
                } catch (_: IllegalArgumentException) {
                    AuthResult.Failure(
                        AuthError.INVALID_RESPONSE,
                        GameError.Remote(RemoteFailure.INVALID_RESPONSE)
                    )
                } catch (_: Exception) {
                    AuthResult.Failure(AuthError.UNKNOWN, GameError.Remote(RemoteFailure.UNKNOWN))
                }
            }
        }
}

private sealed interface HttpResult {
    data class Ok(val body: JsonObject) : HttpResult
    data class Error(val reason: AuthError, val detail: GameError? = null) : HttpResult
}

@Serializable
private data class StoredAuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long
)

@Serializable
private data class RemoteUser(val id: String, val email: String = "")

@Serializable
private data class RemoteSession(
    val access_token: String,
    val refresh_token: String,
    val expires_in: Long
)

private class AuthStorageException(cause: Exception) : Exception(cause)
