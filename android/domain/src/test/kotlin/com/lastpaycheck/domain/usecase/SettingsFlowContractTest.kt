package com.lastpaycheck.domain.usecase

import app.cash.turbine.test
import com.lastpaycheck.domain.model.ControlMode
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSettings
import com.lastpaycheck.domain.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsFlowContractTest {
    private val initial = GameSettings(ControlMode.TOUCH, 0.0, true, true)

    @Test fun observerDeliversReadFailureAndRecoveryWithoutWritingPreferences() = runTest {
        val source = MutableStateFlow<DomainResult<GameSettings>>(DomainResult.Success(initial))
        val repository = mockk<SettingsRepository>()
        every { repository.observe() } returns source
        ObserveSettingsUseCase(repository)().test {
            assertEquals(DomainResult.Success(initial), awaitItem())
            source.value = DomainResult.Failure(GameError.StorageFailure)
            assertEquals(DomainResult.Failure(GameError.StorageFailure), awaitItem())
            source.value = DomainResult.Success(initial.copy(calibration = 0.25))
            assertEquals(0.25, (awaitItem() as DomainResult.Success).value.calibration, 0.0)
            cancelAndIgnoreRemainingEvents()
        }
        verify(exactly = 1) { repository.observe() }
        coVerify(exactly = 0) { repository.update(any()) }
    }

    @Test fun invalidCalibrationNeverReachesRepository() = runTest {
        val repository = mockk<SettingsRepository>()
        val update = UpdateSettingsUseCase(repository)
        for (calibration in listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.01, 1.01)) {
            assertTrue(update(initial.copy(calibration = calibration)) is DomainResult.Failure)
        }
        assertTrue(update(initial.copy(calibrationRotation = 45)) is DomainResult.Failure)
        coVerify(exactly = 0) { repository.update(any()) }
    }

    @Test fun boundaryValuesAreDelegatedAndStorageFailureIsPreserved() = runTest {
        val repository = mockk<SettingsRepository>()
        val failure = DomainResult.Failure(GameError.StorageFailure)
        coEvery { repository.update(any()) } returns failure
        val update = UpdateSettingsUseCase(repository)
        for (calibration in listOf(-1.0, 0.0, 1.0)) {
            val settings = initial.copy(calibration = calibration, calibrationRotation = 270)
            assertEquals(failure, update(settings))
            coVerify(exactly = 1) { repository.update(settings) }
        }
    }
}
