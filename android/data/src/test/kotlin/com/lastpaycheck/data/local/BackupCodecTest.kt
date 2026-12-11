package com.lastpaycheck.data.local

import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.domain.model.VehicleUpgrade
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun backupFixture(revision: Long = 1): BackupBundle = runBlocking {
    val catalog = (TrainingGameCatalogRepository().get() as DomainResult.Success).value
    val cars = (DemoVehicleCatalogRepository().get() as DomainResult.Success).value
    val session = GameSession(
        "backup-test",
        catalog.version,
        PlayerState(5000, catalog.initial.needs, catalog.initial.jobId),
        catalog.scenarios.first(),
        catalog.initial.dailyRentMinor,
        revision = revision,
        vehicles = VehicleProgress(
            garage = listOf(
                OwnedVehicle(
                    cars.vehicles.first(),
                    condition = 73,
                    upgrades = mapOf(VehicleUpgrade.ENGINE to 2)
                )
            ),
            everOwnedModelIds = setOf(cars.vehicles.first().id)
        )
    )
    val payload = Json.encodeToString(session.toStored())
    BackupBundle(
        SnapshotRow(0, session.id, revision, 1, payload, backupHash(payload)),
        emptyList(),
        (1..revision).map {
            ReceiptRow(
                session.id,
                "op-$it",
                it,
                1,
                Json.encodeToString<StoredEffect>(StoredEffect.Applied)
            )
        },
        emptyList()
    )
}

class BackupCodecTest {
    @Test fun completeBundlePreservesOwnershipTuningReceiptsAndJournalExactly() {
        val bundle = backupFixture()
        val envelope = BackupCodec.encode("owner-a", bundle)
        assertEquals(JsonPrimitive(1), envelope["version"])
        assertEquals(JsonPrimitive("gzip-base64"), envelope["encoding"])
        val restored = BackupCodec.decode("owner-a", envelope)
        assertEquals(bundle, restored)
        assertEquals(bundle.session(), restored.session())
        assertEquals(73, restored.session().vehicles.garage.single().condition)
        assertEquals(2, restored.session().vehicles.garage.single().level(VehicleUpgrade.ENGINE))
    }

    @Test fun continuationRejectsOlderSnapshotsMissingReceiptsAndDivergentOperations() {
        val old = backupFixture(1)
        val newer = backupFixture(2)
        assertTrue(BackupCodec.isContinuation(old, newer))
        assertFalse(BackupCodec.isContinuation(newer, old))
        assertFalse(BackupCodec.isContinuation(old, newer.copy(receipts = newer.receipts.drop(1))))
        assertFalse(
            BackupCodec.isContinuation(
                old,
                newer.copy(
                    receipts = newer.receipts.map {
                        it.copy(operationId = "other-${it.operationId}")
                    }
                )
            )
        )
    }

    @Test fun androidNamespacePreservesAllUnrelatedLegacyFields() {
        val legacy = JsonObject(
            mapOf(
                "old_progress" to JsonObject(
                    mapOf("level" to JsonPrimitive(7), "balance" to JsonPrimitive(12000))
                )
            )
        )
        val bundle = backupFixture()
        assertEquals(null, BackupCodec.fromDocument("owner-a", legacy))
        val document = BackupCodec.withBackup(legacy, "owner-a", bundle)
        assertEquals(legacy["old_progress"], document["old_progress"])
        assertEquals(bundle, BackupCodec.fromDocument("owner-a", document))
        assertEquals(2, document.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun anotherOwnerCannotRestoreTheCopy() {
        BackupCodec.decode("owner-b", BackupCodec.encode("owner-a", backupFixture()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun corruptedEnvelopeIsRejectedBeforeRestore() {
        val encoded = BackupCodec.encode("owner-a", backupFixture())
        BackupCodec.decode("owner-a", JsonObject(encoded + ("sha256" to JsonPrimitive("wrong"))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun futureVersionIsRejected() {
        val encoded = BackupCodec.encode("owner-a", backupFixture())
        BackupCodec.decode("owner-a", JsonObject(encoded + ("version" to JsonPrimitive(2))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun corruptedRoomSnapshotCannotBeBackedUp() {
        val bundle = backupFixture()
        BackupCodec.encode("owner-a", bundle.copy(snapshot = bundle.snapshot.copy(sha256 = "bad")))
    }
}
