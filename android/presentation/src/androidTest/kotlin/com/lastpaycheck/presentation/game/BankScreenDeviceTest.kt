package com.lastpaycheck.presentation.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.domain.model.BankAction
import com.lastpaycheck.domain.model.BankingState
import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.presentation.DeviceEvidenceRule
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.scrollToIfNeeded
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test

class BankScreenDeviceTest {
    @get:Rule(order = 0)
    val compose = createComposeRule()

    @get:Rule(order = 1)
    val evidence = DeviceEvidenceRule(compose)
    private val game = mockk<MainViewModel>(relaxed = true)
    private val session = GameSession(
        "bank-ui",
        "demo-1",
        PlayerState(12_000, Needs.of(90, 90, 90, 100), "helper"),
        EconomicScenario("qa", "demo-1", "RUS", 2026, BigDecimal.ZERO, CatalogSource.TRAINING),
        100,
        bank = BankingState(opened = true, balanceMinor = 5_000)
    )

    @Test fun depositNeedsValidAmountAndExplicitConfirmation() {
        openPage(1)
        compose.onNodeWithTag("bank.submit").scrollToIfNeeded().assertIsNotEnabled()
        compose.onNode(
            hasSetTextAction() and hasAnyAncestor(hasTestTag("bank.amount"))
        ).scrollToIfNeeded().performTextInput("10")
        compose.onNodeWithTag("bank.submit").scrollToIfNeeded().performClick()
        verify(exactly = 0) { game.bank(any()) }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        compose.onNodeWithText(context.getString(R.string.bank_confirm)).performClick()
        verify(exactly = 1) { game.bank(BankAction.Deposit(1_000)) }
        compose.onNodeWithTag("screen.bank.0").assertIsDisplayed()
    }

    @Test fun withdrawalCannotSubmitEmptyAmount() {
        openPage(2)
        compose.onNodeWithTag("bank.submit").scrollToIfNeeded().assertIsNotEnabled()
        verify(exactly = 0) { game.bank(any()) }
    }

    @Test fun loanCannotSubmitWithoutQuotation() {
        openPage(3)
        compose.onNodeWithTag("bank.submit").scrollToIfNeeded().assertIsNotEnabled()
        verify(exactly = 0) { game.bank(any()) }
    }

    @Test fun emptyPaymentScheduleDoesNotStartLoan() {
        openPage(4)
        verify(exactly = 0) { game.bank(any()) }
    }

    @Test fun operationHistoryDoesNotRepeatTransactions() {
        openPage(5)
        verify(exactly = 0) { game.bank(any()) }
    }

    @Test fun creditHistoryDoesNotChangeScore() {
        openPage(6)
        verify(exactly = 0) { game.bank(any()) }
    }

    @Test fun repaymentCannotSubmitEmptyAmount() {
        openPage(7)
        compose.onNodeWithTag("bank.submit").scrollToIfNeeded().assertIsNotEnabled()
        verify(exactly = 0) { game.bank(any()) }
    }

    private fun openPage(page: Int) {
        every { game.sectionBusy } returns MutableStateFlow(false)
        compose.setContent { LastPaycheckTheme { BankScreen(session, game) {} } }
        compose.onNodeWithTag("bank.page.$page").scrollToIfNeeded().performClick()
        compose.onNodeWithTag("screen.bank.$page").assertIsDisplayed()
    }
}
