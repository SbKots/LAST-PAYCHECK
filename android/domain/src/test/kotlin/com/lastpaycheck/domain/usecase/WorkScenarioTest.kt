package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.ShelfItem
import com.lastpaycheck.domain.model.WorkAction
import com.lastpaycheck.domain.model.WorkShift
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkScenarioTest {
    private class Setup(id: String) {
        val job = helperJob.copy(id = id)
        val catalog = sampleCatalog().let {
            it.copy(jobs = listOf(job, pickerJob, seniorJob), initial = it.initial.copy(jobId = id))
        }
        val store = FakeSessions(
            sampleSession(catalog).let {
                it.copy(player = it.player.copy(selectedJobId = id))
            }
        )
        val clock = FakeClock()
        var coordinator = GameSessionCoordinator(GameEngine(), store, clock)
        var index = 0
        val shift get() = coordinator.session.value!!.activeActivity as WorkShift
        fun key() = OperationKey("game", "work23-${index++}")
        suspend fun start() {
            ContinueGameUseCase(coordinator)().value()
            StartShiftUseCase(FakeCatalog(catalog), coordinator)(key(), job.id).value()
        }
        suspend fun act(action: WorkAction) =
            WorkScenarioUseCase(coordinator)(key(), shift.id, action)
        suspend fun tick(millis: Long) {
            clock.now += millis
            UpdateGameTimeUseCase(coordinator)().value()
        }
        suspend fun fill() {
            val order = shift.work.picking!!
            for ((item, quantity) in order.required) {
                repeat(quantity) { act(WorkAction.Pick(order.id, item, 1)).value() }
            }
        }
    }

    @Test fun exactQuantitiesConfirmationAndReplayAreRequiredForCredit() = runTest {
        val s = Setup("warehouse-picker")
        s.start()
        val first = s.shift.work.picking!!
        assertTrue(s.act(WorkAction.Pick(first.id, ShelfItem.TAPE, 0)) is DomainResult.Failure)
        s.act(WorkAction.ConfirmOrder(first.id)).value()
        assertEquals(1, s.shift.errors)
        assertEquals(0, s.shift.work.completedOrders)
        s.fill()
        assertEquals(0, s.shift.correct)
        val next = s.shift.work.picking!!
        val key = s.key()
        val useCase = WorkScenarioUseCase(s.coordinator)
        repeat(2) { useCase(key, s.shift.id, WorkAction.ConfirmOrder(next.id)).value() }
        assertEquals(1, s.shift.correct)
        assertEquals(1, s.shift.work.completedOrders)
        assertTrue(s.act(WorkAction.ConfirmOrder(next.id)) is DomainResult.Failure)
        assertEquals(1, s.shift.correct)
        assertTrue(s.coordinator.session.value!!.isValid())
    }

    @Test fun extraWrongItemsCanBeRemovedAndOrderTimesOutDuringActiveTimeOnly() = runTest {
        val s = Setup("warehouse-picker")
        s.start()
        val first = s.shift.work.picking!!
        val extra = ShelfItem.entries.first { it !in first.required }
        s.act(WorkAction.Pick(first.id, extra, 1)).value()
        s.act(WorkAction.Pick(first.id, extra, -1)).value()
        assertTrue(s.act(WorkAction.Pick(first.id, extra, -1)) is DomainResult.Failure)
        SetPauseUseCase(s.coordinator)(PauseReason.MANUAL, true).value()
        s.tick(30_000)
        assertEquals(first.id, s.shift.work.picking!!.id)
        SetPauseUseCase(s.coordinator)(PauseReason.MANUAL, false).value()
        s.tick(16_000)
        assertEquals(1, s.shift.errors)
        assertTrue(first.id != s.shift.work.picking!!.id)
        assertEquals(0L, s.shift.work.premiumMinor)
    }

    @Test fun basketSaveFailureReloadAndBackgroundDoNotLoseOrDoubleAddItems() = runTest {
        val s = Setup("warehouse-picker")
        s.start()
        val order = s.shift.work.picking!!
        val key = s.key()
        val action = WorkAction.Pick(order.id, order.required.keys.first(), 1)
        WorkScenarioUseCase(s.coordinator)(key, s.shift.id, action).value()
        s.coordinator = GameSessionCoordinator(GameEngine(), s.store, s.clock)
        ContinueGameUseCase(s.coordinator)().value()
        WorkScenarioUseCase(s.coordinator)(key, s.shift.id, action).value()
        assertEquals(1, s.shift.work.picking!!.basket[action.item])
        val before = s.shift
        s.store.writeError = GameError.StorageFailure
        assertEquals(DomainResult.Failure(GameError.StorageFailure), s.act(action))
        assertEquals(before, s.store.persisted!!.activeActivity)
    }

    @Test fun flowsAreIndependentCanPauseOverflowAndPayPriorityWithoutDuplicates() = runTest {
        val s = Setup("warehouse-senior")
        s.start()
        val initial = s.shift.work.flows!!
        assertEquals(listOf(2, 2, 2), initial.lanes.map { it.size })
        s.act(WorkAction.SelectFlow(2)).value()
        val priority = s.shift.selectedBox
        val before = s.shift.work.premiumMinor
        s.tick(300)
        PlaceBoxUseCase(s.coordinator)(s.key(), priority.id, priority.category).value()
        assertEquals(1, s.shift.work.flows!!.lanes[2].size)
        assertEquals(2, s.shift.work.flows!!.lanes[0].size)
        assertEquals(
            before + com.lastpaycheck.domain.model.WorkPay.basePremium(s.job) * 2,
            s.shift.work.premiumMinor
        )
        assertTrue(
            PlaceBoxUseCase(s.coordinator)(s.key(), priority.id, priority.category)
                is DomainResult.Failure
        )
        s.act(WorkAction.PauseFlow(0)).value()
        assertTrue(s.act(WorkAction.PauseFlow(1)) is DomainResult.Failure)
        s.tick(5000)
        assertEquals(2, s.shift.work.flows!!.lanes[0].size)
        s.tick(35_000)
        assertTrue(s.shift.work.overflow > 0)
        assertTrue(s.shift.work.flows!!.lanes.all { it.size <= 4 })
        assertEquals(null, s.shift.work.flows!!.paused)
        assertTrue(s.coordinator.session.value!!.isValid())
    }

    companion object {
        private fun <T> DomainResult<T>.value(): T = (this as DomainResult.Success).value
    }
}
