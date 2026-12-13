package com.lastpaycheck.presentation

import androidx.lifecycle.viewModelScope
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.repository.AccountRepository
import com.lastpaycheck.domain.repository.NotificationAccess
import com.lastpaycheck.domain.repository.ReminderRepository
import com.lastpaycheck.domain.usecase.GetAccountUseCase
import com.lastpaycheck.domain.usecase.SignOutUseCase
import com.lastpaycheck.domain.usecase.SubmitAuthFormUseCase
import com.lastpaycheck.presentation.account.AccountViewModel
import com.lastpaycheck.presentation.reminders.ReminderViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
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
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LifecycleCancellationTest {
    @Test fun clearingAccountCancelsReadWithoutPublishingError() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = mockk<AccountRepository>()
        var completed = false
        coEvery { repository.current() } coAnswers {
            delay(1000)
            completed = true
            AuthResult.Success(null)
        }
        val model = AccountViewModel(
            GetAccountUseCase(repository),
            SubmitAuthFormUseCase(repository),
            SignOutUseCase(repository)
        )
        try {
            runCurrent()
            model.viewModelScope.cancel()
            advanceTimeBy(1001)
            runCurrent()
            assertFalse(completed)
            assertFalse(model.state.value.loading)
            assertEquals(null, model.state.value.error)
            coVerify(exactly = 1) { repository.current() }
            coVerify(exactly = 0) { repository.signOut() }
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun clearingReminderCancelsOptInAndReleasesObserver() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = mockk<ReminderRepository>()
        val preferences = MutableStateFlow<DomainResult<Boolean>>(DomainResult.Success(false))
        every { repository.observeEnabled() } returns preferences
        every { repository.access() } returns NotificationAccess(false, false)
        var completed = false
        var prompts = 0
        coEvery { repository.setEnabled(true) } coAnswers {
            delay(1000)
            completed = true
            DomainResult.Success(Unit)
        }
        val model = ReminderViewModel(repository)
        try {
            runCurrent()
            assertEquals(1, preferences.subscriptionCount.value)
            repeat(2) { model.setEnabled(true) { prompts++ } }
            runCurrent()
            model.viewModelScope.cancel()
            advanceTimeBy(1001)
            runCurrent()
            assertEquals(0, preferences.subscriptionCount.value)
            assertFalse(completed)
            assertFalse(model.state.value.busy)
            assertEquals(false, model.state.value.enabled)
            assertEquals(0, prompts)
            coVerify(exactly = 1) { repository.setEnabled(true) }
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
