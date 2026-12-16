package com.lastpaycheck.data.local

import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.TransactionCategory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

@Serializable
internal data class BackupBundle(
    val snapshot: SnapshotRow,
    val transactions: List<TransactionRow>,
    val receipts: List<ReceiptRow>,
    val promos: List<PromoRow>
) {
    fun session(): GameSession {
        require(snapshot.slot == 0 && snapshot.formatVersion == 1)
        require(backupHash(snapshot.payload) == snapshot.sha256)
        val session = Json.decodeFromString<StoredGameSession>(snapshot.payload).toDomain()
        require(
            session.isValid() && session.id == snapshot.sessionId &&
                session.revision == snapshot.revision
        )
        require(receipts.map { it.operationId }.distinct().size == receipts.size)
        require(transactions.map { it.id }.distinct().size == transactions.size)
        require(
            transactions.map { it.revision to it.position }.distinct().size == transactions.size
        )
        require(promos.map { it.campaignId }.distinct().size == promos.size)
        val operationIds = receipts.associateBy { it.operationId }
        require(receipts.map { it.revision }.distinct().size == receipts.size)
        receipts.forEach {
            require(
                it.sessionId == session.id && it.operationId.isNotBlank() &&
                    it.revision in 1..session.revision && it.formatVersion == 1
            )
            Json.decodeFromString<StoredEffect>(it.payload).toDomain()
        }
        transactions.forEach {
            require(
                it.sessionId == session.id && it.id.isNotBlank() &&
                    it.operationId in operationIds &&
                    it.revision == operationIds[it.operationId]?.revision &&
                    it.revision in 1..session.revision &&
                    it.position >= 0 && it.gameMillis in 0..session.clock.gameMillis
            )
            TransactionCategory.valueOf(it.category)
        }
        promos.forEach {
            require(
                it.campaignId.matches(Regex("[A-Za-z0-9_-]{1,80}")) &&
                    it.sessionId.isNotBlank() && it.amountMinor > 0 && it.gameMillis >= 0
            )
        }
        require(session.redeemedPromos.all { id -> promos.any { it.campaignId == id } })
        return session
    }
}

@Serializable
private data class BackupEnvelope(
    val version: Int,
    val owner: String,
    val encoding: String,
    val sha256: String,
    val payload: String,
    val createdAt: String? = null
)

internal const val ANDROID_BACKUP_KEY = "last_paycheck_android"

internal object BackupCodec {
    fun fromDocument(owner: String, document: JsonObject): BackupBundle? {
        val envelope = document[ANDROID_BACKUP_KEY]?.let {
            it as? JsonObject ?: throw IllegalArgumentException("Invalid backup namespace")
        } ?: document.takeIf {
            it.keys.containsAll(setOf("version", "owner", "encoding", "sha256", "payload"))
        }
        return envelope?.let { decode(owner, it) }
    }

    fun withBackup(
        document: JsonObject,
        owner: String,
        bundle: BackupBundle,
        createdAt: String? = null
    ): JsonObject {
        fromDocument(owner, document)
        val envelope = encode(owner, bundle)
        val created = creationDate(document) ?: createdAt
        val metadata = created?.let {
            java.time.Instant.parse(it)
            mapOf("createdAt" to kotlinx.serialization.json.JsonPrimitive(it))
        }.orEmpty()
        val result = JsonObject(document + (ANDROID_BACKUP_KEY to JsonObject(envelope + metadata)))
        if (result.toString().encodeToByteArray().size > 250_000) throw BackupTooLarge()
        return result
    }

    fun creationDate(document: JsonObject): String? {
        val envelope = document[ANDROID_BACKUP_KEY] as? JsonObject ?: document
        return (envelope["createdAt"] as? kotlinx.serialization.json.JsonPrimitive)?.content
    }

    fun hash(bundle: BackupBundle) = backupHash(Json.encodeToString(bundle))

    fun encode(owner: String, bundle: BackupBundle): JsonObject {
        bundle.session()
        val bytes = Json.encodeToString(bundle).encodeToByteArray()
        if (bytes.size > 32_000_000) throw BackupTooLarge()
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { it.write(bytes) }
        val envelope = BackupEnvelope(
            version = 1,
            encoding = "gzip-base64",
            owner = owner,
            sha256 = hash(bundle),
            payload = Base64.getEncoder().encodeToString(output.toByteArray())
        )
        val text = Json.encodeToString(envelope)
        if (text.encodeToByteArray().size > 250_000) throw BackupTooLarge()
        return Json.parseToJsonElement(text).jsonObject
    }

    fun decode(owner: String, snapshot: JsonObject): BackupBundle {
        require(snapshot.toString().encodeToByteArray().size <= 262_144)
        val envelope = Json.decodeFromString<BackupEnvelope>(snapshot.toString())
        require(
            envelope.version == 1 && envelope.owner == owner && envelope.encoding == "gzip-base64"
        )
        val zipped = Base64.getDecoder().decode(envelope.payload)
        val output = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(zipped)).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= 32_000_000)
                output.write(buffer, 0, count)
            }
        }
        val bundle = Json.decodeFromString<BackupBundle>(output.toString("UTF-8"))
        require(hash(bundle) == envelope.sha256)
        bundle.session()
        return bundle
    }

    /** A continuation must include every earlier durable operation and financial entry unchanged. */
    fun isContinuation(older: BackupBundle, newer: BackupBundle): Boolean {
        val a = older.session()
        val b = newer.session()
        if (a.id != b.id || a.revision > b.revision ||
            a.clock.gameMillis > b.clock.gameMillis
        ) {
            return false
        }
        val receipts = newer.receipts.associateBy { it.operationId }
        val records = newer.transactions.associateBy { it.id }
        val promos = newer.promos.associateBy { it.campaignId }
        if (!older.receipts.all { receipts[it.operationId] == it } ||
            !older.transactions.all { records[it.id] == it } ||
            !older.promos.all { promos[it.campaignId] == it } ||
            !b.redeemedPromos.containsAll(a.redeemedPromos)
        ) {
            return false
        }
        // Checkpoint-only changes can share operation history; equal revisions cannot change gameplay.
        return a.revision != b.revision || a.copy(clock = b.clock) == b
    }
}

internal class BackupTooLarge : IllegalArgumentException()

internal fun backupHash(text: String) = MessageDigest.getInstance("SHA-256")
    .digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
