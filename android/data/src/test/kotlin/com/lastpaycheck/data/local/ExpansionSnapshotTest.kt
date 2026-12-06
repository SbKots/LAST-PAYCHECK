package com.lastpaycheck.data.local

import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionProgress
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.PlayerState
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ExpansionSnapshotTest {
    @Test fun progressionRoundTripsAndOldSnapshotsDefaultWithoutInventingRewards() = runBlocking {
        val catalog = (TrainingGameCatalogRepository().get() as DomainResult.Success).value
        val session = GameSession(
            "snapshot",
            catalog.version,
            PlayerState(catalog.initial.moneyMinor, catalog.initial.needs, catalog.initial.jobId),
            catalog.scenarios.first(),
            catalog.initial.dailyRentMinor,
            expansion = ExpansionProgress(
                mapOf("boxes" to 10),
                setOf("boxes"),
                mapOf("veteran" to 0),
                20,
                "food"
            )
        )
        val payload = Json.encodeToString(StoredGameSession.serializer(), session.toStored())
        assertEquals(session, Json.decodeFromString<StoredGameSession>(payload).toDomain())
        val old =
            JsonObject(
                (Json.parseToJsonElement(payload) as JsonObject).filterKeys { it != "expansion" }
            )
        val restored = Json.decodeFromString<StoredGameSession>(old.toString()).toDomain()
        assertEquals(ExpansionProgress(), restored.expansion)
        assertEquals(session.player, restored.player)
        assertEquals(session.vehicles, restored.vehicles)
    }
}
