package com.lastpaycheck.presentation.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w411dp-h891dp")
class GameScreenContractTest {
    @get:Rule val compose = createComposeRule()
    private val session = GameSession(
        "ui-test",
        "demo-1",
        PlayerState(12_000, Needs.of(80, 90, 70, 100), "helper"),
        EconomicScenario("qa", "demo-1", "RUS", 2026, BigDecimal.ZERO, CatalogSource.TRAINING),
        100
    )

    @Test fun apartmentCityButtonDispatchesOneNavigationWithoutGameAction() {
        var city = 0
        var actions = 0
        compose.setContent {
            LastPaycheckTheme {
                GameHomeScreen(
                    MainUiState.Content(session), { actions++ }, {}, {}, {}, {}, {},
                    { city++ }, {}, {}, {}
                )
            }
        }
        compose.onNodeWithTag("home.city").performScrollTo().performClick()
        assertEquals(1, city)
        assertEquals(0, actions)
    }

    @Test fun fridgeButtonNavigatesWithoutStartingFoodAction() {
        var fridge = 0
        var actions = 0
        compose.setContent {
            LastPaycheckTheme(darkTheme = true) {
                GameHomeScreen(
                    MainUiState.Content(session), { actions++ }, {}, {}, {}, {}, {},
                    {}, {}, { fridge++ }, {}
                )
            }
        }
        compose.onNodeWithTag("home.fridge").performScrollTo().performClick()
        assertEquals(1, fridge)
        assertEquals(0, actions)
    }

    @Test fun startMenuNewGameDoesNotTriggerContinue() {
        var create = 0
        var resume = 0
        compose.setContent {
            LastPaycheckTheme {
                GameStartScreen(
                    MainUiState.Empty,
                    false,
                    { resume++ },
                    {},
                    { create++ },
                    {},
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("start.new").performScrollTo().performClick()
        assertEquals(1, create)
        assertEquals(0, resume)
    }

    @Test fun cityWorkDestinationCallsOnlyWorkNavigation() {
        var work = 0
        var shop = 0
        compose.setContent {
            LastPaycheckTheme {
                CityScreen(session, { work++ }, { shop++ }, {}, {}, {})
            }
        }
        compose.onNodeWithTag("city.${R.string.city_warehouse}").performScrollTo().performClick()
        assertEquals(1, work)
        assertEquals(0, shop)
    }

    @Test fun openingBankScreenDoesNotPerformFinancialOperation() {
        val game = idleGame()
        compose.setContent { LastPaycheckTheme { BankScreen(session, game) {} } }
        compose.onNodeWithTag("bank.open").performScrollTo().assertIsDisplayed()
        verify(exactly = 0) { game.bank(any()) }
        compose.onNodeWithTag("bank.open").performClick()
        verify(exactly = 1) { game.bank(com.lastpaycheck.domain.model.BankAction.Open) }
    }

    @Test fun customizationPreviewDoesNotBuyAnItemOnComposition() {
        val game = idleGame()
        compose.setContent { LastPaycheckTheme { CustomizationScreen(session, game) {} } }
        compose.onNodeWithTag("style.preview.panel").assertIsDisplayed()
        compose.onNodeWithTag("style.tab.1").performClick()
        compose.onNodeWithTag("style.preview.panel").assertIsDisplayed()
        verify(exactly = 0) { game.expansion(any()) }
    }

    @Test fun fridgeCatalogFailureRemainsRecoverableWithoutConsumption() {
        val game = idleGame()
        every {
            game.sectionCatalog
        } returns MutableStateFlow(DomainResult.Failure(GameError.CatalogUnavailable))
        compose.setContent { LastPaycheckTheme { FridgeScreen(session, game, {}, {}) } }
        compose.onNodeWithTag("screen.fridge").assertIsDisplayed()
        verify(exactly = 1) { game.loadSection(session.id, session.clock.day) }
        verify(exactly = 0) { game.start(any()) }
    }

    private fun idleGame(): MainViewModel = mockk<MainViewModel>(relaxed = true).also { game ->
        every { game.sectionBusy } returns MutableStateFlow(false)
        every { game.sectionCatalog } returns MutableStateFlow(null)
        every { game.vehicleCatalog } returns MutableStateFlow(null)
        every { game.state } returns MutableStateFlow(MainUiState.Content(session))
    }
}
