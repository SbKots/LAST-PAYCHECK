package com.lastpaycheck.data.local

import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.RaceDefinition
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.VehicleCatalog
import com.lastpaycheck.domain.model.VehicleDefinition
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.domain.repository.VehicleCatalogRepository
import com.lastpaycheck.domain.usecase.BuyVehicleUseCase
import com.lastpaycheck.domain.usecase.ContinueGameUseCase
import com.lastpaycheck.domain.usecase.GetGameStatisticsUseCase
import com.lastpaycheck.domain.usecase.GetVehicleCatalogUseCase
import com.lastpaycheck.domain.usecase.SellVehicleUseCase
import com.lastpaycheck.domain.usecase.StartNewGameUseCase
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleSalePersistenceTest {
    @Test fun failedReceiptRollsBackSaleAndReopenReplaysItOnlyOnce() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "sale-atomic-qa-${UUID.randomUUID()}"
        var db = LocalDatabase.open(context, name)
        try {
            var repository = RoomGameSessionRepository(db)
            var coordinator = GameSessionCoordinator(GameEngine(), repository) { 0L }
            val gameCatalog = TrainingGameCatalogRepository()
            val initial = StartNewGameUseCase(gameCatalog, coordinator)(
                "sale-qa",
                "training-rus",
                gameCatalog.getVersion()
            ).value()
            val vehicles = GetVehicleCatalogUseCase(object : VehicleCatalogRepository {
                override suspend fun get() = DomainResult.Success(
                    VehicleCatalog(
                        "storage-fixture",
                        listOf(
                            VehicleDefinition("fixture-car", 1000, 100, 3.0, 0.7, 40, 6.0, 5)
                        ),
                        listOf(RaceDefinition("fixture-race", 1000, 60, 0, 500, 30, emptyList()))
                    )
                )
            })
            BuyVehicleUseCase(
                vehicles,
                coordinator
            )(OperationKey(initial.id, "buy"), "fixture-car").value()
            val before = repository.load(CheckpointChoice.LATEST).value()
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER fail_sale BEFORE INSERT ON operation_receipt " +
                    "WHEN NEW.operationId = 'sell' " +
                    "BEGIN SELECT RAISE(ABORT, 'qa-write-failure'); END"
            )
            val key = OperationKey(initial.id, "sell")
            assertEquals(
                DomainResult.Failure(GameError.StorageFailure),
                SellVehicleUseCase(coordinator)(key, "fixture-car", 700)
            )
            val failed = repository.load(CheckpointChoice.LATEST).value()
            assertEquals(before.player, failed.player)
            assertEquals(before.vehicles, failed.vehicles)
            assertTrue(
                repository.readTransactions(failed.identity).value()
                    .none { it.category == TransactionCategory.CAR_SALE }
            )
            assertEquals(null, repository.findReceipt(key).value())
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_sale")
            coordinator = GameSessionCoordinator(GameEngine(), repository) { 0L }
            ContinueGameUseCase(coordinator)().value()
            SellVehicleUseCase(coordinator)(key, "fixture-car", 700).value()
            db.close()
            db = LocalDatabase.open(context, name)
            repository = RoomGameSessionRepository(db)
            coordinator = GameSessionCoordinator(GameEngine(), repository) { 0L }
            val reopened = ContinueGameUseCase(coordinator)().value()
            assertEquals(initial.player.moneyMinor - 300, reopened.player.moneyMinor)
            assertTrue(reopened.vehicles.garage.isEmpty())
            assertEquals(setOf("fixture-car"), reopened.vehicles.collectedModels)
            SellVehicleUseCase(coordinator)(key, "fixture-car", 700).value()
            assertTrue(
                SellVehicleUseCase(coordinator)(
                    OperationKey(initial.id, "duplicate"),
                    "fixture-car",
                    700
                ) is DomainResult.Failure
            )
            val current = repository.load(CheckpointChoice.LATEST).value()
            assertEquals(initial.player.moneyMinor - 300, current.player.moneyMinor)
            assertEquals(
                1,
                repository.readTransactions(current.identity).value()
                    .count { it.category == TransactionCategory.CAR_SALE }
            )
            assertTrue(GetGameStatisticsUseCase(repository)() is DomainResult.Success)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    private fun <T> DomainResult<T>.value(): T {
        check(this is DomainResult.Success) { toString() }
        return value
    }
}
