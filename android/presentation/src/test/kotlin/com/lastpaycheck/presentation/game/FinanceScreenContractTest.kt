package com.lastpaycheck.presentation.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.FinancialOverview
import com.lastpaycheck.domain.model.FinancialTransaction
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameStatistics
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "ru-rRU-w411dp-h891dp")
class FinanceScreenContractTest {
    @get:Rule val compose = createComposeRule()
    private val session = GameSession(
        "finance-ui",
        "demo-1",
        PlayerState(12_000, Needs.of(90, 90, 90, 100), "helper"),
        EconomicScenario("qa", "demo-1", "RUS", 2026, BigDecimal.ZERO, CatalogSource.TRAINING),
        100
    )

    @Test fun changingJournalFilterDoesNotWriteOrRepeatFinancialOperations() {
        val game = mockk<MainViewModel>(relaxed = true)
        val finances = mockk<FinanceViewModel>(relaxed = true)
        val transactions = TransactionCategory.entries.mapIndexed { index, category ->
            FinancialTransaction(
                "$index",
                "op-$index",
                session.id,
                0,
                category,
                if (index % 2 == 0) 100 else -100
            )
        }
        val statistics = GameStatistics(
            session.id,
            1000,
            900,
            transactions.associate { it.category to it.amountMinor },
            1,
            0,
            session.player,
            null
        )
        val overview = FinancialOverview(session, statistics, transactions)
        every { finances.state } returns MutableStateFlow(DomainResult.Success(overview))
        every { game.state } returns MutableStateFlow(MainUiState.Content(session))
        compose.setContent {
            LastPaycheckTheme {
                FinanceScreen(
                    session.id,
                    finances,
                    game,
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("finance.balance").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("finance.filters").performScrollTo().assertIsDisplayed()
        for (index in listOf(1, 2, 0)) {
            compose.onNodeWithTag(
                "finance.filter.$index"
            ).performScrollTo().performClick().assertIsSelected()
        }
        verify(exactly = 1) { finances.load(session.id) }
        verify(exactly = 0) { game.bank(any()) }
    }
}
