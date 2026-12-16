package com.lastpaycheck.presentation.account

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.domain.model.Account
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.AuthMode
import com.lastpaycheck.domain.model.SessionRevision
import com.lastpaycheck.domain.repository.CloudBackupIssue
import com.lastpaycheck.domain.repository.CloudBackupPreview
import com.lastpaycheck.domain.repository.CloudGameSummary
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w411dp-h891dp")
class AccountScreenContractTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val model = mockk<AccountViewModel>(relaxed = true)
    private val state = MutableStateFlow(AccountUiState())
    private val backup = MutableStateFlow(CloudUiState())

    @Test fun authModesHaveOnlyRequiredFieldsAndSubmitOnlyOnExplicitClick() {
        mount()
        val modes = listOf(
            Triple(AuthMode.SIGN_IN, 2, R.string.progress_sign_in),
            Triple(AuthMode.SIGN_UP, 3, R.string.progress_sign_up),
            Triple(AuthMode.RECOVER, 1, R.string.progress_recover)
        )
        verify(exactly = 0) { model.send() }
        for ((mode, fields, label) in modes) {
            compose.runOnIdle { state.value = AccountUiState(mode = mode) }
            compose.onAllNodes(hasSetTextAction()).assertCountEquals(fields)
            compose.onNode(hasText(context.getString(label)) and hasClickAction())
                .performScrollTo().performClick()
        }
        verify(exactly = 3) { model.send() }
    }

    @Test fun authErrorMessagesDoNotAutomaticallyRetrySignInOrClearAccount() {
        mount()
        val messages = mapOf(
            AuthError.NETWORK to R.string.failure_connection,
            AuthError.CREDENTIALS to R.string.progress_auth_credentials,
            AuthError.UNCONFIRMED to R.string.progress_auth_unconfirmed,
            AuthError.RATE_LIMIT to R.string.failure_rate,
            AuthError.CONFIGURATION to R.string.progress_auth_configuration,
            AuthError.STORAGE to R.string.failure_storage,
            AuthError.SERVER to R.string.failure_server,
            AuthError.TIMEOUT to R.string.failure_timeout,
            AuthError.AUTH_REQUIRED to R.string.failure_auth,
            AuthError.FORBIDDEN to R.string.failure_access,
            AuthError.NOT_FOUND to R.string.failure_missing,
            AuthError.INVALID_RESPONSE to R.string.failure_response,
            AuthError.UNKNOWN to R.string.failure_unknown
        )
        for ((reason, message) in messages) {
            compose.runOnIdle { state.value = AccountUiState(error = reason, canRetry = false) }
            compose.onNodeWithText(context.getString(message)).assertExists()
        }
        verify(exactly = 0) { model.retry() }
        verify(exactly = 0) { model.send() }
        verify(exactly = 0) { model.logout() }
    }

    @Test fun cloudOverwriteNeedsConfirmationAndRestoredEventNavigatesOnce() {
        prepareReview()
        var restored = 0
        mount { restored++ }
        compose.onNodeWithTag("cloud.upload").performScrollTo().performClick()
        compose.onNodeWithTag("cloud.warning", true)
            .assertTextEquals(context.getString(R.string.cloud_confirm_upload))
        verify(exactly = 0) { model.uploadCloud() }
        compose.onNodeWithTag("cloud.cancel").performClick()
        compose.onNodeWithTag("cloud.restore").performScrollTo().performClick()
        compose.onNodeWithTag("cloud.warning", true)
            .assertTextEquals(context.getString(R.string.cloud_confirm_restore))
        verify(exactly = 0) { model.restoreCloud() }
        compose.onNodeWithTag("cloud.confirm").performClick()
        verify(exactly = 1) { model.restoreCloud() }
        compose.onNodeWithTag("cloud.upload").performScrollTo().performClick()
        compose.onNodeWithTag("cloud.confirm").performClick()
        verify(exactly = 1) { model.uploadCloud() }
        compose.runOnIdle { backup.value = backup.value.copy(restored = true, completed = true) }
        compose.onNodeWithTag("cloud.success").assertExists()
        assertEquals(1, restored)
        compose.runOnIdle { backup.value = backup.value.copy(issue = CloudBackupIssue.NETWORK) }
        compose.onNodeWithTag("cloud.error").assertExists()
        assertEquals(1, restored)
        verify(exactly = 1) { model.acknowledgeRestore() }
    }

    @Test fun cloudFailuresKeepReviewedSnapshotAndNeverReplayUpload() {
        prepareReview()
        mount()
        val messages = mapOf(
            CloudBackupIssue.AUTH to R.string.cloud_auth,
            CloudBackupIssue.NETWORK to R.string.cloud_network,
            CloudBackupIssue.SERVER to R.string.cloud_server,
            CloudBackupIssue.CONFLICT to R.string.cloud_conflict,
            CloudBackupIssue.INVALID to R.string.cloud_invalid,
            CloudBackupIssue.TOO_LARGE to R.string.cloud_large,
            CloudBackupIssue.STORAGE to R.string.cloud_storage
        )
        for ((issue, message) in messages) {
            compose.runOnIdle { backup.value = backup.value.copy(issue = issue) }
            compose.onNodeWithTag("cloud.error", true).assertTextEquals(context.getString(message))
        }
        verify(exactly = 0) { model.uploadCloud() }
        verify(exactly = 0) { model.restoreCloud() }
        verify(exactly = 0) { model.refreshCloud() }
    }

    private fun mount(restored: () -> Unit = {}) {
        every { model.state } returns state
        every { model.backupState } returns backup
        compose.setContent { LastPaycheckTheme { AccountScreen(model, {}, restored) } }
    }

    private fun prepareReview() {
        state.value = AccountUiState(account = Account("qa-owner", "qa@example.org"))
        val summary = CloudGameSummary("QA", 2, 1, 12000, 1, 1)
        backup.value = CloudUiState(
            review = CloudBackupPreview(
                "qa-owner", 1, "qa-game", 2, "2026-01-01",
                SessionRevision("qa-game", 1), "a".repeat(64), "b".repeat(64), true, true,
                cloudGame = summary, localGame = summary, createdAt = "2026-01-01"
            )
        )
    }
}
