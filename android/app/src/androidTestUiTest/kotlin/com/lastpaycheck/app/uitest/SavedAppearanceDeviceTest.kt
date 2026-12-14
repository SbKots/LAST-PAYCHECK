package com.lastpaycheck.app.uitest

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.lastpaycheck.app.MainActivity
import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.domain.model.BankingState
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.RaceOutcome
import com.lastpaycheck.domain.model.RaceRecord
import com.lastpaycheck.domain.model.RaceResult
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.domain.model.VehicleUpgrade
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

@HiltAndroidTest
class SavedAppearanceDeviceTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val fixture = object : ExternalResource() {
        override fun before() {
            UiFixtures.reset()
            val base = UiFixtures.session()
            val catalog = runBlocking { DemoVehicleCatalogRepository().get() }.value
            val definition = catalog.vehicles.first()
            val style = base.customization
            val appearance = style.copy(
                owned = style.owned + setOf("plant", "wall_mint", "hair_curls", "paint_mint"),
                layout = style.layout + (StyleCatalog.positions("plant").first() to "plant"),
                character = style.character + ("HAIR" to "hair_curls"),
                finishes = style.finishes + ("WALL" to "wall_mint"),
                cars = mapOf(definition.id to mapOf("PAINT" to "paint_mint"))
            )
            val car = OwnedVehicle(definition, upgrades = mapOf(VehicleUpgrade.ENGINE to 1))
            val history = RaceResult(
                "saved-race", "night-standard", definition.id, RaceOutcome.WON,
                1000, 0, 1500, collected = 3, finalStreak = 2
            )
            val seed = base.copy(
                customization = appearance,
                bank = BankingState(opened = true, balanceMinor = 5000),
                vehicles = VehicleProgress(
                    garage = listOf(car),
                    activeVehicleId = definition.id,
                    history = listOf(history),
                    completed = 1,
                    wins = 1,
                    records = mapOf("night-standard" to RaceRecord(1, 1000, 3, 2, 4, 1200))
                )
            )
            check(seed.isValid())
            UiFixtures.sessions = UiSessions(seed)
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule(order = 3)
    val evidence = DeviceEvidenceRule(compose)

    @Test fun nonDefaultAppearanceFurnitureTuningBankAndRaceRecordsSurviveRotationAndRecreation() {
        waitFor("start.continue")
        compose.onNodeWithTag("start.continue").scrollToIfNeeded().performClick()
        waitFor("screen.home")
        val saved = UiFixtures.sessions.persisted!!
        for ((orientation, expected, label) in listOf(
            Triple(
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                Configuration.ORIENTATION_LANDSCAPE,
                "landscape"
            ),
            Triple(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                Configuration.ORIENTATION_PORTRAIT,
                "portrait"
            )
        )) {
            compose.activityRule.scenario.onActivity { it.requestedOrientation = orientation }
            compose.waitUntil(
                10_000
            ) { compose.activity.resources.configuration.orientation == expected }
            waitFor("screen.home")
            compose.onNodeWithTag("home.fridge").scrollToIfNeeded().assertIsDisplayed()
            evidence.capture("saved-appearance-$label")
            compose.activityRule.scenario.recreate()
            waitFor("screen.home")
            val actual = UiFixtures.sessions.persisted!!
            assertEquals(saved.customization, actual.customization)
            assertEquals(saved.vehicles, actual.vehicles)
            assertEquals(saved.bank, actual.bank)
            assertEquals(saved.player, actual.player)
            assertEquals(0, UiFixtures.sessions.transactions.size)
        }
    }
    private fun waitFor(tag: String) {
        compose.waitUntil(
            10_000
        ) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }
}
