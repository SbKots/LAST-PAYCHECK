package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.engine.PricePolicy
import com.lastpaycheck.domain.model.ActivityRequest
import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.FinancialTransaction
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.Inventory
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.ProgressionEconomy
import com.lastpaycheck.domain.model.SessionStatus
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.VehicleDefinition
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.domain.model.VehicleUpgrade
import com.lastpaycheck.domain.model.WorkShift
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionEconomyTest {
    private fun legacy() = sampleCatalog("training-1", inflation = "5").let {
        it.copy(
            initial = it.initial.copy(moneyMinor = 100_000, dailyRentMinor = 10_000),
            products = it.products.map { product -> product.copy(basePriceMinor = 5_000) },
            courses = it.courses.map { course ->
                course.copy(priceMinor = 25_000, durationHours = 2)
            },
            scenarios = it.scenarios.map { scenario -> scenario.copy(id = "training-rus") }
        )
    }

    @Test fun upgradeIsIdempotentAndPreservesAssetsCashDebtAndActivity() {
        val original = sampleSession(legacy())
        val old = original.copy(
            player = original.player.copy(rentDebtMinor = 99),
            inventory = Inventory(mapOf("food" to 2)),
            vehicles = VehicleProgress(
                garage = listOf(
                    OwnedVehicle(
                        VehicleDefinition("legacy-car", 6_000, 140, 3.0, 0.7, 40, 6.0, 5),
                        condition = 70,
                        upgrades = mapOf(VehicleUpgrade.ENGINE to 1)
                    )
                ),
                activeVehicleId = "legacy-car",
                completed = 5,
                wins = 2
            ),
            activeActivity = sampleShift(correct = 3)
        )
        val next = ProgressionEconomy.upgrade(old)
        assertEquals(ProgressionEconomy.VERSION, next.catalogVersion)
        assertEquals(2_000L, next.dailyRentMinor)
        assertEquals(old.player, next.player)
        assertEquals(old.inventory, next.inventory)
        assertEquals(old.vehicles, next.vehicles)
        assertEquals(old.activeActivity, next.activeActivity)
        assertEquals(next, ProgressionEconomy.upgrade(next))
        val published = old.copy(scenario = old.scenario.copy(source = CatalogSource.PUBLISHED))
        assertEquals(published, ProgressionEconomy.upgrade(published))
    }

    @Test fun migrationIsPersistedOnceAndFailureDoesNotReplaceTheSave() = runTest {
        val old = sampleSession(legacy())
        val store = FakeSessions(old)
        val journal = listOf(
            FinancialTransaction(
                "old-wage",
                "old-operation",
                old.id,
                0,
                TransactionCategory.WAGE,
                100
            )
        )
        store.seedTransactions(journal)
        store.writeError = GameError.StorageFailure
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        assertEquals(
            DomainResult.Failure(GameError.StorageFailure),
            ContinueGameUseCase(coordinator)()
        )
        assertEquals(old, store.persisted)
        store.writeError = null
        assertTrue(ContinueGameUseCase(coordinator)() is DomainResult.Success)
        assertEquals(
            com.lastpaycheck.domain.model.WorkBankEconomy.VERSION,
            store.persisted!!.catalogVersion
        )
        val writes = store.writes
        ContinueGameUseCase(coordinator)()
        assertEquals(writes, store.writes)
        assertEquals(journal, store.transactions)
    }

    @Test fun simulateFiveMinutesThroughSixHoursWithRealNeedsAndLedger() {
        val catalog = ProgressionEconomy.catalog(legacy())
        val engine = GameEngine()
        var session = sampleSession(catalog).copy(
            player = sampleSession(catalog).player.copy(moneyMinor = catalog.initial.moneyMinor)
        )
        var ledgerTotal = 0L
        var sequence = 0
        var wages = 0L
        var costs = 0L
        var firstCarAt = 0
        fun apply(result: DomainResult<GameTransition>) {
            assertTrue("$result", result is DomainResult.Success)
            val transition = (result as DomainResult.Success).value
            transition.transactions.forEach {
                ledgerTotal += it.amountMinor
                if (it.amountMinor > 0) wages += it.amountMinor else costs -= it.amountMinor
            }
            session = transition.session
        }
        fun command(command: GameCommand) = apply(
            engine.handle(session, OperationKey(session.id, "sim-${sequence++}"), command)
        )
        val horizons = setOf(300, 900, 1800, 3600, 10_800, 21_600)
        for (second in 1..21_600) {
            if (session.activeActivity == null) {
                val needs = session.player.needs
                when {
                    needs.satiety < 65 -> {
                        val product = catalog.products.first()
                        val price = PricePolicy().price(
                            product.basePriceMinor,
                            session.scenario,
                            session.clock.day - 1
                        )
                        command(GameCommand.Buy(catalog, product.id, 1, price))
                        command(
                            GameCommand.StartActivity(catalog, ActivityRequest.Food(product.id))
                        )
                    }
                    needs.energy < 65 -> command(
                        GameCommand.StartActivity(catalog, ActivityRequest.Sleep)
                    )
                    needs.mood < 45 -> command(
                        GameCommand.StartActivity(catalog, ActivityRequest.Rest)
                    )
                    session.player.level < 2 && session.player.moneyMinor >= 4_000 -> command(
                        GameCommand.StartActivity(
                            catalog,
                            ActivityRequest.Course(catalog.courses.first().id)
                        )
                    )
                    else -> command(
                        GameCommand.StartShift(
                            catalog,
                            catalog.jobs.last { it.requiredLevel <= session.player.level }.id
                        )
                    )
                }
            }
            val shift = session.activeActivity as? WorkShift
            if (shift != null && session.clock.gameMillis >= shift.boxReadyAtGameMillis) {
                command(GameCommand.PlaceBox(shift.selectedBox.id, shift.selectedBox.category))
            }
            apply(engine.advance(session, OperationKey(session.id, "tick-${sequence++}"), 1_000))
            assertEquals(SessionStatus.ACTIVE, session.status)
            assertEquals(catalog.initial.moneyMinor + ledgerTotal, session.player.moneyMinor)
            if (firstCarAt == 0 && session.player.moneyMinor >= 150_000) firstCarAt = second
            if (second in horizons) {
                println(
                    "ECONOMY,$second,${session.clock.day},$wages,$costs," +
                        "${session.player.moneyMinor},${session.player.level},$firstCarAt"
                )
                if (second == 300) assertTrue(wages >= 8_000)
            }
        }
        assertTrue("First car must require saving but be reachable", firstCarAt in 600..3600)
    }
}
