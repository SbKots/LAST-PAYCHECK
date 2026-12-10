package com.lastpaycheck.data.local

import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.model.CustomizationState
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
        val board = com.lastpaycheck.domain.usecase.MatchThreeGame.generate(42)
        val puzzle = session.copy(
            activeActivity = com.lastpaycheck.domain.model.TimedActivity.Puzzle("puzzle", board),
            lastPuzzleResult = com.lastpaycheck.domain.model.PuzzleResult("previous", 600, 10, 4)
        )
        val puzzleJson = Json.encodeToString(StoredGameSession.serializer(), puzzle.toStored())
        assertEquals(puzzle, Json.decodeFromString<StoredGameSession>(puzzleJson).toDomain())
        val old =
            JsonObject(
                (Json.parseToJsonElement(payload) as JsonObject).filterKeys { it != "expansion" }
            )
        val restored = Json.decodeFromString<StoredGameSession>(old.toString()).toDomain()
        val aged = session.copy(player = session.player.copy(age = 65, name = "Alex"))
        val agedJson = Json.encodeToString(StoredGameSession.serializer(), aged.toStored())
        assertEquals(aged, Json.decodeFromString<StoredGameSession>(agedJson).toDomain())
        val original = Json.parseToJsonElement(agedJson) as JsonObject
        val legacyPlayer =
            JsonObject((original.getValue("player") as JsonObject).filterKeys { it != "age" })
        val legacyAge = JsonObject(original + ("player" to legacyPlayer))
        val oldPlayer = Json.decodeFromString<StoredGameSession>(
            legacyAge.toString()
        ).toDomain().player
        assertEquals(25, oldPlayer.age)
        assertEquals(aged.player.copy(age = 25), oldPlayer)
        assertEquals(ExpansionProgress(), restored.expansion)
        assertEquals(session.player, restored.player)
        assertEquals(session.vehicles, restored.vehicles)
        val customized = session.copy(
            customization = CustomizationState().let {
                it.copy(
                    owned = it.owned + setOf("bed_comfort", "hair_long"),
                    layout = mapOf(2 to "bed_comfort"),
                    character = it.character + ("HAIR" to "hair_long")
                )
            }
        )
        val styledJson = Json.encodeToString(StoredGameSession.serializer(), customized.toStored())
        assertEquals(customized, Json.decodeFromString<StoredGameSession>(styledJson).toDomain())
        val legacy = JsonObject(
            (Json.parseToJsonElement(styledJson) as JsonObject).filterKeys {
                it !in setOf("customization", "expansion")
            }
        )
        assertEquals(
            CustomizationState(),
            Json.decodeFromString<StoredGameSession>(legacy.toString()).toDomain().customization
        )
    }
}
