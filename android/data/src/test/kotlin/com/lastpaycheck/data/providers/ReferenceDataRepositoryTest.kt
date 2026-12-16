package com.lastpaycheck.data.providers

import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ReferenceProvider
import com.lastpaycheck.domain.model.ReferenceState
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceDataRepositoryTest {
    private val wb = File("src/main/assets/providers/worldbank.json").readText()
    private val cars = File("src/main/assets/providers/cars-demo.json").readText()
    private val onet = """{"career":[{"code":"53-7062.00","title":"Warehouse worker"}]}"""
    private class Cache : ReferenceCache {
        var text: String? = null
        var fail = false
        override fun read() = text
        override fun write(text: String) {
            if (fail) throw IOException("qa-cache")
            this.text = text
        }
    }
    private fun repository(server: MockWebServer, cache: Cache, token: String? = null) =
        DefaultReferenceDataRepository(
            cache,
            wb,
            cars,
            { token },
            worldBankUrl = server.url("/wb").toString(),
            carsDemoUrl = server.url("/cars-demo").toString(),
            proxy = server.url("/proxy/").toString(),
            publicKey = "test-publishable"
        )

    @Test fun bundledPublishedCopyIsUsableWithoutNetworkOrAuthentication() = runBlocking {
        MockWebServer().use { server ->
            val result = repository(server, Cache()).get().value()
            assertEquals("8.71986939402666", result.inflation.annualPercent.toPlainString())
            assertEquals(2025, result.inflation.year)
            assertEquals(3, result.cars.size)
            assertTrue(result.occupations.isEmpty())
            assertTrue(result.statuses.none { it.state == ReferenceState.LIVE })
            assertEquals(0, server.requestCount)
        }
    }

    @Test fun publicRefreshUsesNoBearerAndPersistsDemoAndCpiForOfflineReopen() = runBlocking {
        MockWebServer().use { server ->
            val requests = ConcurrentLinkedQueue<RecordedRequest>()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests.add(request)
                    return MockResponse().setBody(if (request.path == "/wb") wb else cars)
                }
            }
            val cache = Cache()
            val result = repository(server, cache).refresh().value()
            assertEquals(ReferenceState.LIVE, result.statuses.first().state)
            assertEquals(ReferenceState.DEMO, result.statuses[1].state)
            assertEquals(ReferenceState.AUTH_REQUIRED, result.statuses[2].state)
            assertEquals(2, requests.size)
            assertTrue(
                requests.all {
                    it.getHeader("Authorization") == null && it.getHeader("apikey") == null
                }
            )
            val reopened = repository(server, cache).get().value()
            assertEquals(result.inflation, reopened.inflation)
            assertEquals(result.cars, reopened.cars)
            assertEquals(ReferenceState.CACHED, reopened.statuses.first().state)
            assertEquals("PUBLIC_DEMO", reopened.statuses[1].failure)
        }
    }

    @Test fun authenticatedGatewayDataCarryHeadersOnlyToGatewayAndAreReallyParsed() = runBlocking {
        MockWebServer().use { server ->
            val requests = ConcurrentLinkedQueue<RecordedRequest>()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests.add(request)
                    return MockResponse().setBody(
                        when {
                            request.path == "/wb" -> wb
                            request.path!!.contains("onet") ->
                                """{"provider":"ONET","data":$onet}"""
                            else -> """{"provider":"CARS_BASE","data":$cars}"""
                        }
                    )
                }
            }
            val cache = Cache()
            val result = repository(server, cache, "test-user-token").refresh().value()
            assertEquals("53-7062.00", result.occupations.single().code)
            assertEquals(ReferenceState.LIVE, result.statuses.last().state)
            requests.forEach {
                assertEquals(
                    if (it.path == "/wb") null else "Bearer test-user-token",
                    it.getHeader("Authorization")
                )
                assertEquals(
                    if (it.path == "/wb") null else "test-publishable",
                    it.getHeader("apikey")
                )
            }
            assertFalse(cache.text!!.contains("test-user-token"))
        }
    }

    @Test fun failedRefreshRetainsValidatedCache() = runBlocking {
        MockWebServer().use { server ->
            var valid = true
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when {
                    !valid -> MockResponse().setResponseCode(503)
                    request.path == "/wb" -> MockResponse().setBody(wb)
                    request.path!!.contains("onet") -> MockResponse().setBody(
                        """{"provider":"ONET","data":$onet}"""
                    )
                    else -> MockResponse().setBody(cars)
                }
            }
            val cache = Cache()
            val repo = repository(server, cache, "test-user-token")
            val before = repo.refresh().value()
            valid = false
            val failed = repo.refresh().value()
            assertEquals(before.inflation, failed.inflation)
            assertEquals(before.cars, failed.cars)
            assertEquals(before.occupations, failed.occupations)
            assertTrue(
                failed.statuses.all {
                    it.state == ReferenceState.CACHED && it.failure == "HTTP_503"
                }
            )
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = MockResponse().setBody(
                    if (request.path == "/wb") {
                        wb.replace("FP.CPI.TOTL.ZG", "wrong-indicator")
                    } else {
                        "{}"
                    }
                )
            }
            val invalid = repo.refresh().value()
            assertEquals(before.inflation, invalid.inflation)
            assertTrue(invalid.statuses.all { it.failure == "INVALID_RESPONSE" })
        }
    }

    @Test fun brokenCacheAndWriteFailureKeepOfflineGameAvailable() = runBlocking {
        MockWebServer().use { server ->
            val cache = Cache().apply {
                text = "broken-json"
                fail = true
            }
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = MockResponse().setBody(
                    if (request.path == "/wb") wb else cars
                )
            }
            val repo = repository(server, cache)
            assertEquals(ReferenceState.FALLBACK, repo.get().value().statuses.first().state)
            val result = repo.refresh().value()
            assertTrue(result.statuses.all { it.failure == "CACHE_WRITE_FAILED" })
            val catalog = TrainingGameCatalogRepository(repo).get().value()
            assertEquals(
                result.inflation.annualPercent,
                catalog.scenarios.first().annualInflationPercent
            )
            assertTrue(catalog.scenarios.first().inflationSource.startsWith("worldbank"))
            assertTrue(catalog.isValid())
        }
    }

    @Test fun oversizedEmptyAndForeignCountryResponsesDoNotBecomeTrustedData() = runBlocking {
        MockWebServer().use { server ->
            for (bad in listOf("", "x".repeat(700_001), wb.replace("RUS", "USA"))) {
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest) = MockResponse().setBody(bad)
                }
                val result = repository(server, Cache()).refresh().value()
                assertTrue(
                    result.statuses.filter { it.provider != ReferenceProvider.ONET }
                        .all { it.failure == "INVALID_RESPONSE" }
                )
                assertEquals("RUS", result.inflation.country)
                assertEquals(ReferenceState.FALLBACK, result.statuses.first().state)
            }
        }
    }

    private fun <T> DomainResult<T>.value(): T = (this as DomainResult.Success).value
}
