package com.lastpaycheck.presentation.account

import androidx.lifecycle.viewModelScope
import com.lastpaycheck.domain.model.Account
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.repository.AccountRepository
import com.lastpaycheck.domain.repository.CloudBackupIssue
import com.lastpaycheck.domain.repository.CloudBackupPreview
import com.lastpaycheck.domain.repository.CloudBackupRepository
import com.lastpaycheck.domain.repository.CloudBackupResult
import com.lastpaycheck.domain.usecase.GetAccountUseCase
import com.lastpaycheck.domain.usecase.SignOutUseCase
import com.lastpaycheck.domain.usecase.SubmitAuthFormUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CloudAccountViewModelTest {
    private class Accounts : AccountRepository {
        var account: Account? = Account("owner-a", "a@example.invalid")
        override suspend fun current() = AuthResult.Success(account)
        override suspend fun signIn(email: String, password: String) =
            AuthResult.Success(AuthOutcome.SIGNED_IN)
        override suspend fun signUp(email: String, password: String) =
            AuthResult.Success(AuthOutcome.CONFIRM_EMAIL)
        override suspend fun recover(email: String) = AuthResult.Success(AuthOutcome.RECOVERY_SENT)
        override suspend fun signOut(): AuthResult<Unit> {
            account = null
            return AuthResult.Success(Unit)
        }
    }
    private class Cloud : CloudBackupRepository {
        var requests = 0
        var uploads = 0
        val review =
            CloudBackupPreview("owner-a", 0, null, null, null, null, "local", null, true, false)
        var previewResult: CloudBackupResult<CloudBackupPreview> = CloudBackupResult.Success(review)
        val response = CompletableDeferred<CloudBackupResult<Unit>>()
        override suspend fun preview(): CloudBackupResult<CloudBackupPreview> {
            requests++
            return previewResult
        }
        override suspend fun upload(review: CloudBackupPreview): CloudBackupResult<Unit> {
            uploads++
            return response.await()
        }
        override suspend fun restore(review: CloudBackupPreview) = upload(review)
    }
    private fun model(accounts: Accounts, cloud: Cloud) = AccountViewModel(
        GetAccountUseCase(accounts),
        SubmitAuthFormUseCase(accounts),
        SignOutUseCase(accounts),
        cloud
    )

    @Test fun immediateAccountResponseCannotRaceCloudStateInitialization() = runTest {
        Dispatchers.setMain(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler))
        val model = model(Accounts(), Cloud())
        try {
            assertEquals("owner-a", model.state.value.account?.id)
            assertFalse(model.state.value.loading)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun uploadIsSingleFlightAndNeverSuccessfulBeforeAcknowledgement() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val cloud = Cloud()
        val model = model(Accounts(), cloud)
        try {
            runCurrent()
            model.refreshCloud()
            runCurrent()
            model.uploadCloud()
            model.uploadCloud()
            runCurrent()
            assertEquals(1, cloud.uploads)
            assertTrue(model.backupState.value.busy)
            assertFalse(model.backupState.value.completed)
            model.signInAgain()
            assertEquals("owner-a", model.state.value.account?.id)
            cloud.response.complete(CloudBackupResult.Success(Unit))
            runCurrent()
            assertTrue(model.backupState.value.completed)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun serverFailureDoesNotProduceSuccessAndRetryStartsWithANewReview() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val cloud = Cloud()
        val model = model(Accounts(), cloud)
        try {
            runCurrent()
            model.refreshCloud()
            runCurrent()
            cloud.response.complete(CloudBackupResult.Failure(CloudBackupIssue.SERVER))
            model.uploadCloud()
            runCurrent()
            assertFalse(model.backupState.value.completed)
            assertEquals(CloudBackupIssue.SERVER, model.backupState.value.issue)
            model.refreshCloud()
            model.refreshCloud()
            runCurrent()
            assertEquals(2, cloud.requests)
            assertEquals(cloud.review, model.backupState.value.review)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun logoutAndAccountSwitchDiscardTheOldCloudTicket() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val accounts = Accounts()
        val cloud = Cloud()
        val model = model(accounts, cloud)
        try {
            runCurrent()
            model.refreshCloud()
            runCurrent()
            assertNotNull(model.backupState.value.review)
            model.logout()
            runCurrent()
            assertNull(model.backupState.value.review)
            assertNull(model.state.value.account)
            accounts.account = Account("owner-b", "b@example.invalid")
            model.reload()
            runCurrent()
            assertEquals("owner-b", model.state.value.account?.id)
            assertNull(model.backupState.value.review)
            assertEquals(0, cloud.uploads)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
