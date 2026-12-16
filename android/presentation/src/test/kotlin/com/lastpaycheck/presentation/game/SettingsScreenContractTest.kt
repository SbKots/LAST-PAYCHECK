package com.lastpaycheck.presentation.game

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.domain.model.AppLanguage
import com.lastpaycheck.domain.model.CatalogManifest
import com.lastpaycheck.domain.model.CatalogSnapshot
import com.lastpaycheck.domain.model.ControlMode
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSettings
import com.lastpaycheck.domain.model.ThemePreference
import com.lastpaycheck.domain.repository.NotificationAccess
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.reminders.ReminderUiState
import com.lastpaycheck.presentation.reminders.ReminderViewModel
import com.lastpaycheck.presentation.startup.StartupViewModel
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w411dp-h891dp")
class SettingsScreenContractTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val startup = mockk<StartupViewModel>(relaxed = true)
    private val reminders = mockk<ReminderViewModel>(relaxed = true)
    private val initial =
        GameSettings(ControlMode.TOUCH, 0.0, true, true, theme = ThemePreference.LIGHT)
    private val preferences =
        MutableStateFlow<DomainResult<GameSettings>>(DomainResult.Success(initial))

    @Test fun choicesPreserveOtherPreferencesAndReminderIsAnExplicitOptIn() {
        prepare()
        every { startup.setSettings(any()) } answers {
            preferences.value = DomainResult.Success(firstArg())
        }
        var account = 0
        compose.setContent {
            LastPaycheckTheme {
                SettingsScreen(
                    startup,
                    reminders,
                    { account++ },
                    {}
                )
            }
        }
        verify(exactly = 0) { startup.setSettings(any()) }
        verify(exactly = 0) { reminders.setEnabled(any(), any()) }
        compose.onNodeWithText(context.getString(R.string.progress_theme_dark))
            .performScrollTo().performClick()
        val dark = initial.copy(theme = ThemePreference.DARK)
        verify(exactly = 1) { startup.setSettings(dark) }
        compose.onNodeWithText(context.getString(R.string.progress_language_ru))
            .performScrollTo().performClick()
        verify(exactly = 1) { startup.setSettings(dark.copy(language = AppLanguage.RUSSIAN)) }
        compose.onNodeWithTag("reminder.switch").performScrollTo().performClick()
        verify(exactly = 1) { reminders.setEnabled(true, any()) }
        compose.onNodeWithTag("catalog.reload").performScrollTo().performClick()
        verify(exactly = 1) { startup.reloadCatalog() }
        compose.onNodeWithText(context.getString(R.string.progress_account))
            .performScrollTo().performClick()
        assertEquals(1, account)
    }

    @Test fun unreadableSettingsOfferReadRetryWithoutWritingDefaults() {
        prepare()
        preferences.value = DomainResult.Failure(GameError.StorageFailure)
        compose.setContent { LastPaycheckTheme { SettingsScreen(startup, reminders, {}, {}) } }
        compose.onNodeWithTag("failure.retry").performScrollTo().performClick()
        verify(exactly = 1) { startup.reloadSettings() }
        verify(exactly = 0) { startup.setSettings(any()) }
    }

    private fun prepare() {
        every { startup.settings } returns preferences
        every { startup.saving } returns MutableStateFlow(false)
        every { startup.settingsError } returns MutableStateFlow(null)
        every { startup.refreshing } returns MutableStateFlow(false)
        val snapshot = CatalogSnapshot(
            CatalogManifest("demo-1", Instant.EPOCH, "sha", emptyList()),
            true,
            Instant.EPOCH
        )
        every { startup.catalog } returns MutableStateFlow(DomainResult.Success(snapshot))
        val reminder = ReminderUiState(enabled = false, access = NotificationAccess(true, true))
        every { reminders.state } returns MutableStateFlow(reminder)
    }
}
