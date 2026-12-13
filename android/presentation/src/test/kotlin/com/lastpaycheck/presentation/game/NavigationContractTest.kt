package com.lastpaycheck.presentation.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.domain.model.AppLanguage
import com.lastpaycheck.domain.model.ControlMode
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameSettings
import com.lastpaycheck.domain.model.ThemePreference
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.account.AccountViewModel
import com.lastpaycheck.presentation.hardware.HardwareViewModel
import com.lastpaycheck.presentation.hardware.WorkTiltViewModel
import com.lastpaycheck.presentation.reminders.ReminderViewModel
import com.lastpaycheck.presentation.startup.StartupViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w411dp-h891dp")
class NavigationContractTest {
    @get:Rule val compose = createComposeRule()

    @Test fun restoredGameKeepsItsSessionAcrossAllMainTabsWithoutFinancialCommands() {
        val session = UiGameFixture.session
        val game = mockk<MainViewModel>(relaxed = true)
        every { game.state } returns MutableStateFlow(MainUiState.Content(session))
        every { game.preview } returns MutableStateFlow(null)
        every { game.actionError } returns MutableStateFlow(null)
        every { game.sectionEffect } returns MutableStateFlow(null)
        every { game.sectionBusy } returns MutableStateFlow(false)
        every { game.nameError } returns MutableStateFlow(null)
        every { game.nameSaved } returns MutableStateFlow(false)
        every { game.referenceData } returns MutableStateFlow(null)
        every { game.referencesBusy } returns MutableStateFlow(false)
        val unavailable = DomainResult.Failure(GameError.CatalogUnavailable)
        every { game.vehicleCatalog } returns MutableStateFlow(unavailable)
        val catalog =
            SectionCatalog(session.id, session.clock.day, UiGameFixture.catalog, emptyList())
        every { game.sectionCatalog } returns MutableStateFlow(DomainResult.Success(catalog))
        every { game.resumeGame(CheckpointChoice.LATEST, any()) } answers {
            secondArg<(GameSession) -> Unit>().invoke(session)
        }
        val startup = mockk<StartupViewModel>(relaxed = true)
        val settings = GameSettings(
            ControlMode.TOUCH,
            0.0,
            true,
            true,
            theme = ThemePreference.LIGHT,
            language = AppLanguage.ENGLISH
        )
        every { startup.settings } returns MutableStateFlow(DomainResult.Success(settings))
        val finances = mockk<FinanceViewModel>(relaxed = true)
        val readFailure = DomainResult.Failure(GameError.StorageFailure)
        every { finances.state } returns MutableStateFlow(readFailure)
        val account = mockk<AccountViewModel>(relaxed = true)
        val hardware = mockk<HardwareViewModel>(relaxed = true)
        val tilt = mockk<WorkTiltViewModel>(relaxed = true)
        val reminders = mockk<ReminderViewModel>(relaxed = true)
        compose.setContent {
            GameNavigation(
                game,
                startup,
                account,
                finances,
                hardware,
                tilt,
                reminders,
                {}
            )
        }
        compose.onNodeWithTag("start.continue").performScrollTo().performClick()
        compose.onNodeWithTag("screen.home").assertIsDisplayed()
        compose.onNodeWithTag("home.city").performScrollTo().performClick()
        compose.onNodeWithTag("screen.city").assertIsDisplayed()
        tab(R.string.game_shop_section)
        compose.onNodeWithTag("screen.stores").assertIsDisplayed()
        tab(R.string.game_work_section)
        compose.onNodeWithTag("screen.work").assertIsDisplayed()
        tab(R.string.game_finance_section)
        compose.onNodeWithTag("screen.finances").assertIsDisplayed()
        tab(R.string.game_character_section)
        compose.onNodeWithTag("hero.promos").assertExists()
        tab(R.string.game_home_section)
        compose.onNodeWithTag("screen.home").assertIsDisplayed()
        verify(exactly = 1) { game.resumeGame(CheckpointChoice.LATEST, any()) }
        verify(atLeast = 1) { game.restoreHome(session.id) }
        verify(exactly = 0) { game.bank(any()) }
        verify(exactly = 0) { game.buy(any(), any(), any(), any()) }
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    private fun tab(label: Int) {
        compose.onNodeWithTag("tab.$label").performClick()
    }
}
