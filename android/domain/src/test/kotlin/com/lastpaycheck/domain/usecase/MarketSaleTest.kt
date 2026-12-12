package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.engine.PricePolicy
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.MarketState
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.RaceDefinition
import com.lastpaycheck.domain.model.RaceOutcome
import com.lastpaycheck.domain.model.RaceResult
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.VehicleCatalog
import com.lastpaycheck.domain.model.VehicleDefinition
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.domain.model.VehicleUpgrade
import com.lastpaycheck.domain.model.marketPrice
import com.lastpaycheck.domain.model.saleQuote
import com.lastpaycheck.domain.repository.VehicleCatalogRepository
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketSaleTest {
    private val car = VehicleDefinition("city-hatch", 6000, 140, 3.0, 0.7, 40, 6.0, 5)
    private val catalog = GetVehicleCatalogUseCase(object : VehicleCatalogRepository {
        override suspend fun get() = DomainResult.Success(
            VehicleCatalog(
                "qa",
                listOf(car),
                listOf(
                    RaceDefinition(
                        "race",
                        1000,
                        60,
                        0,
                        500,
                        50,
                        emptyList()
                    )
                )
            )
        )
    })

    @Test fun weeklyPricesAreStablePinnedAndHandlePositiveZeroAndNegativeRates() {
        for (rate in listOf("0", "8.71986939402666", "-10")) {
            val state = MarketState(1, BigDecimal(rate), "worldbank-copy", 2025)
            assertEquals(10000L, state.price(10000))
            assertEquals(state, state.at(7))
            val week = state.at(8)
            assertEquals(1L, week.weeksApplied)
            assertEquals(week, week.at(8).at(10).at(14))
            val actual = week.price(10000)
            if (rate == "0") assertEquals(10000L, actual)
            if (rate.startsWith("-")) assertTrue(actual < 10000)
            if (rate.startsWith("8")) assertTrue(actual > 10000)
            assertEquals(0L, week.price(0))
            assertEquals(week.at(22), week.at(15).at(22))
            assertEquals(week.price(10000), week.at(1).price(10000))
        }
        assertTrue(!MarketState(1, BigDecimal("-100"), "bad", 2025).isValid())
    }

    @Test fun migratingOldFoodQuoteDoesNotIntroduceAnImmediatePriceJump() {
        val old = sampleSession(sampleCatalog(inflation = "5")).let {
            it.copy(clock = it.clock.copy(gameMillis = 13 * 86_400_000L), lastRentDay = 14)
        }
        val pinned = old.copy(market = MarketState.pin(old))
        assertEquals(PricePolicy().price(10000, old.scenario, 13), pinned.marketPrice(10000, true))
        assertEquals(10000L, pinned.marketPrice(10000))
        assertEquals(pinned.market, pinned.market!!.at(20))
        assertTrue(pinned.isValid())
    }

    @Test fun wearAndTechnicalResidualHavePredictableSaleOffers() {
        val session = sampleSession()
        assertEquals(4200L, session.saleQuote(OwnedVehicle(car)).payoutMinor)
        assertEquals(3150L, session.saleQuote(OwnedVehicle(car, 50)).payoutMinor)
        assertEquals(2100L, session.saleQuote(OwnedVehicle(car, 0)).payoutMinor)
        val tuned = OwnedVehicle(car, upgrades = mapOf(VehicleUpgrade.ENGINE to 2))
        assertEquals(540L, session.saleQuote(tuned).tuningResidualMinor)
        assertEquals(4740L, session.saleQuote(tuned).payoutMinor)
        val inflated = session.copy(
            market = MarketState(1, BigDecimal.TEN, "copy", 2025, weeksApplied = 2)
        )
        assertTrue(inflated.saleQuote(tuned).payoutMinor > session.saleQuote(tuned).payoutMinor)
        assertTrue(
            inflated.saleQuote(tuned).payoutMinor < inflated.marketPrice(car.priceMinor) +
                inflated.marketPrice(1800)
        )
    }

    @Test fun buyingThenSellingCannotProfitAndRetriesCannotAwardAgain() = runTest {
        val initial = sampleSession().let { it.copy(player = it.player.copy(moneyMinor = 10000)) }
        val store = FakeSessions(initial)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)().value()
        BuyVehicleUseCase(catalog, coordinator)(OperationKey(initial.id, "buy"), car.id).value()
        val owned = coordinator.session.value!!.vehicles.garage.single()
        val payout = coordinator.session.value!!.saleQuote(owned).payoutMinor
        val key = OperationKey(initial.id, "sell")
        var sell = SellVehicleUseCase(coordinator)
        repeat(2) { sell(key, car.id, payout).value() }
        assertEquals(8200L, store.persisted!!.player.moneyMinor)
        assertTrue(store.persisted!!.vehicles.garage.isEmpty())
        assertEquals(null, store.persisted!!.vehicles.activeVehicleId)
        assertTrue(sell(OperationKey(initial.id, "again"), car.id, payout) is DomainResult.Failure)
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)().value()
        sell = SellVehicleUseCase(coordinator)
        sell(key, car.id, payout).value()
        assertEquals(1, store.transactions.count { it.category == TransactionCategory.CAR_SALE })
        assertTrue(GetGameStatisticsUseCase(store)() is DomainResult.Success)
        assertTrue(store.persisted!!.isValid())
    }

    @Test fun activeVehicleSalePreservesRaceHistoryAndRemovesOnlyItsStyleMapping() = runTest {
        val owned = OwnedVehicle(car)
        val other = OwnedVehicle(car.copy(id = "other"))
        val initial = sampleSession().let {
            it.copy(
                vehicles = VehicleProgress(
                    listOf(owned, other),
                    car.id,
                    history = listOf(
                        RaceResult("old-race", "race", car.id, RaceOutcome.WON, 1000, 0, 500)
                    ),
                    completed = 1,
                    wins = 1
                ),
                customization = it.customization.copy(cars = mapOf(car.id to emptyMap()))
            )
        }
        val store = FakeSessions(initial)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)().value()
        SellVehicleUseCase(coordinator)(OperationKey(initial.id, "sell"), car.id, 4200).value()
        assertEquals("other", store.persisted!!.vehicles.activeVehicleId)
        assertEquals(initial.vehicles.history, store.persisted!!.vehicles.history)
        assertTrue(store.persisted!!.customization.cars.isEmpty())
        assertEquals(initial.expansion.achievements, store.persisted!!.expansion.achievements)
        assertTrue(store.persisted!!.isValid())
    }

    @Test fun saleWriteFailureDoesNotRemoveVehicleOrCreditCash() = runTest {
        val initial = sampleSession().copy(
            vehicles = VehicleProgress(listOf(OwnedVehicle(car)), car.id)
        )
        val store = FakeSessions(initial)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)().value()
        store.writeError = GameError.StorageFailure
        val key = OperationKey(initial.id, "sell")
        assertEquals(
            DomainResult.Failure(GameError.StorageFailure),
            SellVehicleUseCase(coordinator)(key, car.id, 4200)
        )
        assertEquals(initial.player.moneyMinor, store.persisted!!.player.moneyMinor)
        assertEquals(initial.vehicles, store.persisted!!.vehicles)
        assertTrue(store.transactions.isEmpty())
        store.writeError = null
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)().value()
        SellVehicleUseCase(coordinator)(key, car.id, 4200).value()
        assertTrue(store.persisted!!.vehicles.garage.isEmpty())
    }

    @Test fun saleRejectsPausedBusyStaleQuoteAndActiveRace() = runTest {
        val initial = sampleSession().copy(
            vehicles = VehicleProgress(listOf(OwnedVehicle(car)), car.id)
        )
        val store = FakeSessions(initial)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)().value()
        val sell = SellVehicleUseCase(coordinator)
        val key = OperationKey(initial.id, "sell")
        assertEquals(DomainResult.Failure(GameError.PriceChanged(4200)), sell(key, car.id, 999))
        SetPauseUseCase(coordinator)(PauseReason.MANUAL, true).value()
        assertEquals(DomainResult.Failure(GameError.Paused), sell(key, car.id, 4200))
        SetPauseUseCase(coordinator)(PauseReason.MANUAL, false).value()
        StartRaceUseCase(catalog, coordinator)(OperationKey(initial.id, "race"), "race").value()
        assertEquals(DomainResult.Failure(GameError.Busy), sell(key, car.id, 4200))
        assertEquals(initial.player.moneyMinor, store.persisted!!.player.moneyMinor)
    }

    @Test fun repeatedOwnershipDoesNotFarmCollectionAndStaleSaleCannotSellNewPurchase() = runTest {
        val initial = sampleSession().let { it.copy(player = it.player.copy(moneyMinor = 20000)) }
        val store = FakeSessions(initial)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)().value()
        for (index in 0..2) {
            BuyVehicleUseCase(
                catalog,
                coordinator
            )(OperationKey(initial.id, "buy-$index"), car.id).value()
            val owned = coordinator.session.value!!.vehicles.garage.single()
            assertEquals("buy-$index", owned.purchaseId)
            if (index > 0) {
                assertTrue(
                    SellVehicleUseCase(coordinator)(
                        OperationKey(initial.id, "stale-$index"),
                        car.id,
                        4200,
                        "buy-0"
                    ) is DomainResult.Failure
                )
            }
            SellVehicleUseCase(coordinator)(
                OperationKey(initial.id, "sell-$index"),
                car.id,
                4200,
                owned.purchaseId
            ).value()
        }
        assertEquals(1L, coordinator.session.value!!.expansion.count("cars"))
        assertTrue("collector" !in coordinator.session.value!!.expansion.achievements)
        assertEquals(setOf(car.id), coordinator.session.value!!.vehicles.collectedModels)
    }

    @Test fun changedPurchaseAndUpgradeQuotesCannotSilentlySpendMore() = runTest {
        val initial = sampleSession().let { it.copy(player = it.player.copy(moneyMinor = 10000)) }
        val store = FakeSessions(initial)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)().value()
        assertEquals(
            DomainResult.Failure(GameError.PriceChanged(6000)),
            BuyVehicleUseCase(catalog, coordinator)(
                OperationKey(initial.id, "bad-buy"),
                car.id,
                quotedPriceMinor = 1
            )
        )
        BuyVehicleUseCase(catalog, coordinator)(
            OperationKey(initial.id, "buy"),
            car.id,
            quotedPriceMinor = 6000
        ).value()
        assertEquals(
            DomainResult.Failure(GameError.PriceChanged(600)),
            UpgradeVehicleUseCase(coordinator)(
                OperationKey(initial.id, "upgrade"),
                car.id,
                VehicleUpgrade.ENGINE,
                quotedPriceMinor = 1
            )
        )
        assertEquals(4000L, store.persisted!!.player.moneyMinor)
    }

    private fun <T> DomainResult<T>.value(): T {
        check(this is DomainResult.Success) { toString() }
        return value
    }
}
