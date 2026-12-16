package com.lastpaycheck.app

import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.domain.model.Account
import com.lastpaycheck.domain.model.AuthOutcome
import com.lastpaycheck.domain.model.AuthResult
import com.lastpaycheck.domain.repository.AccountRepository
import com.lastpaycheck.domain.repository.CloudBackupPreview
import com.lastpaycheck.domain.repository.CloudBackupRepository
import com.lastpaycheck.domain.repository.CloudBackupResult
import com.lastpaycheck.domain.repository.CloudGameSummary
import com.lastpaycheck.domain.usecase.GetAccountUseCase
import com.lastpaycheck.domain.usecase.SignOutUseCase
import com.lastpaycheck.domain.usecase.SubmitAuthFormUseCase
import com.lastpaycheck.presentation.account.AccountScreen
import com.lastpaycheck.presentation.account.AccountViewModel
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Controlled UI states only; this test never signs in to hosted Supabase. */
class AccountCloudVisualTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun reviewedRestoreRequiresConfirmationAndPreservesTheQaGame() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val before = ui.saved()
        val configuration = InstrumentationRegistry.getArguments().getString(
            "configuration",
            "ru-light"
        )!!
        val restored = AtomicInteger()
        val callbacks = AtomicInteger()
        val accounts = object : AccountRepository {
            var value: Account? = Account("qa-owner", "qa@example.invalid")
            override suspend fun current() = AuthResult.Success(value)
            override suspend fun signIn(email: String, password: String) =
                AuthResult.Success(AuthOutcome.SIGNED_IN)
            override suspend fun signUp(email: String, password: String) =
                AuthResult.Success(AuthOutcome.CONFIRM_EMAIL)
            override suspend fun recover(email: String) =
                AuthResult.Success(AuthOutcome.RECOVERY_SENT)
            override suspend fun signOut(): AuthResult<Unit> {
                value = null
                return AuthResult.Success(Unit)
            }
        }
        val cloud = object : CloudBackupRepository {
            val review = CloudBackupPreview(
                "qa-owner", 4, "cloud-game", 14, "2026-12-11T12:00:00Z", null,
                "local-hash", "cloud-hash", false, true,
                cloudGame = CloudGameSummary("Mira", 14, 3, 125050, 40, 1),
                localGame = CloudGameSummary("Nika", 8, 2, 66497, 30, 1),
                createdAt = "2026-12-10T12:00:00Z"
            )
            override suspend fun preview() = CloudBackupResult.Success(review)
            override suspend fun upload(review: CloudBackupPreview) =
                CloudBackupResult.Success(Unit)
            override suspend fun restore(review: CloudBackupPreview): CloudBackupResult<Unit> {
                restored.incrementAndGet()
                return CloudBackupResult.Success(Unit)
            }
        }
        lateinit var model: AccountViewModel
        lateinit var render: () -> Unit
        compose.runOnUiThread {
            model = AccountViewModel(
                GetAccountUseCase(accounts), SubmitAuthFormUseCase(accounts),
                SignOutUseCase(accounts), cloud
            )
            render = {
                compose.activity.setContent {
                    val base = LocalConfiguration.current
                    val config = Configuration(base).apply {
                        setLocale(
                            Locale.forLanguageTag(
                                if (configuration.startsWith("en")) "en" else "ru"
                            )
                        )
                        fontScale = if (configuration.contains("large")) 2f else 1f
                    }
                    val context = ui.context.createConfigurationContext(config)
                    CompositionLocalProvider(
                        LocalContext provides context,
                        LocalActivity provides compose.activity,
                        LocalConfiguration provides config,
                        LocalDensity provides Density(
                            LocalDensity.current.density, config.fontScale
                        )
                    ) {
                        LastPaycheckTheme(configuration.contains("dark")) {
                            AccountScreen(model, {}, { callbacks.incrementAndGet() })
                        }
                    }
                }
            }
            render()
        }
        try {
            ui.waitFor("cloud.restore")
            if (configuration.contains("landscape")) {
                compose.runOnUiThread {
                    compose.activity.requestedOrientation =
                        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
                compose.waitUntil(10000) {
                    compose.activity.resources.configuration.orientation ==
                        Configuration.ORIENTATION_LANDSCAPE
                }
                compose.runOnUiThread { render() }
                ui.waitFor("cloud.restore")
            }
            compose.onNodeWithTag("cloud.restore").performScrollTo()
            ui.screenshot("auth232-" + configuration + "-review")
            compose.onNodeWithTag("cloud.restore").performClick()
            ui.waitFor("cloud.cancel")
            compose.onNodeWithText(
                if (configuration.startsWith("en")) "Cancel" else "Отмена"
            ).assertExists()
            compose.onNodeWithTag("cloud.warning").onParent().assert(hasScrollAction())
            ui.screenshot("auth232-" + configuration + "-confirmation")
            compose.onNodeWithTag("cloud.cancel").performScrollTo()
            ui.screenshot("auth232-" + configuration + "-actions")
            compose.onNodeWithTag("cloud.cancel").performClick()
            assertEquals(0, restored.get())
            compose.onNodeWithTag("cloud.restore").performClick()
            compose.onNodeWithTag("cloud.confirm").performScrollTo().performClick()
            compose.waitUntil(10000) { callbacks.get() == 1 }
            assertEquals(1, restored.get())
            assertEquals(before, ui.saved())
        } finally {
            compose.runOnUiThread { model.viewModelScope.cancel() }
        }
    }
}
