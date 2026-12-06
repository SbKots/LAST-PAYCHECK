package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.CustomizationAction
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.VehicleDefinition
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.domain.model.VehicleUpgrade
import com.lastpaycheck.domain.model.courseExperienceRate
import com.lastpaycheck.domain.model.sleepBonusPercent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomizationUseCaseTest {
    @Test fun cosmeticLicensePersistsPerCarWithoutChangingPerformance() = runTest {
        val car = OwnedVehicle(
            VehicleDefinition("city-hatch", 6_000, 140, 3.0, 0.7, 40, 6.0, 5),
            80,
            mapOf(VehicleUpgrade.ENGINE to 1)
        )
        val original = sampleSession().let {
            it.copy(
                player = it.player.copy(moneyMinor = 100_000),
                vehicles = VehicleProgress(listOf(car), car.definition.id)
            )
        }
        val store = FakeSessions(original)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        var useCase = ExpansionUseCase(coordinator)
        val key = OperationKey("game", "paint")
        val buy = ExpansionAction.Customize(CustomizationAction.Buy("paint_gold"))
        assertTrue(useCase(key, buy) is DomainResult.Success)
        assertTrue(useCase(key, buy) is DomainResult.Success)
        assertEquals(96_000L, store.persisted!!.player.moneyMinor)
        assertTrue(
            useCase(
                OperationKey("game", "bad-car"),
                ExpansionAction.Customize(
                    CustomizationAction.Equip("paint_gold", carId = "missing")
                )
            ) is DomainResult.Failure
        )
        assertTrue(
            useCase(
                OperationKey("game", "equip"),
                ExpansionAction.Customize(
                    CustomizationAction.Equip("paint_gold", carId = "city-hatch")
                )
            ) is DomainResult.Success
        )
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        useCase = ExpansionUseCase(coordinator)
        assertEquals("paint_gold", store.persisted!!.customization.cars["city-hatch"]?.get("PAINT"))
        assertEquals(original.vehicles, store.persisted!!.vehicles)
        assertEquals(1, store.transactions.size)
        assertTrue(useCase(OperationKey("game", "buy-again"), buy) is DomainResult.Failure)
    }

    @Test fun purchasesPlacementReplacementAndReceiptReplaySurviveReload() = runTest {
        val original = sampleSession().let {
            it.copy(
                player = it.player.copy(moneyMinor = 100_000)
            )
        }
        val store = FakeSessions(original)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        var useCase = ExpansionUseCase(coordinator)
        val key = OperationKey("game", "bed")
        val buy = ExpansionAction.Customize(CustomizationAction.Buy("bed_comfort"))
        assertTrue(useCase(key, buy) is DomainResult.Success)
        assertTrue(useCase(key, buy) is DomainResult.Success)
        assertEquals(94_000L, store.persisted!!.player.moneyMinor)
        assertEquals(1, store.transactions.size)
        assertTrue(useCase(OperationKey("game", "duplicate"), buy) is DomainResult.Failure)
        assertTrue(
            useCase(
                OperationKey("game", "bad-position"),
                ExpansionAction.Customize(
                    CustomizationAction.Equip("bed_comfort", 5)
                )
            ) is DomainResult.Failure
        )
        assertTrue(
            useCase(
                OperationKey("game", "place"),
                ExpansionAction.Customize(
                    CustomizationAction.Equip("bed_comfort", 0)
                )
            ) is DomainResult.Success
        )
        assertEquals("bed_comfort", store.persisted!!.customization.layout[0])
        assertEquals(10, store.persisted!!.sleepBonusPercent())
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        useCase = ExpansionUseCase(coordinator)
        assertTrue(
            useCase(
                OperationKey("game", "move"),
                ExpansionAction.Customize(
                    CustomizationAction.Equip("bed_comfort", 2)
                )
            ) is DomainResult.Success
        )
        assertTrue(0 !in store.persisted!!.customization.layout)
        assertEquals("bed_comfort", store.persisted!!.customization.layout[2])
        assertTrue("bed_basic" in store.persisted!!.customization.owned)
    }

    @Test fun unownedLockedUnaffordableAndFailedWritesLeaveCanonicalStyleUnchanged() = runTest {
        val initial = sampleSession()
        val store = FakeSessions(initial)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        val useCase = ExpansionUseCase(coordinator)
        val bad = listOf(
            CustomizationAction.Equip("hair_curls"),
            CustomizationAction.Buy("shirt_work"),
            CustomizationAction.Buy("television"),
            CustomizationAction.Buy("unknown")
        )
        bad.forEachIndexed { index, action ->
            assertTrue(
                useCase(
                    OperationKey("game", "bad-$index"),
                    ExpansionAction.Customize(action)
                ) is DomainResult.Failure
            )
            assertEquals(initial, store.persisted)
        }
        store.writeError = GameError.StorageFailure
        assertTrue(
            useCase(
                OperationKey("game", "free-fail"),
                ExpansionAction.Customize(
                    CustomizationAction.Buy("hair_long")
                )
            ) is DomainResult.Failure
        )
        assertEquals(initial, store.persisted)
    }

    @Test fun freeAppearanceIsPersistentAndFivePaidFurnitureItemsUnlockOneBoundedBonus() = runTest {
        val initial = sampleSession().let { it.copy(player = it.player.copy(moneyMinor = 100_000)) }
        val store = FakeSessions(initial)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        val useCase = ExpansionUseCase(coordinator)
        val ids = listOf("hair_long", "plant", "lamp", "poster", "rug", "desk_study")
        ids.forEach { id ->
            assertTrue(
                useCase(
                    OperationKey("game", "buy-$id"),
                    ExpansionAction.Customize(
                        CustomizationAction.Buy(id)
                    )
                ) is DomainResult.Success
            )
        }
        assertTrue(
            useCase(
                OperationKey("game", "hair"),
                ExpansionAction.Customize(
                    CustomizationAction.Equip("hair_long")
                )
            ) is DomainResult.Success
        )
        assertTrue(
            useCase(
                OperationKey("game", "desk"),
                ExpansionAction.Customize(
                    CustomizationAction.Equip("desk_study", 1)
                )
            ) is DomainResult.Success
        )
        val session = store.persisted!!
        assertEquals("hair_long", session.customization.character["HAIR"])
        assertEquals(5L, session.expansion.count("furniture"))
        assertTrue("cozy" in session.expansion.achievements)
        assertEquals(5, session.sleepBonusPercent())
        assertEquals(110L, session.courseExperienceRate())
        assertTrue(session.customization.isValid())
        assertEquals(StyleCatalog.items.size, StyleCatalog.items.map { it.id }.toSet().size)
    }
}
