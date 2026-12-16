package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.WorkShift
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Work21Test {
    private class Setup(val id: String = "warehouse-helper") {
        val job = helperJob.copy(id = id, basePayMinor = 8000, bonusCapMinor = 2000)
        val catalog = sampleCatalog().let {
            it.copy(jobs = listOf(job, pickerJob, seniorJob), initial = it.initial.copy(jobId = id))
        }
        val initial = sampleSession(catalog).let {
            it.copy(player = it.player.copy(selectedJobId = id))
        }
        val store = FakeSessions(initial)
        val clock = FakeClock()
        val coordinator = GameSessionCoordinator(GameEngine(), store, clock)
        var index = 0
        val saved get() = checkNotNull(coordinator.session.value)
        val shift get() = saved.activeActivity as WorkShift
        fun key() = OperationKey("game", "work21-${index++}")
        suspend fun open() {
            ContinueGameUseCase(coordinator)()
            val result = StartShiftUseCase(FakeCatalog(catalog), coordinator)(key(), id)
            assertTrue(result.toString(), result is DomainResult.Success)
        }
        suspend fun tick(millis: Long) {
            clock.now += millis
            UpdateGameTimeUseCase(coordinator)()
        }
        suspend fun place(right: Boolean = true) {
            tick(300)
            val box = shift.selectedBox
            val zone = if (right) box.category else BoxCategory.entries.first { it != box.category }
            val result = PlaceBoxUseCase(coordinator)(key(), box.id, zone)
            assertTrue(result.toString(), result is DomainResult.Success)
        }
    }

    @Test fun shiftRunsForNinetySecondsBeyondTwentyFourBoxesAndPaysOnce() = runTest {
        val s = Setup()
        s.open()
        repeat(30) { s.place() }
        assertEquals(30, s.shift.correct)
        assertTrue(s.shift.remainingGameMillis > 0)
        assertEquals(200, s.shift.work.multiplierPercent)
        s.tick(90_000 - s.clock.now)
        assertNull(s.saved.activeActivity)
        assertEquals(1, s.store.transactions.count { it.category == TransactionCategory.WAGE })
        assertTrue(s.saved.lastShiftResult!!.wageMinor > 8000)
        assertTrue(s.saved.lastShiftResult!!.experienceGained >= 25)
        assertEquals(30, s.saved.workRecords.mostCorrect)
        s.tick(1000)
        assertEquals(1, s.store.transactions.count { it.category == TransactionCategory.WAGE })
    }

    @Test fun mistakeOnlyResetsStreakAndDuplicateDispatchCannotPayAgain() = runTest {
        val s = Setup()
        s.open()
        repeat(15) { s.place() }
        assertEquals(200, s.shift.work.multiplierPercent)
        val premium = s.shift.work.premiumMinor
        val oldBox = s.shift.selectedBox
        s.place(false)
        assertEquals(0, s.shift.work.streak)
        assertEquals(premium, s.shift.work.premiumMinor)
        assertEquals(1, s.shift.errors)
        assertTrue(
            PlaceBoxUseCase(s.coordinator)(s.key(), oldBox.id, oldBox.category)
                is DomainResult.Failure
        )
        assertEquals(premium, s.shift.work.premiumMinor)
    }

    @Test fun pauseAndReloadRetainComboAndDoNotCountBackgroundTime() = runTest {
        val s = Setup()
        s.open()
        repeat(5) { s.place() }
        SetPauseUseCase(s.coordinator)(PauseReason.MANUAL, true)
        val paused = s.saved.activeActivity
        s.tick(90_000)
        assertEquals(paused, s.saved.activeActivity)
        val loaded = ContinueGameUseCase(GameSessionCoordinator(GameEngine(), s.store, s.clock))()
        assertEquals(paused, (loaded as DomainResult.Success).value.activeActivity)
        SetPauseUseCase(s.coordinator)(PauseReason.MANUAL, false)
        s.tick(90_000)
        assertNull(s.saved.activeActivity)
    }

    @Test fun pickerBuildsLongerOrdersAndSeniorQueueCanOverflow() = runTest {
        val picker = Setup("warehouse-picker")
        picker.open()
        repeat(3) {
            val order = checkNotNull(picker.shift.work.picking)
            val work = WorkScenarioUseCase(picker.coordinator)
            for ((item, quantity) in order.required) {
                repeat(quantity) {
                    work(
                        picker.key(),
                        picker.shift.id,
                        com.lastpaycheck.domain.model.WorkAction.Pick(order.id, item, 1)
                    )
                }
            }
            work(
                picker.key(),
                picker.shift.id,
                com.lastpaycheck.domain.model.WorkAction.ConfirmOrder(order.id)
            )
        }
        assertEquals(3, picker.shift.work.completedOrders)
        assertEquals(3, picker.shift.work.picking!!.required.size)
        val order = picker.shift.work.picking!!
        WorkScenarioUseCase(picker.coordinator)(
            picker.key(),
            picker.shift.id,
            com.lastpaycheck.domain.model.WorkAction.ConfirmOrder(order.id)
        )
        assertEquals(1, picker.shift.errors)
        val senior = Setup("warehouse-senior")
        senior.open()
        senior.tick(40_000)
        assertEquals(3, senior.shift.work.flows!!.lanes.size)
        assertTrue(senior.shift.work.overflow > 0)
        val count = senior.shift.work.flows!!.lanes.sumOf { it.size }
        senior.place()
        assertTrue(senior.shift.work.flows!!.lanes.sumOf { it.size } < count)
        assertTrue(senior.saved.isValid())
    }

    @Test fun idleShiftDoesNotGenerateFreeWagesOrExperience() = runTest {
        val s = Setup()
        s.open()
        s.tick(90_000)
        assertEquals(0L, s.saved.lastShiftResult!!.wageMinor)
        assertEquals(0, s.saved.lastShiftResult!!.experienceGained)
    }

    @Test fun workContractPaysExperienceAndMoneyExactlyOnce() = runTest {
        val s = Setup()
        s.open()
        repeat(15) { s.place() }
        s.tick(90_000)
        val before = s.saved
        val key = s.key()
        val command = GameCommand.Expansion(ExpansionAction.ClaimQuest("work-streak"))
        repeat(2) {
            assertTrue(
                s.coordinator.submit(key) { DomainResult.Success(command) } is DomainResult.Success
            )
        }
        assertEquals(before.player.experience + 10, s.saved.player.experience)
        assertEquals(before.player.moneyMinor + 500, s.saved.player.moneyMinor)
        assertTrue(
            s.coordinator.submit(s.key()) { DomainResult.Success(command) } is DomainResult.Failure
        )
        assertEquals(before.player.experience + 10, s.saved.player.experience)
    }
}
