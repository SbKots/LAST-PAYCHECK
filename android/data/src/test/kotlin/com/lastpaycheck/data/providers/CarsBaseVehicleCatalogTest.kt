package com.lastpaycheck.data.providers

import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ReferenceState
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarsBaseVehicleCatalogTest {
    private val bundled = File("src/main/assets/providers/selected-cars.json").readText()
    private class Cache : ReferenceCache {
        var value: String? = null
        override fun read() = value
        override fun write(text: String) {
            value = text
        }
    }

    @Test fun verifiedOfflineModelsKeepEveryEconomicAndPhysicsValueAndOldId() = runBlocking {
        val catalog = (
            CarsBaseVehicleCatalogRepository(
                Cache(),
                bundled
            ).get() as DomainResult.Success
            ).value
        val old = (DemoVehicleCatalogRepository().get() as DomainResult.Success).value
        assertEquals(old.vehicles, catalog.vehicles)
        assertEquals(old.races, catalog.races)
        assertEquals(
            listOf("Audi A1", "Audi A4", "BMW M4"),
            catalog.vehicles.map {
                catalog.identities.getValue(it.id).displayName
            }
        )
        assertEquals(ReferenceState.FALLBACK, catalog.identitySource)
    }

    @Test fun realApiShapeRefreshesCacheAndSurvivesRestart() = runBlocking {
        MockWebServer().use { server ->
            val entries = Json.parseToJsonElement(bundled).jsonObject["models"]!!.jsonArray
            fun response(items: List<kotlinx.serialization.json.JsonElement>) =
                MockResponse().setBody(
                    JsonObject(
                        mapOf(
                            "data" to JsonArray(items),
                            "meta" to JsonObject(
                                mapOf("demoMode" to JsonPrimitive(true))
                            )
                        )
                    ).toString()
                )
            server.enqueue(response(entries.map { it.jsonObject.getValue("model") }))
            server.enqueue(response(entries.map { it.jsonObject.getValue("mark") }.distinct()))
            entries.forEach {
                server.enqueue(
                    response(listOf(it.jsonObject.getValue("configuration")))
                )
            }
            val cache = Cache()
            val repo =
                CarsBaseVehicleCatalogRepository(cache, bundled, base = server.url("/").toString())
            val live = (repo.refresh() as DomainResult.Success).value
            assertEquals(ReferenceState.DEMO, live.identitySource)
            assertEquals(5, server.requestCount)
            assertTrue(server.takeRequest().path!!.contains("token=test"))
            val reopened = (
                CarsBaseVehicleCatalogRepository(
                    cache,
                    bundled
                ).get() as DomainResult.Success
                ).value
            assertEquals(live.identities, reopened.identities)
            assertEquals(ReferenceState.CACHED, reopened.identitySource)
        }
    }

    @Test fun httpFailureAndCorruptedCacheRetainVerifiedBundledData() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503))
            val cache = Cache().apply { value = "invalid" }
            val repo =
                CarsBaseVehicleCatalogRepository(cache, bundled, base = server.url("/").toString())
            val fallback = (repo.refresh() as DomainResult.Success).value
            assertTrue(fallback.identityRefreshFailed)
            assertEquals(3, fallback.identities.size)
            assertEquals("invalid", cache.value)
        }
    }
}
