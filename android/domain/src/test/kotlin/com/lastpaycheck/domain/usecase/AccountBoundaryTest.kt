package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.model.Account
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.AuthForm
import com.lastpaycheck.domain.model.AuthMode
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.model.CatalogManifest
import com.lastpaycheck.domain.model.CatalogSnapshot
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.repository.AccountRepository
import com.lastpaycheck.domain.repository.CatalogManifestRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountBoundaryTest {
    private val repository = mockk<AccountRepository>()
    private val submit = SubmitAuthFormUseCase(repository)
    private val form = AuthForm("  qa@example.org  ", "sample-password", "sample-password")

    @Test fun signInTrimsAddressAndPreservesPassword() = runTest {
        val result = AuthResult.Success(AuthOutcome.SIGNED_IN)
        coEvery { repository.signIn("qa@example.org", form.password) } returns result
        assertSame(result, submit(form, AuthMode.SIGN_IN))
        coVerify(exactly = 1) { repository.signIn("qa@example.org", form.password) }
        coVerify(exactly = 0) { repository.signUp(any(), any()) }
    }

    @Test fun registrationPreservesConfirmationRequirement() = runTest {
        val result = AuthResult.Success(AuthOutcome.CONFIRM_EMAIL)
        coEvery { repository.signUp("qa@example.org", form.password) } returns result
        assertSame(result, submit(form, AuthMode.SIGN_UP))
        assertTrue(
            submit(form.copy(confirmation = "other"), AuthMode.SIGN_UP) is AuthResult.Invalid
        )
        coVerify(exactly = 1) { repository.signUp(any(), any()) }
    }

    @Test fun recoveryDoesNotRequireOrSendPassword() = runTest {
        val result = AuthResult.Success(AuthOutcome.RECOVERY_SENT)
        coEvery { repository.recover("qa@example.org") } returns result
        assertSame(result, submit(form.copy(password = ""), AuthMode.RECOVER))
        coVerify(exactly = 1) { repository.recover("qa@example.org") }
        coVerify(exactly = 0) { repository.signIn(any(), any()) }
    }

    @Test fun invalidInputNeverCallsAuthService() = runTest {
        for (mode in AuthMode.entries) {
            assertTrue(submit(AuthForm("invalid"), mode) is AuthResult.Invalid)
        }
        coVerify(exactly = 0) { repository.signIn(any(), any()) }
        coVerify(exactly = 0) { repository.signUp(any(), any()) }
        coVerify(exactly = 0) { repository.recover(any()) }
    }

    @Test fun allTypedAuthFailuresReachCallerUnchanged() = runTest {
        for (reason in AuthError.entries) {
            val failure = AuthResult.Failure(reason)
            coEvery { repository.signIn(any(), any()) } returns failure
            assertSame(failure, submit(form, AuthMode.SIGN_IN))
        }
        coVerify(exactly = AuthError.entries.size) { repository.signIn(any(), any()) }
    }

    @Test fun currentAccountEmptyAndFailureAreNotReplacedByFakeUser() = runTest {
        val get = GetAccountUseCase(repository)
        for (result in listOf(
            AuthResult.Success<Account?>(null),
            AuthResult.Success(Account("qa-id", "qa@example.org")),
            AuthResult.Failure(AuthError.STORAGE)
        )) {
            coEvery { repository.current() } returns result
            assertSame(result, get())
        }
        coVerify(exactly = 3) { repository.current() }
    }

    @Test fun logoutReportsStorageFailureAndCancellationPropagates() = runTest {
        val logout = SignOutUseCase(repository)
        coEvery { repository.signOut() } returns AuthResult.Failure(AuthError.STORAGE)
        assertEquals(AuthResult.Failure(AuthError.STORAGE), logout())
        coEvery { repository.signOut() } returns AuthResult.Success(Unit)
        assertEquals(AuthResult.Success(Unit), logout())
        val cancelled = CancellationException("cancelled by caller")
        coEvery { repository.signOut() } throws cancelled
        try {
            logout()
            throw AssertionError("Cancellation was swallowed")
        } catch (actual: CancellationException) {
            assertSame(cancelled, actual)
        }
    }

    @Test fun catalogSnapshotCacheAndFailureArePreserved() = runTest {
        val catalog = mockk<CatalogManifestRepository>()
        val get = GetCatalogManifest(catalog)
        val snapshot = CatalogSnapshot(
            CatalogManifest("demo-1", Instant.EPOCH, "hash", emptyList()),
            true,
            Instant.EPOCH,
            GameError.CatalogUnavailable
        )
        coEvery { catalog.loadCatalog() } returns DomainResult.Success(snapshot)
        assertEquals(DomainResult.Success(snapshot), get())
        coEvery { catalog.loadCatalog() } returns DomainResult.Failure(GameError.CatalogUnavailable)
        assertEquals(DomainResult.Failure(GameError.CatalogUnavailable), get())
        coVerify(exactly = 2) { catalog.loadCatalog() }
    }
}
