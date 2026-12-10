package com.lastpaycheck.data.local

import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.PlayerState
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApartmentFinishSnapshotTest {
    @Test fun finishesRoundTripAndLegacySnapshotsKeepFurnitureAndLicenses() = runBlocking {
        val catalog = (TrainingGameCatalogRepository().get() as DomainResult.Success).value
        val style = CustomizationState().let {
            it.copy(
                owned = it.owned + setOf("wall_graphite", "floor_dark_tile", "plant"),
                finishes = mapOf("WALL" to "wall_graphite", "FLOOR" to "floor_dark_tile"),
                layout = it.layout + (4 to "plant")
            )
        }
        val session = GameSession(
            "finish",
            catalog.version,
            PlayerState(catalog.initial.moneyMinor, catalog.initial.needs, catalog.initial.jobId),
            catalog.scenarios.first(),
            catalog.initial.dailyRentMinor,
            customization = style
        )
        val json = Json.encodeToString(StoredGameSession.serializer(), session.toStored())
        assertEquals(session, Json.decodeFromString<StoredGameSession>(json).toDomain())
        val root = Json.parseToJsonElement(json) as JsonObject
        val legacyStyle = JsonObject(
            (root.getValue("customization") as JsonObject)
                .filterKeys { it != "finishes" }
        )
        val legacy = JsonObject(root + ("customization" to legacyStyle))
        val loaded = Json.decodeFromString<StoredGameSession>(legacy.toString()).toDomain()
        assertEquals(CustomizationState().finishes, loaded.customization.finishes)
        assertEquals(style.layout, loaded.customization.layout)
        assertEquals(style.owned, loaded.customization.owned)
        assertTrue(loaded.isValid())
    }
}
