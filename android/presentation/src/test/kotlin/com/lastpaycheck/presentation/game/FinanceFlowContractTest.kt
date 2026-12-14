package com.lastpaycheck.presentation.game

import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.domain.repository.GameSessionRepository
import com.lastpaycheck.domain.usecase.GetFinancialOverviewUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceFlowContractTest {
    @Test fun retryCancelsStaleReadAndDoesNotPublishItsLateError() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = mockk<GameSessionRepository>()
        var calls = 0
        coEvery { repository.load(CheckpointChoice.LATEST) } coAnswers {
            calls++
            if (calls == 1) {
                delay(1_000)
                DomainResult.Failure(GameError.StorageFailure)
            } else {
                DomainResult.Failure(GameError.NoSession)
            }
        }
        val model = FinanceViewModel(GetFinancialOverviewUseCase(repository))
        try {
            model.state.test {
                assertEquals(null, awaitItem())
                model.load("qa")
                runCurrent()
                expectNoEvents()
                model.load("qa")
                runCurrent()
                assertEquals(DomainResult.Failure(GameError.NoSession), awaitItem())
                advanceTimeBy(1_001)
                runCurrent()
                expectNoEvents()
            }
            coVerify(exactly = 2) { repository.load(CheckpointChoice.LATEST) }
            coVerify(exactly = 0) { repository.commit(any(), any(), any()) }
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun clearedViewModelCancelsPendingReadWithoutChangingState() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = mockk<GameSessionRepository>()
        var completed = false
        coEvery { repository.load(any()) } coAnswers {
            delay(1_000)
            completed = true
            DomainResult.Failure(GameError.StorageFailure)
        }
        val model = FinanceViewModel(GetFinancialOverviewUseCase(repository))
        try {
            model.state.test {
                assertEquals(null, awaitItem())
                model.load("qa")
                runCurrent()
                model.viewModelScope.cancel()
                advanceTimeBy(1_001)
                runCurrent()
                expectNoEvents()
                assertEquals(false, completed)
            }
            coVerify(exactly = 1) { repository.load(any()) }
            coVerify(exactly = 0) { repository.replace(any(), any()) }
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
