package com.lastpaycheck.data.local

import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.marketPrice
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.domain.usecase.ContinueGameUseCase
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketCheckpointPersistenceTest {
    @Test fun simulationCheckpointsSurviveRoomReopens() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val fixtures = File(context.filesDir, "qa21")
        check(
            fixtures.isDirectory
        ) { "Run LongGameSimulationTest and install its QA checkpoints first" }
        for (profile in listOf("economical", "worker", "cars", "arrears")) {
            val name = "market-checkpoints-qa-${UUID.randomUUID()}"
            try {
                for (day in listOf(7, 14, 21, 30, 60)) {
                    val raw = File(fixtures, "simulation-$profile-$day.json").readText()
                    val expected = Json.decodeFromString<StoredGameSession>(raw).toDomain()
                    check(expected.id == "simulation-$profile" && expected.player.name == "Mira")
                    check(expected.isValid())
                    var db = LocalDatabase.open(context, name)
                    var repository = RoomGameSessionRepository(db)
                    if (day == 7) {
                        repository.replace(null, expected).value()
                    } else {
                        val before = repository.load(CheckpointChoice.LATEST).value()
                        repository.checkpoint(
                            before.identity,
                            expected.copy(revision = before.revision)
                        ).value()
                    }
                    db.close()
                    db = LocalDatabase.open(context, name)
                    repository = RoomGameSessionRepository(db)
                    val coordinator = GameSessionCoordinator(GameEngine(), repository) { 0L }
                    val restored = ContinueGameUseCase(coordinator)().value()
                    assertEquals(expected.player, restored.player)
                    assertEquals(expected.bank, restored.bank)
                    assertEquals(expected.vehicles, restored.vehicles)
                    assertEquals(expected.activeActivity, restored.activeActivity)
                    assertEquals(expected.customization, restored.customization)
                    assertEquals(expected.market, restored.market)
                    assertEquals(expected.wageIndexation, restored.wageIndexation)
                    assertEquals(day / 7L, restored.market!!.weeksApplied)
                    repeat(3) {
                        val loaded = repository.load(CheckpointChoice.LATEST).value()
                        assertEquals(expected.marketPrice(10000), loaded.marketPrice(10000))
                    }
                    assertTrue(restored.isValid())
                    db.close()
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
    }

    private fun <T> DomainResult<T>.value(): T {
        check(this is DomainResult.Success) { toString() }
        return value
    }
}
