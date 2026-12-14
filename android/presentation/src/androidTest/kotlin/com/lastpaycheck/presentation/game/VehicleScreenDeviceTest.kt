package com.lastpaycheck.presentation.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.RaceDefinition
import com.lastpaycheck.domain.model.RaceState
import com.lastpaycheck.domain.model.VehicleAction
import com.lastpaycheck.domain.model.VehicleCatalog
import com.lastpaycheck.domain.model.VehicleDefinition
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.presentation.DeviceEvidenceRule
import com.lastpaycheck.presentation.scrollToIfNeeded
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test

class VehicleScreenDeviceTest {
    @get:Rule(order = 0)
    val compose = createComposeRule()

    @get:Rule(order = 1)
    val evidence = DeviceEvidenceRule(compose)
    private val car = VehicleDefinition("city-hatch", 600, 140, 3.0, 0.7, 40, 6.0, 5)
    private val race = RaceDefinition("night-standard", 1000, 120, 0, 180, 1, emptyList())
    private val game = mockk<MainViewModel>(relaxed = true)
    private val session = GameSession(
        "vehicle-ui",
        "demo-1",
        PlayerState(12_000, Needs.of(90, 90, 90, 100), "helper"),
        EconomicScenario("qa", "demo-1", "RUS", 2026, BigDecimal.ZERO, CatalogSource.TRAINING),
        100,
        vehicles = VehicleProgress(garage = listOf(OwnedVehicle(car)), activeVehicleId = car.id)
    )

    @Test fun dealershipDisplaysCatalogWithoutBuyingOnComposition() {
        prepare()
        compose.setContent { LastPaycheckTheme { DealershipScreen(session, game, {}, {}, {}) } }
        compose.onNodeWithTag("screen.dealership").assertIsDisplayed()
        verify(exactly = 1) { game.loadVehicles() }
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun garageDisplaysOwnedVehicleWithoutRepeatingPurchase() {
        prepare()
        compose.setContent { LastPaycheckTheme { GarageScreen(session, game, {}, {}, {}, {}, {}) } }
        compose.onNodeWithTag("screen.garage").assertIsDisplayed()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun detailShowsOwnedCarWithoutApplyingUpgradesOnComposition() {
        prepare()
        compose.setContent {
            LastPaycheckTheme {
                VehicleDetailScreen(
                    session,
                    game,
                    car.id,
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("screen.vehicle.detail").assertIsDisplayed()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun raceSelectionDoesNotChargeEntryBeforeConfirmation() {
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
        compose.onNodeWithTag("screen.races").assertIsDisplayed()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun preparationRequiresExplicitStartAndForwardsTheCorrectEvent() {
        prepare()
        compose.setContent {
            LastPaycheckTheme {
                RacePreparationScreen(
                    session,
                    game,
                    race.id,
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("race.start").scrollToIfNeeded().performClick()
        verify(exactly = 1) { game.vehicleAction(VehicleAction.StartRace(race.id), any(), any()) }
    }

    @Test fun damagedCarCannotStartRace() {
        prepare()
        val damaged = session.copy(
            vehicles = session.vehicles.copy(garage = listOf(OwnedVehicle(car, condition = 0)))
        )
        compose.setContent {
            LastPaycheckTheme {
                RacePreparationScreen(
                    damaged,
                    game,
                    race.id,
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithTag("race.start").scrollToIfNeeded().assertIsNotEnabled()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    @Test fun raceButtonsSendACommandOnlyOnTouch() {
        prepare()
        val active = session.copy(
            vehicles = session.vehicles.copy(race = RaceState("run-1", race, car.id))
        )
        compose.setContent { LastPaycheckTheme { RaceScreen(active, game, {}, {}) } }
        compose.onNodeWithTag("screen.race").assertIsDisplayed()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
        compose.onNodeWithTag("race.brake").performClick()
        verify(
            exactly = 1
        ) { game.vehicleAction(VehicleAction.Drive("run-1", 0, true), any(), any()) }
    }

    @Test fun tuningCannotChargeAnUnaffordableUpgrade() {
        prepare()
        val poor = session.copy(player = session.player.copy(moneyMinor = 0))
        compose.setContent {
            LastPaycheckTheme { VehicleDetailScreen(poor, game, car.id, {}, {}) }
        }
        compose.onNodeWithTag("vehicle.upgrade.ENGINE").scrollToIfNeeded().assertIsNotEnabled()
        verify(exactly = 0) { game.vehicleAction(any(), any(), any()) }
    }

    private fun prepare() {
        every { game.sectionBusy } returns MutableStateFlow(false)
        every { game.vehicleError } returns MutableStateFlow(null)
        val catalog = VehicleCatalog("qa", listOf(car), listOf(race))
        every { game.vehicleCatalog } returns MutableStateFlow(DomainResult.Success(catalog))
    }
}
