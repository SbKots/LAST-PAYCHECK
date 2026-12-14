package com.lastpaycheck.presentation.startup

import androidx.lifecycle.viewModelScope
import app.cash.turbine.test
import com.lastpaycheck.domain.model.CatalogManifest
import com.lastpaycheck.domain.model.CatalogSnapshot
import com.lastpaycheck.domain.model.ControlMode
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSettings
import com.lastpaycheck.domain.repository.CatalogManifestRepository
import com.lastpaycheck.domain.repository.SettingsRepository
import com.lastpaycheck.domain.usecase.GetCatalogManifest
import com.lastpaycheck.domain.usecase.ObserveSettingsUseCase
import com.lastpaycheck.domain.usecase.UpdateSettingsUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StartupFlowContractTest {
    private val catalog = mockk<CatalogManifestRepository>()
    private val settings = mockk<SettingsRepository>()
    private val initial = GameSettings(ControlMode.TOUCH, 0.0, true, true)
    private val preferences =
        MutableStateFlow<DomainResult<GameSettings>>(DomainResult.Success(initial))

    @Test fun rapidCatalogRetryIsCoalescedAndPublishesTheLoadedSnapshot() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val snapshot =
            CatalogSnapshot(
                CatalogManifest("demo-1", Instant.EPOCH, "sha", emptyList()),
                false,
                Instant.EPOCH
            )
        coEvery { catalog.loadCatalog() } coAnswers {
            delay(100)
            DomainResult.Success(snapshot)
        }
        val model = model()
        try {
            model.catalog.test {
                assertEquals(null, awaitItem())
                runCurrent()
                assertTrue(model.refreshing.value)
                repeat(5) { model.reloadCatalog() }
                advanceTimeBy(101)
                runCurrent()
                assertEquals(DomainResult.Success(snapshot), awaitItem())
                assertFalse(model.refreshing.value)
            }
            coVerify(exactly = 1) { catalog.loadCatalog() }
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun clearingViewModelUnsubscribesSettingsAndCancelsPendingNetworkRead() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var completed = false
        coEvery { catalog.loadCatalog() } coAnswers {
            delay(1000)
            completed = true
            DomainResult.Failure(GameError.CatalogUnavailable)
        }
        val model = model()
        try {
            runCurrent()
            assertEquals(1, preferences.subscriptionCount.value)
            model.viewModelScope.cancel()
            runCurrent()
            assertEquals(0, preferences.subscriptionCount.value)
            advanceTimeBy(1001)
            runCurrent()
            assertFalse(completed)
            assertEquals(null, model.catalog.value)
            assertFalse(model.refreshing.value)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun failedThemeWriteIsReportedAndDoubleClickDoesNotWriteTwice() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        coEvery { catalog.loadCatalog() } returns DomainResult.Failure(GameError.CatalogUnavailable)
        coEvery { settings.update(any()) } coAnswers {
            delay(100)
            DomainResult.Failure(GameError.StorageFailure)
        }
        val model = model()
        try {
            runCurrent()
            model.settingsError.test {
                assertEquals(null, awaitItem())
                model.setTheme(true)
                model.setTheme(true)
                runCurrent()
                assertTrue(model.saving.value)
                advanceTimeBy(101)
                runCurrent()
                assertEquals(GameError.StorageFailure, awaitItem())
                assertFalse(model.saving.value)
            }
            coVerify(exactly = 1) {
                settings.update(
                    initial.copy(theme = com.lastpaycheck.domain.model.ThemePreference.DARK)
                )
            }
            assertEquals(DomainResult.Success(initial), model.settings.value)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun model(): StartupViewModel {
        every { settings.observe() } returns preferences
        return StartupViewModel(
            GetCatalogManifest(catalog),
            ObserveSettingsUseCase(settings),
            UpdateSettingsUseCase(settings)
        )
    }
}
