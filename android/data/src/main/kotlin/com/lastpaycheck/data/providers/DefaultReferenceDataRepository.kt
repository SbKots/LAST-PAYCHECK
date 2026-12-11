package com.lastpaycheck.data.providers

import android.content.Context
import com.lastpaycheck.domain.model.CarReference
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.InflationReference
import com.lastpaycheck.domain.model.OccupationReference
import com.lastpaycheck.domain.model.ReferenceData
import com.lastpaycheck.domain.model.ReferenceProvider
import com.lastpaycheck.domain.model.ReferenceState
import com.lastpaycheck.domain.model.ReferenceStatus
import com.lastpaycheck.domain.repository.ReferenceDataRepository
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

internal interface ReferenceCache {
    fun read(): String?
    fun write(text: String)
}

private class FileReferenceCache(private val file: File) : ReferenceCache {
    override fun read(): String? = file.takeIf { it.isFile && it.length() <= 2_000_000 }?.readText()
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
}

class DefaultReferenceDataRepository internal constructor(
    private val cache: ReferenceCache,
    private val bundledWorldBank: String,
    private val bundledCars: String,
    private val token: suspend () -> String?,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(
            15,
            TimeUnit.SECONDS
        ).followRedirects(false).retryOnConnectionFailure(false).build(),
    private val worldBankUrl: String = WORLD_BANK,
    private val carsDemoUrl: String = CARS_DEMO,
    private val proxy: String = PROVIDERS,
    private val publicKey: String? = null,
    private val now: () -> Long = System::currentTimeMillis
) : ReferenceDataRepository {
    constructor(context: Context, token: suspend () -> String?, publicKey: String? = null) : this(
        FileReferenceCache(File(context.filesDir, "provider-reference-v1.json")),
        context.assets.open("providers/worldbank.json").bufferedReader().use { it.readText() },
        context.assets.open("providers/cars-demo.json").bufferedReader().use { it.readText() },
        token,
        publicKey = publicKey
    )

    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable private data class Payloads(
        val worldBank: String? = null,
        val cars: String? = null,
        val onet: String? = null,
        val fetched: Map<String, Long> = emptyMap()
    )
    private data class Fetch(val payload: String?, val failure: String? = null)

    override suspend fun get(): DomainResult<ReferenceData> = withContext(Dispatchers.IO) {
        lock.withLock { DomainResult.Success(snapshot(read(), emptyMap())) }
    }

    override suspend fun refresh(): DomainResult<ReferenceData> = withContext(Dispatchers.IO) {
        lock.withLock {
            val old = read()
            val bearer = token()
            val fetched = coroutineScope {
                val wb = async { fetch(worldBankUrl) { inflation(it) } }
                val cars = async {
                    if (bearer == null) {
                        fetch(carsDemoUrl) { cars(it) }
                    } else {
                        fetch(proxy + "cars/models?page=1&pageSize=3", bearer) { cars(it) }
                    }
                }
                val onet = async {
                    if (bearer == null) {
                        Fetch(null, "AUTH_REQUIRED")
                    } else {
                        fetch(proxy + "onet/occupations", bearer) { occupations(it) }
                    }
                }
                mapOf("wb" to wb.await(), "cars" to cars.await(), "onet" to onet.await())
            }
            val next = Payloads(
                fetched["wb"]?.payload ?: old.worldBank,
                fetched["cars"]?.payload ?: old.cars,
                fetched["onet"]?.payload ?: old.onet,
                old.fetched + fetched.filterValues { it.payload != null }.mapValues { now() }
            )
            val result = snapshot(next, fetched)
            try {
                cache.write(json.encodeToString(Payloads.serializer(), next))
                DomainResult.Success(result)
            } catch (_: IOException) {
                DomainResult.Success(
                    result.copy(
                        statuses = result.statuses.map {
                            it.copy(failure = "CACHE_WRITE_FAILED")
                        }
                    )
                )
            }
        }
    }

    private fun read(): Payloads = try {
        cache.read()?.let { json.decodeFromString<Payloads>(it) } ?: Payloads()
    } catch (_: IOException) {
        Payloads()
    } catch (_: IllegalArgumentException) {
        Payloads()
    }

    private fun snapshot(p: Payloads, fresh: Map<String, Fetch>): ReferenceData {
        val wb = p.worldBank?.let { runCatching { inflation(it) }.getOrNull() }
        val models = p.cars?.let { runCatching { cars(it) }.getOrNull() }
        val jobs = p.onet?.let { runCatching { occupations(it) }.getOrNull() }
        fun state(key: String, valid: Boolean, demo: Boolean = false): ReferenceState = when {
            fresh[key]?.payload != null -> if (demo) ReferenceState.DEMO else ReferenceState.LIVE
            valid -> ReferenceState.CACHED
            fresh[key]?.failure == "AUTH_REQUIRED" -> ReferenceState.AUTH_REQUIRED
            else -> ReferenceState.FALLBACK
        }
        val isDemo = p.cars?.let {
            runCatching {
                root(it)["meta"]?.jsonObject?.get("demoMode")
                    ?.jsonPrimitive?.booleanOrNull == true
            }.getOrDefault(false)
        } ?: true
        return ReferenceData(
            wb ?: inflation(bundledWorldBank),
            models ?: cars(bundledCars),
            jobs.orEmpty(),
            listOf(
                ReferenceStatus(
                    ReferenceProvider.WORLD_BANK,
                    state("wb", wb != null),
                    p.fetched["wb"],
                    fresh["wb"]?.failure
                ),
                ReferenceStatus(
                    ReferenceProvider.CARS_BASE,
                    state("cars", models != null, isDemo),
                    p.fetched["cars"],
                    fresh["cars"]?.failure ?: if (isDemo) "PUBLIC_DEMO" else null
                ),
                ReferenceStatus(
                    ReferenceProvider.ONET,
                    state("onet", jobs != null),
                    p.fetched["onet"],
                    fresh["onet"]?.failure ?: if (jobs == null) "NOT_REFRESHED" else null
                )
            )
        )
    }

    private fun fetch(url: String, bearer: String? = null, validate: (String) -> Any): Fetch = try {
        val request = Request.Builder().url(url).apply {
            if (bearer != null) header("Authorization", "Bearer $bearer")
            if (url.startsWith(proxy) && !publicKey.isNullOrBlank()) header("apikey", publicKey)
        }.build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return Fetch(
                    null,
                    when (response.code) {
                        401, 403 -> "AUTH_REQUIRED"
                        429 -> "RATE_LIMITED"
                        else -> "HTTP_${response.code}"
                    }
                )
            }
            val body = response.body ?: return Fetch(null, "EMPTY_RESPONSE")
            val bytes = body.byteStream().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (output.size() <= 700_000) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            if (bytes.size > 700_000) return Fetch(null, "INVALID_RESPONSE")
            val text = bytes.toString(Charsets.UTF_8)
            validate(text)
            Fetch(text)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: java.net.SocketTimeoutException) {
        Fetch(null, "TIMEOUT")
    } catch (_: IOException) {
        Fetch(null, "NETWORK")
    } catch (_: IllegalArgumentException) {
        Fetch(null, "INVALID_RESPONSE")
    } catch (_: NoSuchElementException) {
        Fetch(null, "INVALID_RESPONSE")
    } catch (_: IllegalStateException) {
        Fetch(null, "INVALID_RESPONSE")
    }

    private fun root(text: String): JsonObject {
        val parsed = json.parseToJsonElement(text).jsonObject
        return if (parsed["provider"] != null) parsed.getValue("data").jsonObject else parsed
    }

    private fun inflation(text: String): InflationReference {
        val initial = json.parseToJsonElement(text)
        val rows = if (initial is JsonArray) initial else initial.jsonObject.getValue("data")
        val array = rows.jsonArray
        require(array.size == 2)
        val points = array[1].jsonArray.mapNotNull { item ->
            val row = item.jsonObject
            require(row.getValue("countryiso3code").jsonPrimitive.content == "RUS")
            require(
                row.getValue("indicator").jsonObject.getValue("id").jsonPrimitive.content ==
                    "FP.CPI.TOTL.ZG"
            )
            val year = row.getValue("date").jsonPrimitive.content.toInt()
            require(year in 2021..2025)
            val value = row["value"]?.jsonPrimitive?.contentOrNull?.toBigDecimalOrNull()
                ?: return@mapNotNull null
            require(value > java.math.BigDecimal("-100") && value.toDouble().isFinite())
            InflationReference("RUS", year, value)
        }
        return points.maxBy { it.year }
    }

    private fun cars(text: String): List<CarReference> {
        val root = root(text)
        val rows = root.getValue("data").jsonArray
        require(rows.size in 1..1000)
        return rows.map {
            val row = it.jsonObject
            CarReference(
                field(row, "id"),
                field(row, "mark_id"),
                field(row, "name"),
                row["year_from"]?.jsonPrimitive?.intOrNull
            )
        }.also { require(it.map { row -> row.id }.distinct().size == it.size) }
    }

    private fun occupations(text: String): List<OccupationReference> {
        val rows = root(text).getValue("career").jsonArray
        require(rows.size in 1..2000)
        return rows.map {
            OccupationReference(
                field(it.jsonObject, "code"),
                field(it.jsonObject, "title")
            )
        }
    }

    private fun field(row: JsonObject, key: String): String = row.getValue(
        key
    ).jsonPrimitive.content
        .also { require(it.isNotBlank() && it.length <= 200) }

    companion object {
        const val WORLD_BANK = "https://api.worldbank.org/v2/country/RUS/indicator/" +
            "FP.CPI.TOTL.ZG?format=json&date=2021:2025&per_page=1000"
        const val CARS_DEMO = "https://api.cars-base.ru/models?" +
            "token=test&page=1&pageSize=3&sort_by=id"
        const val PROVIDERS = "https://mmuytwyhdwttzxuredfm.supabase.co/functions/v1/providers/"
    }
}
