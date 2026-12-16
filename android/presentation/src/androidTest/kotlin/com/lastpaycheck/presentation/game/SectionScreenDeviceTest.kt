package com.lastpaycheck.presentation.game

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.domain.model.ActivityRequest
import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.CharacterCreation
import com.lastpaycheck.domain.model.Course
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.GameCatalog
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.InitialConditions
import com.lastpaycheck.domain.model.Inventory
import com.lastpaycheck.domain.model.Job
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.Product
import com.lastpaycheck.domain.model.ProductQuote
import com.lastpaycheck.domain.usecase.GetFoodPreviewUseCase
import com.lastpaycheck.presentation.DeviceEvidenceRule
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.hardware.HardwareUiState
import com.lastpaycheck.presentation.hardware.HardwareViewModel
import com.lastpaycheck.presentation.hardware.WorkTiltViewModel
import com.lastpaycheck.presentation.scrollToIfNeeded
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SectionScreenDeviceTest {
    @get:Rule(order = 0)
    val compose = createComposeRule()

    @get:Rule(order = 1)
    val evidence = DeviceEvidenceRule(compose)
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val game = mockk<MainViewModel>(relaxed = true)
    private val scenario =
        EconomicScenario("qa", "demo-1", "RUS", 2026, BigDecimal.ZERO, CatalogSource.TRAINING)
    private val session = GameSession(
        "sections-ui",
        "demo-1",
        PlayerState(12_000, Needs.of(80, 90, 90, 100), "warehouse-helper"),
        scenario,
        100,
        inventory = Inventory(mapOf("meal" to 2))
    )
    private val product = Product("meal", 100, 30, 10)
    private val item = StoreProduct(product, ProductQuote(session.id, product.id, 100))
    private val catalog = GameCatalog(
        "demo-1",
        CatalogSource.TRAINING,
        InitialConditions(12_000, session.player.needs, "warehouse-helper", 100),
        listOf(
            Job("warehouse-helper", "Warehouse helper", 0, 1, 400, 100, 40, 2),
            Job("warehouse-picker", "Warehouse picker", 1, 1, 600, 150, 40, 2),
            Job("warehouse-senior", "Warehouse senior", 2, 1, 800, 200, 40, 2)
        ),
        listOf(product),
        listOf(Course("course", 100, 1, 100)),
        listOf(scenario)
    )

    @Test fun characterCreationValidatesNameAndAdultAgeBeforeSendingDraft() {
        var created: CharacterCreation? = null
        compose.setContent {
            LastPaycheckTheme { CharacterCreationScreen(false, { created = it }, {}) }
        }
        compose.onNodeWithTag("character.confirm").assertIsNotEnabled()
        field("character.name").scrollToIfNeeded().performTextReplacement("Артём")
        field("character.age").scrollToIfNeeded().performTextReplacement("17")
        compose.onNodeWithTag("character.confirm").assertIsNotEnabled()
        assertEquals(null, created)
        field("character.age").scrollToIfNeeded().performTextReplacement("25")
        compose.onNodeWithTag("character.confirm").assertIsEnabled().performClick()
        assertEquals("Артём", created?.name)
        assertEquals(25, created?.age)
    }

    @Test fun pendingCharacterCreationCannotBeConfirmedAgain() {
        var calls = 0
        compose.setContent {
            LastPaycheckTheme { CharacterCreationScreen(true, { calls++ }, {}) }
        }
        field("character.name").scrollToIfNeeded().performTextReplacement("Alex")
        compose.onNodeWithTag("character.confirm").assertIsNotEnabled().performClick()
        assertEquals(0, calls)
    }

    @Test fun groceryPurchaseNeedsExplicitConfirmationAndKeepsTheQuotedItem() {
        prepare()
        compose.setContent {
            LastPaycheckTheme { ShopContent(session, listOf(item), false, null, game) {} }
        }
        val buy = context.resources.getQuantityString(R.plurals.game_buy_portions, 1, 1)
        compose.onNodeWithText(buy).scrollToIfNeeded().performClick()
        verify(exactly = 0) { game.buy(any(), any(), any(), any()) }
        compose.onNodeWithText(context.getString(R.string.game_buy)).performClick()
        verify(exactly = 1) { game.buy(session.id, item, 1, any()) }
    }

    @Test fun fridgeStartsOnlyTheSelectedFoodAction() {
        prepare()
        val food = GetFoodPreviewUseCase()(session, product)
        every { game.foodPreview(session.id, product) } returns food
        compose.setContent { LastPaycheckTheme { FridgeScreen(session, game, {}, {}) } }
        verify(exactly = 0) { game.start(any()) }
        compose.onNodeWithTag("fridge.eat").performClick()
        verify(exactly = 1) { game.start(ActivityRequest.Food(product.id)) }
    }

    @Test fun groceryWithoutMoneyCannotOpenPurchaseConfirmation() {
        prepare()
        val poor = session.copy(player = session.player.copy(moneyMinor = 0))
        compose.setContent {
            LastPaycheckTheme { ShopContent(poor, listOf(item), false, null, game) {} }
        }
        val buy = context.resources.getQuantityString(R.plurals.game_buy_portions, 1, 1)
        compose.onNodeWithText(buy).scrollToIfNeeded().assertIsNotEnabled().performClick()
        verify(exactly = 0) { game.buy(any(), any(), any(), any()) }
    }

    @Test fun jobListDoesNotStartShiftUntilPlayerConfirmsConditions() {
        prepare()
        val tilt = mockk<WorkTiltViewModel>(relaxed = true)
        compose.setContent {
            LastPaycheckTheme {
                WorkContent(session, catalog.jobs, false, null, game, tilt, null) {}
            }
        }
        compose.onNodeWithText(context.getString(R.string.work_records)).assertExists()
        verify(exactly = 0) { game.startShift(any(), any()) }
        compose.onNodeWithText(context.getString(R.string.game_shift_requirements)).performClick()
        verify(exactly = 0) { game.startShift(any(), any()) }
        compose.onNodeWithText(context.getString(R.string.game_start_shift)).performClick()
        verify(exactly = 1) { game.startShift(session.id, "warehouse-helper") }
    }

    @Test fun heroPromoShortcutNavigatesWithoutRedeemingAnything() {
        prepare()
        every { game.nameError } returns MutableStateFlow(null)
        every { game.nameSaved } returns MutableStateFlow(false)
        var promos = 0
        compose.setContent {
            LastPaycheckTheme { HeroScreen(session, game, {}, {}, {}, {}, onPromos = { promos++ }) }
        }
        compose.onNodeWithTag("hero.promos").scrollToIfNeeded().performClick()
        assertEquals(1, promos)
        verify(exactly = 0) { game.redeemPromo(any(), any()) }
    }

    @Test fun progressionTabsDoNotClaimRewardsOrSendPromoCodesOnComposition() {
        prepare()
        every { game.promoFeedback } returns MutableStateFlow(null)
        every { game.promoHistory } returns MutableStateFlow(null)
        every { game.scannedPromo } returns MutableStateFlow(null)
        val hardware = mockk<HardwareViewModel>(relaxed = true)
        every { hardware.state } returns MutableStateFlow(HardwareUiState())
        compose.setContent { LastPaycheckTheme { ExpansionScreen(session, game, hardware) {} } }
        for (tab in listOf(
            R.string.exp_achievements,
            R.string.exp_gift,
            R.string.promo_title,
            R.string.exp_quests
        )) {
            compose.onNodeWithText(context.getString(tab)).scrollToIfNeeded().performClick()
        }
        verify(exactly = 0) { game.expansion(any()) }
        verify(exactly = 0) { game.redeemPromo(any(), any()) }
    }

    private fun field(tag: String) =
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))

    @Test fun twoAdjacentPuzzleTilesSendOneSwapAndDoNotFinishTheGame() {
        prepare()
        every { game.puzzleError } returns MutableStateFlow(null)
        val board = com.lastpaycheck.domain.usecase.MatchThreeGame.generate(42)
        val activity = com.lastpaycheck.domain.model.TimedActivity.Puzzle("puzzle-qa", board)
        compose.setContent {
            LastPaycheckTheme { MatchThreeScreen(session.copy(activeActivity = activity), game) {} }
        }
        compose.onNodeWithTag("puzzle.cell.0").scrollToIfNeeded().performClick()
        compose.onNodeWithTag("puzzle.cell.1").scrollToIfNeeded().performClick()
        val command = com.lastpaycheck.domain.model.ExpansionAction.PuzzleSwap(activity.id, 0, 1)
        verify(exactly = 1) { game.puzzleAction(session.id, command) }
        verify(exactly = 1) { game.puzzleAction(any(), any()) }
    }

    @Test fun pausedPuzzleCannotSwapTilesOrClaimCompletion() {
        prepare()
        every { game.puzzleError } returns MutableStateFlow(null)
        val board = com.lastpaycheck.domain.usecase.MatchThreeGame.generate(42)
        val paused = session.copy(
            activeActivity = com.lastpaycheck.domain.model.TimedActivity.Puzzle("puzzle-qa", board),
            clock = session.clock.copy(
                pauseReasons = setOf(com.lastpaycheck.domain.model.PauseReason.MANUAL)
            )
        )
        compose.setContent { LastPaycheckTheme { MatchThreeScreen(paused, game) {} } }
        compose.onNodeWithTag("puzzle.cell.0").assertIsNotEnabled().performClick()
        compose.onNodeWithTag("puzzle.finish").scrollToIfNeeded().assertIsNotEnabled()
        verify(exactly = 0) { game.puzzleAction(any(), any()) }
    }

    private fun prepare() {
        check(session.isValid() && catalog.isValid())
        val section = SectionCatalog(session.id, session.clock.day, catalog, listOf(item))
        every { game.sectionCatalog } returns MutableStateFlow(DomainResult.Success(section))
        every { game.sectionBusy } returns MutableStateFlow(false)
        every { game.referenceData } returns MutableStateFlow(null)
        every { game.referencesBusy } returns MutableStateFlow(false)
    }
}
