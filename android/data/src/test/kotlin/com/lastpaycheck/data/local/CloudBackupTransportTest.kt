package com.lastpaycheck.data.local

import com.lastpaycheck.data.remote.SupabaseCloudBackupRepository
import com.lastpaycheck.data.remote.SupabaseNetwork
import com.lastpaycheck.data.remote.interceptor.TokenProvider
import com.lastpaycheck.domain.repository.CloudBackupIssue
import com.lastpaycheck.domain.repository.CloudBackupResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudBackupTransportTest {
    private class Store(var value: BackupBundle? = backupFixture()) : BackupStorage {
        var restores = 0
        override suspend fun read() = value
        override suspend fun restore(bundle: BackupBundle, expectedHash: String?) {
            check(value?.let(BackupCodec::hash) == expectedHash)
            value = bundle
            restores++
        }
    }

    private val token = "e30." + java.util.Base64.getUrlEncoder().withoutPadding()
        .encodeToString("{\"sub\":\"owner-a\"}".encodeToByteArray()) + ".test"

    private fun network(server: MockWebServer, connected: Boolean = true) = SupabaseNetwork(
        server.url("/").toString(),
        "public",
        TokenProvider { token },
        { connected }
    )

    private fun row(bundle: BackupBundle, revision: Int = 1) = JsonObject(
        mapOf(
            "user_id" to JsonPrimitive("owner-a"),
            "revision" to JsonPrimitive(revision),
            "updated_at" to JsonPrimitive("2026-12-11T00:00:00Z"),
            "snapshot" to BackupCodec.withBackup(
                JsonObject(emptyMap()), "owner-a", bundle, "2026-12-11T00:00:00Z"
            )
        )
    ).toString()

    @Test fun legacyFieldsSurviveAndroidBackupAndCasReview() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            val legacy = JsonObject(mapOf("existing_field" to JsonPrimitive("retained")))
            fun document(snapshot: JsonObject, revision: Int) = JsonObject(
                mapOf(
                    "user_id" to JsonPrimitive("owner-a"),
                    "revision" to JsonPrimitive(revision),
                    "updated_at" to JsonPrimitive("2026-12-11T00:00:00Z"),
                    "snapshot" to snapshot
                )
            ).toString()
            val repo =
                SupabaseCloudBackupRepository(store, network(server), now = {
                    "2026-12-11T00:00:00Z"
                }) { "owner-a" }
            server.enqueue(MockResponse().setBody("[${document(legacy, 7)}]"))
            val review = (repo.preview() as CloudBackupResult.Success).value
            assertTrue(review.legacyDataPresent && review.canUpload && !review.canRestore)
            assertEquals(7, review.cloudRevision)
            assertEquals(null, review.cloudDay)
            server.enqueue(MockResponse().setBody("[${document(legacy, 7)}]"))
            val updated = BackupCodec.withBackup(
                legacy,
                "owner-a",
                store.value!!,
                "2026-12-11T00:00:00Z"
            )
            server.enqueue(MockResponse().setBody(document(updated, 8)))
            assertEquals(CloudBackupResult.Success(Unit), repo.upload(review))
            server.takeRequest()
            server.takeRequest()
            val request = server.takeRequest().body.readUtf8()
            assertTrue(request.contains("\"expectedRevision\":7"))
            assertTrue(request.contains("\"existing_field\":\"retained\""))
            assertTrue(request.contains(ANDROID_BACKUP_KEY))
            server.enqueue(MockResponse().setBody("[${document(updated, 8)}]"))
            val saved = (repo.preview() as CloudBackupResult.Success).value
            assertTrue(saved.canRestore && saved.legacyDataPresent)
        }
    }

    @Test fun uploadUsesProtectedProfileAndCasThenRestoresAllData() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            val repo =
                SupabaseCloudBackupRepository(store, network(server), now = {
                    "2026-12-11T00:00:00Z"
                }) { "owner-a" }
            server.enqueue(MockResponse().setBody("[]"))
            val review = (repo.preview() as CloudBackupResult.Success).value
            assertTrue(review.canUpload)
            server.enqueue(MockResponse().setBody("[]"))
            server.enqueue(MockResponse().setBody(row(store.value!!)))
            assertEquals(CloudBackupResult.Success(Unit), repo.upload(review))
            server.takeRequest()
            server.takeRequest()
            val request = server.takeRequest()
            assertEquals("/rest/v1/rpc/save_game", request.path)
            assertEquals("Bearer $token", request.getHeader("Authorization"))
            assertEquals("lastpay_api", request.getHeader("Content-Profile"))
            assertTrue(request.body.readUtf8().contains("\"expectedRevision\":0"))
            val cloud = store.value!!
            store.value = null
            server.enqueue(MockResponse().setBody("[${row(cloud)}]"))
            val restoring = (repo.preview() as CloudBackupResult.Success).value
            server.enqueue(MockResponse().setBody("[${row(cloud)}]"))
            assertEquals(CloudBackupResult.Success(Unit), repo.restore(restoring))
            assertEquals(cloud, store.value)
            assertEquals(1, store.restores)
        }
    }

    @Test fun staleServerRevisionCannotOverwriteAndRetainsLocalSave() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            val before = store.value
            val repo =
                SupabaseCloudBackupRepository(store, network(server), now = {
                    "2026-12-11T00:00:00Z"
                }) { "owner-a" }
            server.enqueue(MockResponse().setBody("[]"))
            val review = (repo.preview() as CloudBackupResult.Success).value
            server.enqueue(MockResponse().setBody("[]"))
            server.enqueue(MockResponse().setResponseCode(412))
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.CONFLICT), repo.upload(review))
            assertEquals(before, store.value)
            assertEquals(0, store.restores)
        }
    }

    @Test fun changedLocalSnapshotAndAnotherOwnerInvalidateTheReviewedTicket() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            var owner = "owner-a"
            val repo =
                SupabaseCloudBackupRepository(
                    store,
                    network(server),
                    now = { "2026-12-11T00:00:00Z" }
                ) { owner }
            server.enqueue(MockResponse().setBody("[]"))
            val review = (repo.preview() as CloudBackupResult.Success).value
            store.value = backupFixture(2)
            server.enqueue(MockResponse().setBody("[]"))
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.CONFLICT), repo.upload(review))
            owner = "owner-b"
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.AUTH), repo.upload(review))
            assertEquals(2, server.requestCount)
        }
    }

    @Test fun accountSwitchBetweenReviewAndHttpCannotWriteAnotherUsersSave() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            var activeToken = token
            val transport =
                SupabaseNetwork(
                    server.url("/").toString(),
                    "public",
                    TokenProvider { activeToken },
                    { true }
                )
            val repo = SupabaseCloudBackupRepository(store, transport) { "owner-a" }
            server.enqueue(MockResponse().setBody("[]"))
            val review = (repo.preview() as CloudBackupResult.Success).value
            activeToken = "e30." + java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"owner-b\"}".encodeToByteArray()) + ".test"
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.AUTH), repo.upload(review))
            assertEquals(1, server.requestCount)
            assertEquals(null, server.takeRequest().getHeader("X-Lastpay-Owner"))
            assertEquals(0, store.restores)
        }
    }

    @Test fun accountSwitchAfterReadStillCannotPostUnderTheNewToken() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            var activeToken = token
            var reads = 0
            server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                override fun dispatch(
                    request: okhttp3.mockwebserver.RecordedRequest
                ): MockResponse {
                    if (request.method == "GET") {
                        reads++
                        if (reads == 2) {
                            activeToken = "e30." + java.util.Base64.getUrlEncoder()
                                .withoutPadding().encodeToString(
                                    "{\"sub\":\"owner-b\"}".encodeToByteArray()
                                ) + ".test"
                        }
                    }
                    return MockResponse().setBody("[]")
                }
            }
            val transport =
                SupabaseNetwork(
                    server.url("/").toString(),
                    "public",
                    TokenProvider { activeToken },
                    { true }
                )
            val repo = SupabaseCloudBackupRepository(store, transport) { "owner-a" }
            val review = (repo.preview() as CloudBackupResult.Success).value
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.AUTH), repo.upload(review))
            assertEquals(2, server.requestCount)
            repeat(2) { assertEquals("GET", server.takeRequest().method) }
        }
    }

    @Test fun olderCloudCopyRequiresReviewedRestoreAndDoesNotMergeCash() = runBlocking {
        MockWebServer().use { server ->
            val store = Store(backupFixture(2))
            val cloud = backupFixture(1)
            val repo = SupabaseCloudBackupRepository(store, network(server)) { "owner-a" }
            server.enqueue(MockResponse().setBody("[" + row(cloud) + "]"))
            val review = (repo.preview() as CloudBackupResult.Success).value
            assertTrue(review.canRestore)
            assertEquals(cloud.session().player.moneyMinor, review.cloudGame!!.moneyMinor)
            server.enqueue(MockResponse().setBody("[" + row(cloud) + "]"))
            assertEquals(CloudBackupResult.Success(Unit), repo.restore(review))
            assertEquals(cloud, store.value)
        }
    }

    @Test fun serverFailuresAreDistinctFromOfflineAndRetainTheGame() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            val before = store.value
            val repo = SupabaseCloudBackupRepository(store, network(server)) { "owner-a" }
            server.enqueue(MockResponse().setResponseCode(503))
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.SERVER), repo.preview())
            assertEquals(before, store.value)
        }
    }

    @Test fun lostUploadResponseNeverReportsSuccessOrBlindlyReplaysThePost() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            val repo = SupabaseCloudBackupRepository(store, network(server)) { "owner-a" }
            server.enqueue(MockResponse().setBody("[]"))
            val review = (repo.preview() as CloudBackupResult.Success).value
            server.enqueue(MockResponse().setBody("[]"))
            server.enqueue(
                MockResponse().setSocketPolicy(
                    okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AFTER_REQUEST
                )
            )
            assertTrue(repo.upload(review) is CloudBackupResult.Failure)
            server.enqueue(MockResponse().setBody("[" + row(store.value!!) + "]"))
            assertEquals(1, (repo.preview() as CloudBackupResult.Success).value.cloudRevision)
            server.enqueue(MockResponse().setBody("[" + row(store.value!!) + "]"))
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.CONFLICT), repo.upload(review))
            val requests = List(5) { server.takeRequest() }
            assertEquals(1, requests.count { it.method == "POST" })
            assertEquals(0, store.restores)
        }
    }

    @Test fun anonymousAndOfflineRequestsNeverChangeLocalProgress() = runBlocking {
        MockWebServer().use { server ->
            val store = Store()
            val before = store.value
            val anonymous =
                SupabaseCloudBackupRepository(
                    store,
                    network(server),
                    now = { "2026-12-11T00:00:00Z" }
                ) { null }
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.AUTH), anonymous.preview())
            val offline = SupabaseCloudBackupRepository(store, network(server, false)) { "owner-a" }
            assertEquals(CloudBackupResult.Failure(CloudBackupIssue.NETWORK), offline.preview())
            assertEquals(0, server.requestCount)
            assertEquals(before, store.value)
        }
    }
}
