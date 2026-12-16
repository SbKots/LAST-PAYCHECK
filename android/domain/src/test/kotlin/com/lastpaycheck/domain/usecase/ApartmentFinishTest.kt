package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.CustomizationAction
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.StyleCatalog
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApartmentFinishTest {
    @Test fun allFinishesBuyOnceApplyFreelyAndRestoreWithoutMovingFurniture() = runTest {
        val original = sampleSession().let {
            it.copy(
                player = it.player.copy(moneyMinor = 100_000)
            )
        }
        val store = FakeSessions(original)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        var useCase = ExpansionUseCase(coordinator)
        var operation = 0
        suspend fun apply(action: CustomizationAction): DomainResult<*> = useCase(
            OperationKey(original.id, "finish-${++operation}"),
            ExpansionAction.Customize(action)
        )
        val finishes = StyleCatalog.items.filter { it.kind.isFinish }
        assertEquals(11, finishes.size)
        var cost = 0L
        for (finish in finishes) {
            if (finish.priceMinor > 0) {
                assertTrue(apply(CustomizationAction.Equip(finish.id)) is DomainResult.Failure)
                val before = store.persisted!!.customization.finishes
                val key = OperationKey(original.id, "buy-${finish.id}")
                val buy = ExpansionAction.Customize(CustomizationAction.Buy(finish.id))
                assertTrue(useCase(key, buy) is DomainResult.Success)
                assertTrue(useCase(key, buy) is DomainResult.Success)
                assertEquals(before, store.persisted!!.customization.finishes)
                assertTrue(apply(CustomizationAction.Buy(finish.id)) is DomainResult.Failure)
                cost += finish.priceMinor
            }
            repeat(
                2
            ) { assertTrue(apply(CustomizationAction.Equip(finish.id)) is DomainResult.Success) }
            assertEquals(finish.id, store.persisted!!.customization.finishes[finish.kind.name])
            assertEquals(original.customization.layout, store.persisted!!.customization.layout)
            assertEquals(
                original.customization.character,
                store.persisted!!.customization.character
            )
            assertEquals(100_000 - cost, store.persisted!!.player.moneyMinor)
            assertTrue(store.persisted!!.isValid())
        }
        val beforeReload = store.persisted!!
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        useCase = ExpansionUseCase(coordinator)
        assertEquals(beforeReload.customization, store.persisted!!.customization)
        assertTrue(apply(CustomizationAction.Equip("wall_beige")) is DomainResult.Success)
        assertTrue(apply(CustomizationAction.Equip("floor_light_wood")) is DomainResult.Success)
        assertEquals(9, store.transactions.size)
        assertEquals(100_000 - cost, store.persisted!!.player.moneyMinor)
    }
}
