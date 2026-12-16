package com.lastpaycheck.presentation.reminders

import androidx.lifecycle.viewModelScope
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.repository.NotificationAccess
import com.lastpaycheck.domain.repository.ReminderRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderViewModelTest {
    private class Fake : ReminderRepository {
        val saved = MutableStateFlow<DomainResult<Boolean>>(DomainResult.Success(false))
        var permission = NotificationAccess(false, false)
        var calls = 0
        var readFailure = false
        var response = CompletableDeferred<DomainResult<Unit>>()
        override fun observeEnabled() = if (readFailure) {
            flowOf(DomainResult.Failure(GameError.StorageFailure))
        } else {
            saved
        }
        override fun access() = permission
        override suspend fun setEnabled(enabled: Boolean): DomainResult<Unit> {
            calls++
            return response.await().also {
                if (it is DomainResult.Success) saved.value = DomainResult.Success(enabled)
            }
        }
        override suspend fun reconcile() = DomainResult.Success(Unit)
        override suspend fun deliver() = DomainResult.Success(Unit)
    }

    @Test fun onlyExplicitOptInRequestsPermissionAndRapidTogglesCannotDuplicateWork() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake()
        val model = ReminderViewModel(fake)
        try {
            runCurrent()
            assertEquals(false, model.state.value.enabled)
            assertEquals(0, fake.calls)
            var requests = 0
            model.setEnabled(true) { requests++ }
            model.setEnabled(true) { requests++ }
            runCurrent()
            assertEquals(1, fake.calls)
            assertEquals(0, requests)
            fake.response.complete(DomainResult.Success(Unit))
            runCurrent()
            assertEquals(true, model.state.value.enabled)
            assertEquals(1, requests)
            fake.response = CompletableDeferred<DomainResult<Unit>>().apply {
                complete(DomainResult.Success(Unit))
            }
            model.setEnabled(false) { requests++ }
            runCurrent()
            assertEquals(false, model.state.value.enabled)
            assertEquals(1, requests)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun grantDenialAndRevocationRefreshWithoutAutomaticallyRequestingAnything() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake().apply { saved.value = DomainResult.Success(true) }
        val model = ReminderViewModel(fake)
        try {
            runCurrent()
            assertFalse(model.state.value.access.deliveryAllowed)
            fake.permission = NotificationAccess(true, true)
            model.refreshAccess()
            assertTrue(model.state.value.access.deliveryAllowed)
            fake.permission = NotificationAccess(false, false)
            model.refreshAccess()
            assertFalse(model.state.value.access.permissionGranted)
            assertEquals(true, model.state.value.enabled)
            assertEquals(0, fake.calls)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun failedOptInKeepsTheChoiceAndRetryPerformsTheSameOperationOnce() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake()
        val model = ReminderViewModel(fake)
        try {
            runCurrent()
            model.setEnabled(true)
            runCurrent()
            fake.response.complete(DomainResult.Failure(GameError.StorageFailure))
            runCurrent()
            assertEquals(false, model.state.value.enabled)
            assertEquals(GameError.StorageFailure, model.state.value.error)
            fake.response = CompletableDeferred<DomainResult<Unit>>().apply {
                complete(DomainResult.Success(Unit))
            }
            model.retry()
            model.retry()
            runCurrent()
            assertEquals(2, fake.calls)
            assertEquals(true, model.state.value.enabled)
            assertFalse(model.state.value.busy)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun latePreferenceEmissionDoesNotHideSchedulerFailure() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake()
        val model = ReminderViewModel(fake)
        try {
            runCurrent()
            model.setEnabled(true)
            fake.response.complete(DomainResult.Failure(GameError.StorageFailure))
            runCurrent()
            fake.saved.value = DomainResult.Success(true)
            runCurrent()
            assertEquals(true, model.state.value.enabled)
            assertEquals(GameError.StorageFailure, model.state.value.error)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun retryReopensAnObservationWhichEndedWithAStorageFailure() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val fake = Fake().apply { readFailure = true }
        val model = ReminderViewModel(fake)
        try {
            runCurrent()
            assertEquals(GameError.StorageFailure, model.state.value.error)
            fake.readFailure = false
            model.retry()
            runCurrent()
            assertEquals(false, model.state.value.enabled)
            assertEquals(null, model.state.value.error)
            fake.saved.value = DomainResult.Success(true)
            runCurrent()
            assertEquals(true, model.state.value.enabled)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
