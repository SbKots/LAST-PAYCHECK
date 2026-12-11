package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.CustomizationAction
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.StyleKind
import com.lastpaycheck.domain.model.VehicleDefinition
import com.lastpaycheck.domain.model.VehicleProgress
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FactoryCarStyleTest {
    @Test fun factoryPartsRestoreCarsWithoutPaymentOrStatChanges() = runTest {
        val car = OwnedVehicle(VehicleDefinition("city-hatch", 6000, 140, 3.0, 0.7, 40, 6.0, 5), 80)
        val session = sampleSession().copy(vehicles = VehicleProgress(listOf(car), "city-hatch"))
        val store = FakeSessions(session)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        val useCase = ExpansionUseCase(coordinator)
        for (kind in listOf(
            StyleKind.FRONT_BUMPER,
            StyleKind.REAR_BUMPER,
            StyleKind.WHEELS,
            StyleKind.SPOILER
        )) {
            val id = StyleCatalog.factoryPart(kind)
            assertTrue(
                useCase(
                    OperationKey(session.id, "stock-$id"),
                    ExpansionAction.Customize(
                        CustomizationAction.Equip(id, carId = "city-hatch")
                    )
                ) is DomainResult.Success
            )
        }
        assertEquals(session.player, store.persisted!!.player)
        assertEquals(session.vehicles, store.persisted!!.vehicles)
        assertTrue(store.persisted!!.isValid())
        assertTrue(store.transactions.isEmpty())
    }
}
