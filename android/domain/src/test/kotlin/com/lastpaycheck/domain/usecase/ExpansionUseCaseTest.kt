package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.ExpansionProgress
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.TransactionCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpansionUseCaseTest {
    @Test fun partialShiftsCannotFarmVeteranOrPerfectQuest() {
        val before = sampleSession().copy(activeActivity = sampleShift(correct = 1))
        val transition = (
            GameEngine().handle(
                before,
                OperationKey("game", "partial"),
                GameCommand.FinishShift
            ) as DomainResult.Success
            ).value
        assertEquals(0L, transition.session.expansion.count("shifts"))
        assertEquals(0L, transition.session.expansion.count("perfect"))
        assertTrue(transition.session.expansion.count("income") > 0)
    }

    @Test fun questPaysOnceAcrossReceiptReplayAndReload() = runTest {
        val original = sampleSession().copy(
            expansion = ExpansionProgress(metrics = mapOf("boxes" to 10))
        )
        val store = FakeSessions(original)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        var useCase = ExpansionUseCase(coordinator)
        val key = OperationKey(original.id, "claim")
        assertTrue(useCase(key, ExpansionAction.ClaimQuest("boxes")) is DomainResult.Success)
        val paid = store.persisted!!
        assertEquals(original.player.moneyMinor + 1_000, paid.player.moneyMinor)
        assertEquals(1, store.transactions.size)
        assertEquals(TransactionCategory.REWARD, store.transactions.single().category)
        assertTrue(useCase(key, ExpansionAction.ClaimQuest("boxes")) is DomainResult.Success)
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        useCase = ExpansionUseCase(coordinator)
        assertTrue(
            useCase(
                OperationKey(original.id, "again"),
                ExpansionAction.ClaimQuest("boxes")
            ) is DomainResult.Failure
        )
        assertEquals(paid, store.persisted)
    }

    @Test fun incompleteAndUnknownQuestNeverPay() = runTest {
        val store = FakeSessions(sampleSession())
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        val useCase = ExpansionUseCase(coordinator)
        for (id in listOf("boxes", "unknown")) {
            assertTrue(
                useCase(
                    OperationKey("game", id),
                    ExpansionAction.ClaimQuest(id)
                ) is DomainResult.Failure
            )
        }
        assertTrue(store.transactions.isEmpty())
    }

    @Test fun parcelSurvivesRestartRejectsClockRollbackAndDoesNotAdvanceOnFailedWrite() = runTest {
        val initial = sampleSession()
        val store = FakeSessions(initial)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        var useCase = ExpansionUseCase(coordinator)
        store.writeError = GameError.StorageFailure
        assertTrue(
            useCase(
                OperationKey("game", "fail"),
                ExpansionAction.OpenGift(20)
            ) is DomainResult.Failure
        )
        assertEquals(initial, store.persisted)
        store.writeError = null
        SaveProgressUseCase(coordinator)()
        assertTrue(
            useCase(
                OperationKey("game", "open"),
                ExpansionAction.OpenGift(20)
            ) is DomainResult.Success
        )
        val paid = store.persisted!!
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        useCase = ExpansionUseCase(coordinator)
        for (day in listOf(-1L, 19L, 20L)) {
            assertTrue(
                useCase(
                    OperationKey("game", "day-$day"),
                    ExpansionAction.OpenGift(day)
                ) is DomainResult.Failure
            )
            assertEquals(paid, store.persisted)
        }
        assertTrue(
            useCase(
                OperationKey("game", "tomorrow"),
                ExpansionAction.OpenGift(21)
            ) is DomainResult.Success
        )
    }

    @Test fun veteranBonusAffectsWagesAndOnlyRealPlacementProgressesQuests() {
        val engine = GameEngine()
        val before = sampleSession().copy(
            activeActivity = sampleShift(correct = 10, workedHours = 10)
        )
        val veteran = before.copy(
            expansion = ExpansionProgress(achievements = mapOf("veteran" to 0))
        )
        val base = (
            engine.handle(
                before,
                OperationKey("game", "base"),
                GameCommand.FinishShift
            ) as DomainResult.Success
            ).value
        val boosted = (
            engine.handle(
                veteran,
                OperationKey("game", "boost"),
                GameCommand.FinishShift
            ) as DomainResult.Success
            ).value
        assertEquals(
            base.session.lastShiftResult!!.wageMinor * 11 / 10,
            boosted.session.lastShiftResult!!.wageMinor
        )
        assertEquals(1L, boosted.session.expansion.count("shifts"))
        assertEquals(0L, boosted.session.expansion.count("boxes"))
        val active = before.activeActivity as com.lastpaycheck.domain.model.WorkShift
        val placed = (
            engine.handle(
                sampleSession().copy(activeActivity = sampleShift()),
                OperationKey("game", "box"),
                GameCommand.PlaceBox(active.selectedBox.id, active.selectedBox.category)
            ) as DomainResult.Success
            ).value
        assertEquals(1L, placed.session.expansion.count("boxes"))
    }
}
