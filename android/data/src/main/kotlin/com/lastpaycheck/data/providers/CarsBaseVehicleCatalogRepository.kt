package com.lastpaycheck.data.providers

import android.content.Context
import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ReferenceState
import com.lastpaycheck.domain.model.VehicleCatalog
import com.lastpaycheck.domain.model.VehicleIdentity
import com.lastpaycheck.domain.repository.VehicleCatalogRepository
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** Uses the documented public test catalog and a verified bundled copy; no private token is needed. */
class CarsBaseVehicleCatalogRepository internal constructor(
    private val cache: ReferenceCache,
    private val bundled: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS).followRedirects(false).build(),
    private val base: String = "https://api.cars-base.ru/"
) : VehicleCatalogRepository {
    constructor(context: Context) : this(
        object : ReferenceCache {
            private val file = File(context.filesDir, "cars-vehicle-identities-v1.json")
            override fun read() = file.takeIf { it.isFile && it.length() <= 100_000 }?.readText()
            override fun write(text: String) {
                val temporary = File(file.parentFile, file.name + ".tmp")
                temporary.writeText(text)
                java.nio.file.Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE
                )
            }
        },
        context.assets.open("providers/selected-cars.json").bufferedReader().use { it.readText() }
    )

    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val gameplay = DemoVehicleCatalogRepository()
    private val selections get() = json.parseToJsonElement(bundled).jsonObject["models"]!!.jsonArray

    override suspend fun get(): DomainResult<VehicleCatalog> = withContext(Dispatchers.IO) {
        lock.withLock { snapshot() }
    }

    override suspend fun refresh(): DomainResult<VehicleCatalog> = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val models = fetch("models?token=test&pageSize=1000&sort_by=id")
                val marks = fetch("marks?token=test&pageSize=1000&sort_by=id")
                require(
                    models["meta"]!!.jsonObject["demoMode"]!!.jsonPrimitive.booleanOrNull == true
                )
                val selected = selections.map { source ->
                    val pinned = source.jsonObject
                    val modelId = pinned["model"]!!.jsonObject.text("id")
                    val configId = pinned["configuration"]!!.jsonObject.text("id")
                    require(modelId.matches(Regex("[A-Z0-9_]+")))
                    val model = models["data"]!!.jsonArray.single {
                        it.jsonObject.text("id") == modelId
                    }
                    val mark = marks["data"]!!.jsonArray.single {
                        it.jsonObject.text("id") == model.jsonObject.text("mark_id")
                    }
                    val configs =
                        fetch(
                            "configurations?token=test&model_id=$modelId&pageSize=1000&sort_by=id"
                        )
                    val config = configs["data"]!!.jsonArray.single {
                        it.jsonObject.text("id") == configId
                    }
                    JsonObject(
                        mapOf(
                            "gameId" to pinned.getValue("gameId"),
                            "model" to model,
                            "mark" to mark,
                            "configuration" to config
                        )
                    )
                }
                val payload = JsonObject(
                    mapOf(
                        "schema" to JsonPrimitive(1),
                        "demoMode" to JsonPrimitive(true),
                        "models" to JsonArray(selected)
                    )
                ).toString()
                identities(payload)
                cache.write(payload)
                snapshot(ReferenceState.DEMO)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                snapshot(failed = true)
            } catch (_: RuntimeException) {
                snapshot(failed = true)
            }
        }
    }

    private suspend fun snapshot(
        source: ReferenceState? = null,
        failed: Boolean = false
    ): DomainResult<VehicleCatalog> {
        val saved = try {
            cache.read()?.let(::identities)
        } catch (_: Exception) {
            null
        }
        val catalog = (gameplay.get() as DomainResult.Success).value
        return DomainResult.Success(
            catalog.copy(
                identities = saved ?: identities(bundled),
                identitySource = source ?: if (saved != null) {
                    ReferenceState.CACHED
                } else {
                    ReferenceState.FALLBACK
                },
                identityRefreshFailed = failed
            )
        )
    }

    internal fun identities(text: String): Map<String, VehicleIdentity> {
        require(text.length <= 100_000)
        val root = json.parseToJsonElement(text).jsonObject
        require(root["schema"]!!.jsonPrimitive.intOrNull == 1)
        val entries = root["models"]!!.jsonArray
        require(entries.size == selections.size)
        return entries.associate { entry ->
            val row = entry.jsonObject
            val id = row.text("gameId")
            val pinned = selections.single { it.jsonObject.text("gameId") == id }.jsonObject
            val model = row["model"]!!.jsonObject
            val mark = row["mark"]!!.jsonObject
            val config = row["configuration"]!!.jsonObject
            require(model.text("id") == pinned["model"]!!.jsonObject.text("id"))
            require(config.text("id") == pinned["configuration"]!!.jsonObject.text("id"))
            require(config.text("model_id") == model.text("id"))
            require(
                config.text("mark_id") == mark.text("id") &&
                    model.text("mark_id") == mark.text("id")
            )
            require(
                config.text("body_type") == pinned["configuration"]!!.jsonObject.text("body_type")
            )
            id to VehicleIdentity(
                model.text("id"), config.text("id"), mark.text("name"),
                model.text("name"), config.text("body_type"), config.number("doors_count"),
                model.number("year_from"), model.number("year_to")
            ).also { require(it.isValid()) }
        }.also { require(it.size == selections.size) }
    }

    private fun fetch(path: String): JsonObject = client.newCall(
        Request.Builder().url(base + path).get().build()
    ).execute().use { response ->
        if (!response.isSuccessful) throw IOException("CarsBase request failed")
        val body = response.body ?: throw IOException("Missing catalog")
        require(!body.source().request(1_000_001))
        json.parseToJsonElement(body.string()).jsonObject
    }
}

private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content
private fun JsonObject.number(name: String) = getValue(name).jsonPrimitive.intOrNull
    ?: throw IllegalArgumentException("Invalid numeric field")
