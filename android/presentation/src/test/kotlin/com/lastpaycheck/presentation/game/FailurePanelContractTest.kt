package com.lastpaycheck.presentation.game

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.RemoteFailure
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.FailurePanel
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "ru-rRU-w411dp-h891dp")
class FailurePanelContractTest {
    @get:Rule val compose = createComposeRule()

    @Test fun networkFailuresHaveSpecificMessagesAndRetryIsAnExplicitAction() {
        val error = mutableStateOf<GameError>(GameError.Remote(RemoteFailure.OFFLINE))
        var retries = 0
        compose.setContent { LastPaycheckTheme { FailurePanel(error.value) { retries++ } } }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val cases = listOf(
            RemoteFailure.OFFLINE to R.string.failure_offline,
            RemoteFailure.DNS to R.string.failure_connection,
            RemoteFailure.CONNECTION to R.string.failure_connection,
            RemoteFailure.TLS to R.string.failure_connection,
            RemoteFailure.TIMEOUT to R.string.failure_timeout,
            RemoteFailure.AUTH_REQUIRED to R.string.failure_auth,
            RemoteFailure.FORBIDDEN to R.string.failure_access,
            RemoteFailure.RATE_LIMITED to R.string.failure_rate,
            RemoteFailure.NOT_FOUND to R.string.failure_missing,
            RemoteFailure.INVALID_RESPONSE to R.string.failure_response,
            RemoteFailure.SERVER to R.string.failure_server,
            RemoteFailure.BAD_REQUEST to R.string.failure_request,
            RemoteFailure.CONFLICT to R.string.failure_request,
            RemoteFailure.STALE_REVISION to R.string.failure_request,
            RemoteFailure.MISSING_CONFIGURATION to R.string.progress_auth_configuration,
            RemoteFailure.UNKNOWN to R.string.failure_unknown
        )
        for ((reason, message) in cases) {
            compose.runOnIdle { error.value = GameError.Remote(reason) }
            compose.onNodeWithTag("failure.message", useUnmergedTree = true)
                .assertTextEquals(context.getString(message))
            assertEquals(0, retries)
        }
        compose.onNodeWithTag("failure.retry").performClick()
        assertEquals(1, retries)
    }

    @Test fun storageFailureBusyRetryCannotStartDuplicateOperation() {
        var retries = 0
        compose.setContent {
            LastPaycheckTheme(darkTheme = true) {
                FailurePanel(GameError.InvalidSnapshot(true), busy = true) { retries++ }
            }
        }
        compose.onNodeWithTag("failure.panel").assertIsDisplayed()
        compose.onNodeWithTag("failure.retry").assertIsNotEnabled().performClick()
        assertEquals(0, retries)
    }
}
