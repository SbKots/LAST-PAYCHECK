package com.lastpaycheck.presentation.game

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.CargoFlows
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.NewGamePreview
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.PickingOrder
import com.lastpaycheck.domain.model.RaceOutcome
import com.lastpaycheck.domain.model.RaceResult
import com.lastpaycheck.domain.model.ShelfItem
import com.lastpaycheck.domain.model.WarehouseBox
import com.lastpaycheck.domain.model.WorkAction
import com.lastpaycheck.domain.model.WorkProgress
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.presentation.DeviceEvidenceRule
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.hardware.HardwareUiState
import com.lastpaycheck.presentation.hardware.HardwareViewModel
import com.lastpaycheck.presentation.hardware.WorkTiltState
import com.lastpaycheck.presentation.hardware.WorkTiltViewModel
import com.lastpaycheck.presentation.scrollToIfNeeded
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AdditionalScreensDeviceTest {
    @get:Rule(order = 0)
    val compose = createComposeRule()

    @get:Rule(order = 1)
    val evidence = DeviceEvidenceRule(compose)
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val session = UiGameFixture.session
    private val catalog = UiGameFixture.catalog
    private val game = mockk<MainViewModel>(relaxed = true)
    private fun prepare() {
        every { game.state } returns MutableStateFlow(MainUiState.Content(session))
        every { game.sectionBusy } returns MutableStateFlow(false)
        val section = SectionCatalog(session.id, session.clock.day, catalog, emptyList())
        every { game.sectionCatalog } returns MutableStateFlow(DomainResult.Success(section))
        every { game.promoFeedback } returns MutableStateFlow(null)
        every { game.promoHistory } returns MutableStateFlow(null)
        every { game.scannedPromo } returns MutableStateFlow(null)
        every { game.vehicleError } returns MutableStateFlow(null)
        every { game.vehicleCatalog } returns MutableStateFlow(
            DomainResult.Failure(GameError.CatalogUnavailable)
        )
        every { game.referenceData } returns MutableStateFlow(null)
        every { game.referencesBusy } returns MutableStateFlow(false)
    }
    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))

    private fun selectStyleItem(id: String) {
        compose.onNodeWithTag("style.items").scrollToIfNeeded().assertIsDisplayed()
        compose.onNodeWithTag("style.item.$id")
            .scrollToIfNeeded().assertIsDisplayed().performClick().assertIsSelected()
    }

    @Test fun newGamePreviewOpensCharacterCreation() {
        val preview = NewGamePreview(catalog.initial, catalog.scenarios.first())
        compose.setContent {
            LastPaycheckTheme {
                NewGameScreen(
                    DomainResult.Success(preview),
                    false,
                    false,
                    {},
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("newgame.start").performClick()
        compose.onNodeWithTag("character.confirm").assertIsNotEnabled()
    }

    @Test fun failedNewGamePreviewCannotCreateACharacter() {
        var creates = 0
        compose.setContent {
            LastPaycheckTheme {
                NewGameScreen(
                    DomainResult.Failure(GameError.CatalogUnavailable),
                    false,
                    false,
                    { creates++ },
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("newgame.start").assertIsNotEnabled().performClick()
        assertEquals(0, creates)
    }

    @Test fun corruptStartScreenOffersRetryWithoutStartingNewGame() {
        var retries = 0
        compose.setContent {
            LastPaycheckTheme {
                GameStartScreen(
                    MainUiState.Error(GameError.InvalidSnapshot(false)),
                    false,
                    {},
                    {},
                    {},
                    { retries++ },
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("start.new").assertDoesNotExist()
        text(R.string.catalog_retry).scrollToIfNeeded().performClick()
        assertEquals(1, retries)
    }

    @Test fun apartmentReadErrorOffersRetryInsteadOfStaleActions() {
        var retries = 0
        compose.setContent {
            LastPaycheckTheme {
                GameHomeScreen(
                    MainUiState.Error(GameError.StorageFailure, session), {}, {}, {}, {},
                    { retries++ }, {}, {}, {}, {}, {}
                )
            }
        }
        compose.onNodeWithTag("home.city").assertDoesNotExist()
        text(R.string.catalog_retry).scrollToIfNeeded().performClick()
        assertEquals(1, retries)
    }

    @Test fun trainingRequiresConfirmationBeforeStartingCourse() {
        prepare()
        compose.setContent { LastPaycheckTheme { TrainingScreen(session, game) {} } }
        text(R.string.progress_study).scrollToIfNeeded().performClick()
        verify(exactly = 0) { game.startCourse(any(), any()) }
        compose.onAllNodesWithText(
            context.getString(R.string.progress_study)
        ).onLast().performClick()
        verify(exactly = 1) { game.startCourse(session.id, "course") }
    }

    @Test fun trainingWithoutMoneyCannotStartCourse() {
        prepare()
        val poor = session.copy(player = session.player.copy(moneyMinor = 0))
        compose.setContent { LastPaycheckTheme { TrainingScreen(poor, game) {} } }
        text(R.string.progress_study).scrollToIfNeeded().assertIsNotEnabled()
        verify(exactly = 0) { game.startCourse(any(), any()) }
    }

    @Test fun emptyRaceResultsAllowReturnWithoutInventingAReward() {
        var back = 0
        compose.setContent { LastPaycheckTheme { RaceResultScreen(session, "missing") { back++ } } }
        compose.onNodeWithTag("race.reward").assertDoesNotExist()
        text(R.string.city_garage).scrollToIfNeeded().performClick()
        assertEquals(1, back)
    }

    @Test fun dealershipApiErrorCanRetryWithoutBuying() {
        prepare()
        compose.setContent { LastPaycheckTheme { DealershipScreen(session, game, {}, {}, {}) } }
        text(R.string.catalog_retry).scrollToIfNeeded().performClick()
        verify(atLeast = 2) { game.loadVehicles() }
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun garageApiErrorDoesNotSellOwnedCars() {
        prepare()
        compose.setContent { LastPaycheckTheme { GarageScreen(session, game, {}, {}, {}, {}, {}) } }
        text(R.string.catalog_retry).scrollToIfNeeded().assertIsDisplayed()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun unavailableVehicleDetailsCannotUpgradeOrBuy() {
        prepare()
        compose.setContent {
            LastPaycheckTheme {
                VehicleDetailScreen(
                    session,
                    game,
                    "absent",
                    {},
                    {}
                )
            }
        }
        text(R.string.catalog_retry).scrollToIfNeeded().assertIsDisplayed()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun raceCatalogErrorDoesNotChargeEntryFee() {
        prepare()
        compose.setContent {
            LastPaycheckTheme {
                RaceSelectionScreen(
                    session,
                    game,
                    {},
                    {},
                    {},
                    {}
                )
            }
        }
        text(R.string.catalog_retry).scrollToIfNeeded().assertIsDisplayed()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun racePreparationErrorDoesNotStartRace() {
        prepare()
        compose.setContent {
            LastPaycheckTheme {
                RacePreparationScreen(
                    session,
                    game,
                    "absent",
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("race.start").assertDoesNotExist()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun storeSelectionOpensGroceriesWithoutBuying() {
        prepare()
        var grocery = 0
        compose.setContent {
            LastPaycheckTheme { StoreSelectionScreen(session, game, { grocery++ }, {}, {}) }
        }
        compose.onNodeWithTag("stores.groceries").scrollToIfNeeded().performClick()
        assertEquals(1, grocery)
        verify(exactly = 0) { game.buy(any(), any(), any(), any()) }
    }

    @Test fun storeSelectionWithFailedCatalogStillAllowsSafeBackNavigation() {
        prepare()
        every { game.sectionCatalog } returns MutableStateFlow(
            DomainResult.Failure(GameError.CatalogUnavailable)
        )
        var back = 0
        compose.setContent {
            LastPaycheckTheme { StoreSelectionScreen(session, game, {}, {}, { back++ }) }
        }
        compose.onNodeWithTag("stores.groceries").scrollToIfNeeded().assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.game_back)).performClick()
        assertEquals(1, back)
        verify(exactly = 0) { game.buy(any(), any(), any(), any()) }
    }

    @Test fun cityReturnHomeWorksWithoutAnyOwnedVehicle() {
        var home = 0
        compose.setContent { LastPaycheckTheme { CityScreen(session, {}, {}, {}, { home++ }, {}) } }
        compose.onNodeWithTag("city.${R.string.city_return_home}").scrollToIfNeeded().performClick()
        assertEquals(1, home)
        assertEquals(0, session.vehicles.garage.size)
    }

    @Test fun raceResultShowsTheStoredRewardAndReturnsToGarage() {
        val result = RaceResult("qa-race", "event", "city-hatch", RaceOutcome.WON, 1000, 0, 1500)
        val current = session.copy(vehicles = session.vehicles.copy(history = listOf(result)))
        var back = 0
        compose.setContent {
            LastPaycheckTheme {
                RaceResultScreen(
                    current,
                    result.raceId
                ) { back++ }
            }
        }
        compose.onNodeWithTag("race.reward").scrollToIfNeeded().assertIsDisplayed()
        text(R.string.city_garage).scrollToIfNeeded().performClick()
        assertEquals(1, back)
        assertEquals(12_000L, current.player.moneyMinor)
    }

    @Test fun sortingButtonSendsOneBoxCommand() = sorting(false)

    @Test fun pausedSortingCannotSubmitBox() = sorting(true)
    private fun sorting(paused: Boolean) {
        prepare()
        val tilt = tilt()
        val shift = WorkShift("sort-qa", catalog.jobs[0], WarehouseBox("box", BoxCategory.FOOD))
        val current = pausedSession(paused).copy(activeActivity = shift)
        compose.setContent {
            LastPaycheckTheme {
                WorkContent(
                    current,
                    catalog.jobs,
                    false,
                    null,
                    game,
                    tilt,
                    null
                ) {}
            }
        }
        val button = compose.onNodeWithTag("work.zone.FOOD").scrollToIfNeeded()
        if (paused) {
            button.assertIsNotEnabled().performClick()
            verify(exactly = 0) { game.placeBox(any(), any(), any()) }
        } else {
            button.performClick()
            verify(exactly = 1) { game.placeBox(session.id, "box", BoxCategory.FOOD) }
        }
    }

    @Test fun cargoFlowsDispatchSelectedLane() = flows(false)

    @Test fun pausedCargoFlowsCannotChangeLane() = flows(true)
    private fun flows(paused: Boolean) {
        prepare()
        val tilt = tilt()
        val box = WarehouseBox("box", BoxCategory.FOOD)
        val shift = WorkShift(
            "flow-qa",
            catalog.jobs[2],
            box,
            work = WorkProgress(
                version = 2,
                flows = CargoFlows(listOf(listOf(box), emptyList(), emptyList()))
            )
        )
        val current = pausedSession(paused).copy(activeActivity = shift)
        compose.setContent {
            LastPaycheckTheme {
                WorkContent(
                    current,
                    catalog.jobs,
                    false,
                    null,
                    game,
                    tilt,
                    null
                ) {}
            }
        }
        val button = compose.onNodeWithTag("work.flow.select.0").scrollToIfNeeded()
        if (paused) {
            button.assertIsNotEnabled().performClick()
            verify(exactly = 0) { game.workAction(any(), any(), any()) }
        } else {
            button.performClick()
            verify(exactly = 1) { game.workAction(session.id, shift.id, WorkAction.SelectFlow(0)) }
        }
    }

    @Test fun lockedJobCannotStartShift() {
        prepare()
        val tilt = tilt()
        val locked = session.copy(player = session.player.copy(selectedJobId = catalog.jobs[1].id))
        compose.setContent {
            LastPaycheckTheme {
                WorkContent(
                    locked,
                    listOf(catalog.jobs[1]),
                    false,
                    null,
                    game,
                    tilt,
                    null
                ) {}
            }
        }
        text(R.string.game_shift_requirements).performClick()
        text(R.string.game_start_shift).assertIsNotEnabled()
        verify(exactly = 0) { game.startShift(any(), any()) }
    }

    @Test fun customizationWithoutMoneyCannotBuySelectedItem() {
        prepare()
        val poor = session.copy(player = session.player.copy(moneyMinor = 0))
        compose.setContent { LastPaycheckTheme { CustomizationScreen(poor, game) {} } }
        compose.onNodeWithTag("style.preview.panel").assertIsDisplayed()
        selectStyleItem("wall_blue_gray")
        compose.onNodeWithTag("style.buy.wall_blue_gray")
            .scrollToIfNeeded().assertIsDisplayed().assertIsNotEnabled()
        verify(exactly = 0) { game.expansion(any()) }
    }

    @Test fun apartmentFinishRequiresPurchaseConfirmation() {
        prepare()
        compose.setContent { LastPaycheckTheme { CustomizationScreen(session, game) {} } }
        selectStyleItem("wall_blue_gray")
        compose.onNodeWithTag("style.buy.wall_blue_gray")
            .scrollToIfNeeded().assertIsDisplayed().performClick()
        verify(exactly = 0) { game.expansion(any()) }
        compose.onNode(
            hasText(context.getString(R.string.style_buy)) and hasClickAction() and
                hasAnyAncestor(isDialog())
        ).performClick()
        verify(exactly = 1) { game.expansion(any()) }
    }

    @Test fun characterCustomizationOpensWithoutApplyingPreview() {
        prepare()
        val owned = session.copy(
            customization = session.customization.copy(
                owned = session.customization.owned + "face_smile"
            )
        )
        compose.setContent { LastPaycheckTheme { CustomizationScreen(owned, game) {} } }
        compose.onNodeWithTag("style.tab.1").performClick()
        selectStyleItem("face_smile")
        compose.onNodeWithTag("style.equip.face_smile")
            .scrollToIfNeeded().assertIsDisplayed().assertIsEnabled().performClick()
        verify(exactly = 1) { game.expansion(any()) }
    }

    @Test fun vehicleCustomizationWithoutCarCannotApplyPaint() {
        prepare()
        compose.setContent { LastPaycheckTheme { CustomizationScreen(session, game) {} } }
        compose.onNodeWithTag("style.tab.2").performClick()
        compose.onNodeWithTag("style.item.paint_original").assertExists()
        compose.onNodeWithTag("style.equip.paint_original").assertIsNotEnabled()
        verify(exactly = 0) { game.expansion(any()) }
    }

    @Test fun financialReadFailureRetainsRetryAndDoesNotMutateBalances() {
        prepare()
        val finances = mockk<FinanceViewModel>(relaxed = true)
        val failure = DomainResult.Failure(GameError.StorageFailure)
        every { finances.state } returns MutableStateFlow(failure)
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
        text(R.string.finance_preserved).scrollToIfNeeded().assertIsDisplayed()
        text(R.string.catalog_retry).scrollToIfNeeded().performClick()
        verify(atLeast = 2) { finances.load(session.id) }
        verify(exactly = 0) { game.bank(any()) }
    }

    @Test fun resultSummaryAllowsNewGameWithoutRepeatingSettlement() {
        val finances = mockk<FinanceViewModel>(relaxed = true)
        val statistics = com.lastpaycheck.domain.model.GameStatistics(
            session.id,
            1000,
            100,
            emptyMap(),
            1,
            0,
            session.player,
            null
        )
        val overview = com.lastpaycheck.domain.model.FinancialOverview(
            session,
            statistics,
            emptyList()
        )
        every { finances.state } returns MutableStateFlow(DomainResult.Success(overview))
        var newGame = 0
        compose.setContent {
            LastPaycheckTheme {
                ResultsScreen(
                    session,
                    finances,
                    { newGame++ },
                    {}
                )
            }
        }
        text(R.string.progress_income).scrollToIfNeeded().assertIsDisplayed()
        text(R.string.game_new).scrollToIfNeeded().performClick()
        assertEquals(1, newGame)
        verify(exactly = 1) { finances.load(session.id) }
    }

    @Test fun resultReadErrorAllowsRetryWithoutInventingStatistics() {
        val finances = mockk<FinanceViewModel>(relaxed = true)
        val failure = DomainResult.Failure(GameError.StorageFailure)
        every { finances.state } returns MutableStateFlow(failure)
        compose.setContent { LastPaycheckTheme { ResultsScreen(session, finances, {}, {}) } }
        text(R.string.catalog_retry).scrollToIfNeeded().performClick()
        verify(atLeast = 2) { finances.load(session.id) }
    }

    @Test fun completedQuestDispatchesOnlyTheChosenClaim() {
        prepare()
        val hardware = hardware()
        val current = session.copy(
            expansion = session.expansion.copy(metrics = mapOf("boxes" to 10))
        )
        compose.setContent { LastPaycheckTheme { ExpansionScreen(current, game, hardware) {} } }
        compose.onAllNodesWithText(
            context.getString(R.string.exp_claim)
        ).onFirst().scrollToIfNeeded().performClick()
        verify(exactly = 1) { game.expansion(ExpansionAction.ClaimQuest("boxes")) }
    }

    @Test fun uncompletedQuestCannotClaimReward() {
        prepare()
        val hardware = hardware()
        compose.setContent { LastPaycheckTheme { ExpansionScreen(session, game, hardware) {} } }
        compose.onAllNodesWithText(context.getString(R.string.exp_claim)).onFirst()
            .scrollToIfNeeded().assertIsNotEnabled().performClick()
        verify(exactly = 0) { game.expansion(any()) }
    }

    @Test fun unlockedAchievementIsReadOnlyAndDoesNotPayAgain() {
        prepare()
        val hardware = hardware()
        val current = session.copy(
            expansion = session.expansion.copy(achievements = mapOf("veteran" to 1))
        )
        compose.setContent { LastPaycheckTheme { ExpansionScreen(current, game, hardware, 1) {} } }
        compose.onNodeWithText(context.getString(R.string.exp_unlocked, 0L, 10L))
            .scrollToIfNeeded().assertIsDisplayed()
        verify(exactly = 0) { game.expansion(any()) }
    }

    @Test fun collectionDisplaysLockedItemsWithoutAwardingThem() {
        prepare()
        compose.setContent { LastPaycheckTheme { CustomizationScreen(session, game) {} } }
        compose.onNodeWithTag("style.tab.3").performClick()
        compose.onNodeWithTag("screen.customization").assertIsDisplayed()
        compose.onAllNodesWithText(context.getString(R.string.style_owned)).onFirst()
            .scrollToIfNeeded().assertIsDisplayed()
        compose.onAllNodesWithText(context.getString(R.string.style_locked)).onFirst()
            .scrollToIfNeeded().assertIsDisplayed()
        verify(exactly = 0) { game.expansion(any()) }
    }

    @Test fun vehiclePaintAppliesOnlyToTheSelectedOwnedCar() {
        prepare()
        val car = com.lastpaycheck.domain.model.VehicleDefinition(
            "city-hatch",
            150_000,
            140,
            3.0,
            0.7,
            40,
            6.0,
            10
        )
        val current = session.copy(
            vehicles = session.vehicles.copy(
                garage = listOf(com.lastpaycheck.domain.model.OwnedVehicle(car)),
                activeVehicleId = car.id
            ),
            customization = session.customization.copy(
                owned = session.customization.owned + "paint_mint"
            )
        )
        compose.setContent { LastPaycheckTheme { CustomizationScreen(current, game) {} } }
        compose.onNodeWithTag("style.tab.2").performClick()
        selectStyleItem("paint_mint")
        compose.onNodeWithTag("style.equip.paint_mint")
            .scrollToIfNeeded().assertIsDisplayed().assertIsEnabled().performClick()
        verify(exactly = 1) { game.expansion(any()) }
    }

    @Test fun busyCharacterCustomizationCannotApplySelection() {
        prepare()
        every { game.sectionBusy } returns MutableStateFlow(true)
        val current = session.copy(
            customization = session.customization.copy(
                owned = session.customization.owned + "face_smile"
            )
        )
        compose.setContent { LastPaycheckTheme { CustomizationScreen(current, game) {} } }
        compose.onNodeWithTag("style.tab.1").performClick()
        selectStyleItem("face_smile")
        compose.onNodeWithTag("style.equip.face_smile")
            .scrollToIfNeeded().assertIsDisplayed().assertIsNotEnabled().performClick()
        verify(exactly = 0) { game.expansion(any()) }
    }

    @Test fun giftRequiresExplicitClaim() {
        prepare()
        val hardware = hardware()
        compose.setContent { LastPaycheckTheme { ExpansionScreen(session, game, hardware, 2) {} } }
        verify(exactly = 0) { game.expansion(any()) }
        text(R.string.exp_gift_open).scrollToIfNeeded().performClick()
        verify(exactly = 1) { game.expansion(any()) }
    }

    @Test fun alreadyOpenedGiftCannotBeClaimedAgain() {
        prepare()
        val hardware = hardware()
        val current = session.copy(
            expansion = session.expansion.copy(
                lastGiftDay = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toEpochDay()
            )
        )
        compose.setContent { LastPaycheckTheme { ExpansionScreen(current, game, hardware, 2) {} } }
        text(R.string.exp_gift_opened).scrollToIfNeeded().assertIsNotEnabled().performClick()
        verify(exactly = 0) { game.expansion(any()) }
    }

    @Test fun lockedAchievementsDoNotAwardMoneyOnOpening() {
        prepare()
        val hardware = hardware()
        compose.setContent { LastPaycheckTheme { ExpansionScreen(session, game, hardware, 1) {} } }
        compose.onNodeWithTag("screen.progression").assertIsDisplayed()
        verify(exactly = 0) { game.expansion(any()) }
    }

    private fun pausedSession(paused: Boolean) = session.copy(
        clock = session.clock.copy(
            pauseReasons = if (paused) setOf(PauseReason.MANUAL) else emptySet()
        )
    )
    private fun tilt(): WorkTiltViewModel = mockk<WorkTiltViewModel>(relaxed = true).also {
        every { it.state } returns MutableStateFlow(WorkTiltState(saving = false))
        every { it.diagnostics } returns com.lastpaycheck.presentation.hardware.MotionDiagnostics()
        every { it.placements } returns kotlinx.coroutines.flow.MutableSharedFlow()
    }
    private fun hardware(): HardwareViewModel = mockk<HardwareViewModel>(relaxed = true).also {
        every { it.state } returns MutableStateFlow(HardwareUiState())
    }

    @Test fun collectingOrderDispatchesTheChosenShelfAction() = picking(false)

    @Test fun pausedOrderCannotChangeTheBasket() = picking(true)
    private fun picking(paused: Boolean) {
        prepare()
        val order = PickingOrder(
            "qa-order",
            mapOf(ShelfItem.BOLTS to 1, ShelfItem.TAPE to 1),
            deadline = 100_000
        )
        val shift = WorkShift(
            "qa-shift",
            catalog.jobs[1],
            WarehouseBox("box", BoxCategory.FOOD),
            work = WorkProgress(version = 2, picking = order)
        )
        val current = session.copy(
            activeActivity = shift,
            clock = session.clock.copy(
                pauseReasons = if (paused) setOf(PauseReason.MANUAL) else emptySet()
            )
        )
        compose.setContent {
            LastPaycheckTheme { PickingShiftScreen(current, shift, false, null, game) {} }
        }
        val plus = compose.onNodeWithTag("work.pick.plus.BOLTS").scrollToIfNeeded()
        if (paused) {
            plus.assertIsNotEnabled().performClick()
            verify(exactly = 0) { game.workAction(any(), any(), any()) }
        } else {
            plus.performClick()
            verify(exactly = 1) {
                game.workAction(session.id, shift.id, WorkAction.Pick(order.id, ShelfItem.BOLTS, 1))
            }
        }
    }
}
