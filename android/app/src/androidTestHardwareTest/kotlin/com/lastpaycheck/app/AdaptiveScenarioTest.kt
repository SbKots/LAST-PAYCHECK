package com.lastpaycheck.app

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.accessibility.disableAccessibilityChecks
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameClock
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.Inventory
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.presentation.R as PresentationR
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement

class AdaptiveScenarioTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val arguments get() = InstrumentationRegistry.getArguments()
    private val failures = mutableListOf<String>()

    @get:Rule val rules: TestRule = RuleChain.outerRule(
        TestRule { base, _ ->
            object : Statement() {
                override fun evaluate() {
                    initializeOnlyEmptyTestInstallation()
                    base.evaluate()
                }
            }
        }
    ).around(compose)

    private fun initializeOnlyEmptyTestInstallation() = runBlocking {
        check(context.packageName == "com.lastpaycheck.hardwaretest")
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(
            avd in setOf(
                "Practice23_Phone", "Practice23_Tablet", "Practice21_Phone",
                "LP22_Phone", "LP22_Tablet"
            )
        )
        val repository = LocalPersistence(context).sessions
        when (val loaded = repository.load(CheckpointChoice.LATEST)) {
            is DomainResult.Success -> check(
                loaded.value.id.startsWith("adaptive-qa-") ||
                    avd == "LP22_Phone" && loaded.value.player.name == "Nika"
            )
            is DomainResult.Failure -> {
                check(loaded.error == GameError.NoSession)
                val catalog = (TrainingGameCatalogRepository().get() as DomainResult.Success).value
                val cars = (DemoVehicleCatalogRepository().get() as DomainResult.Success).value
                val car = OwnedVehicle(cars.vehicles.first())
                val session = GameSession(
                    "adaptive-qa-${UUID.randomUUID()}",
                    catalog.version,
                    PlayerState(
                        100_000,
                        Needs.of(100, 100, 100, 100),
                        catalog.jobs.first().id,
                        experience = if (avd == "LP22_Tablet") 500 else 0
                    ),
                    catalog.scenarios.first(),
                    catalog.initial.dailyRentMinor,
                    clock = GameClock(pauseReasons = setOf(PauseReason.MANUAL)),
                    inventory = Inventory(mapOf("meal" to 3)),
                    vehicles = VehicleProgress(
                        if (avd == "LP22_Tablet") {
                            cars.vehicles.map(
                                ::OwnedVehicle
                            )
                        } else {
                            listOf(car)
                        },
                        car.definition.id
                    ),
                    customization = if (avd == "LP22_Tablet") {
                        com.lastpaycheck.domain.model.CustomizationState().copy(
                            owned = com.lastpaycheck.domain.model.StyleCatalog.items
                                .map { it.id }.toSet()
                        )
                    } else {
                        com.lastpaycheck.domain.model.CustomizationState()
                    }
                )
                check(repository.replace(null, session) is DomainResult.Success)
            }
        }
    }

    private fun text(id: Int) = compose.onNodeWithText(context.getString(id))
    private fun back() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }
    private fun record(ui: HardwareScenarioUi, name: String) {
        ui.screenshot("${arguments.getString("configuration", "phone") }-$name")
        try {
            compose.enableAccessibilityChecks()
            compose.onRoot().tryPerformAccessibilityChecks()
        } catch (error: Exception) {
            failures += "$name: ${error.message}"
        } finally {
            compose.disableAccessibilityChecks()
        }
    }

    @Test fun screensRemainReachableAndAccessibleAtTheActualWindowSize() {
        val ui = HardwareScenarioUi(compose)
        val landscape = arguments.getString("configuration", "").contains("landscape")
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = if (landscape) {
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        val orientation = if (landscape) {
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        } else {
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        }
        compose.waitUntil(20_000) {
            compose.activity.resources.configuration.orientation == orientation
        }
        assertEquals(
            arguments.getString("fontScale", "1").toFloat(),
            compose.activity.resources.configuration.fontScale,
            0.01f
        )
        run {
            val dark = arguments.getString("configuration", "").contains("dark")
            ui.waitFor("start.continue")
            text(PresentationR.string.progress_settings).performScrollTo().performClick()
            ui.waitFor("reminder.panel")
            text(
                if (dark) {
                    PresentationR.string.progress_theme_dark
                } else {
                    PresentationR.string.progress_theme_light
                }
            )
                .performScrollTo().performClick()
            ui.await {
                runBlocking {
                    val settings = LocalPersistence(context).settings.observe().first()
                    (settings as? DomainResult.Success)?.value?.theme ==
                        if (dark) {
                            com.lastpaycheck.domain.model.ThemePreference.DARK
                        } else {
                            com.lastpaycheck.domain.model.ThemePreference.LIGHT
                        }
                }
            }
            back()
        }
        val full = arguments.getString("configuration", "").let {
            it == "phone-portrait" || it.contains("landscape")
        }
        if (full) {
            record(ui, "start")
            ui.click("start.new")
            ui.waitFor("newgame.start")
            record(ui, "new-game")
            back()
        }
        ui.openExistingOrFirstGame()
        if (!ui.saved().clock.isPaused) {
            compose.onNodeWithContentDescription(
                context.getString(PresentationR.string.game_apartment_actions)
            ).performClick()
            text(PresentationR.string.game_pause).performClick()
            ui.await { ui.saved().clock.isPaused }
        }
        val before = ui.saved()
        val expected = arguments.getString("windowClass", "Compact")
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("layout.$expected").fetchSemanticsNodes().isNotEmpty()
        }
        if (expected == "Compact" && arguments.getString("fontScale", "1").toFloat() >= 1.5f) {
            ui.waitFor("navigation.largeText")
        }
        record(ui, "home")
        ui.click("tab.${PresentationR.string.game_finance_section}")
        ui.waitFor("finance.balance")
        record(ui, "finances")
        ui.click("finance.bank")
        ui.waitFor("screen.bank.0")
        record(ui, "bank")
        back()
        ui.waitFor("finance.balance")
        if (full) {
            text(PresentationR.string.progress_journal).performScrollTo()
            record(ui, "journal")
        }
        ui.click("tab.${PresentationR.string.game_character_section}")
        record(ui, "hero")
        text(PresentationR.string.progress_settings).performScrollTo().performClick()
        ui.waitFor("reminder.panel")
        compose.onNodeWithTag("reminder.switch")
            .assertContentDescriptionEquals(context.getString(PresentationR.string.reminder_switch))
        record(ui, "settings")
        text(PresentationR.string.progress_account).performScrollTo().performClick()
        if (ui.exists("cloud.preview")) {
            compose.onNodeWithTag("cloud.preview").performScrollTo()
            compose.activityRule.scenario.recreate()
            ui.waitFor("cloud.preview")
            compose.onNodeWithTag("cloud.preview").performScrollTo()
            record(ui, "cloud-account")
        } else {
            compose.onNodeWithContentDescription(
                context.getString(PresentationR.string.progress_email)
            )
                .performScrollTo().performClick().performTextInput("adaptive@example.invalid")
            record(ui, "account-keyboard")
            compose.activityRule.scenario.recreate()
            compose.onNodeWithContentDescription(
                context.getString(PresentationR.string.progress_email)
            )
                .assertTextContains("adaptive@example.invalid")
            record(ui, "account")
        }
        back()
        back()
        if (full) {
            ui.click("tab.${PresentationR.string.game_home_section}")
            ui.waitFor("home.fridge")
            ui.click("home.fridge")
            ui.waitFor("fridge.eat")
            record(ui, "fridge")
            back()
        }
        ui.click("tab.${PresentationR.string.game_shop_section}")
        ui.waitFor("stores.groceries")
        ui.click("stores.groceries")
        ui.waitFor("screen.groceries")
        record(ui, "shop")
        back()
        ui.click("stores.dealership")
        ui.waitFor("vehicle.details.city-hatch")
        record(ui, "dealership")
        if (full) {
            ui.click("vehicle.details.city-hatch")
            ui.await { ui.exists("vehicle.select") || ui.exists("vehicle.buy.city-hatch") }
            record(ui, "car")
            back()
        }
        ui.click("tab.${PresentationR.string.game_work_section}")
        ui.waitFor("screen.work")
        record(ui, "work")
        if (full) {
            text(PresentationR.string.hardware_title).performScrollTo().performClick()
            record(ui, "hardware")
            back()
        }
        ui.click("tab.${PresentationR.string.game_home_section}")
        ui.waitFor("home.city")
        ui.click("home.city")
        ui.waitFor("screen.city")
        ui.click("city.${PresentationR.string.city_garage}")
        ui.waitFor("garage.dealership")
        if (full) record(ui, "garage")
        if (before.vehicles.garage.isNotEmpty()) {
            ui.click("garage.races")
            ui.waitFor("screen.races")
            record(ui, "races")
            ui.click("race.prepare.night-standard")
            ui.waitFor("screen.race.prepare")
            record(ui, "race-preparation")
            compose.activityRule.scenario.recreate()
            ui.waitFor("screen.race.prepare")
        } else {
            compose.activityRule.scenario.recreate()
            ui.waitFor("garage.dealership")
        }
        assertEquals(before.id, ui.saved().id)
        assertEquals(before.player, ui.saved().player)
        assertEquals(before.vehicles, ui.saved().vehicles)
        val report = File(
            context.getExternalFilesDir(null),
            "${arguments.getString("configuration", "phone")}-accessibility.txt"
        )
        report.writeText(
            if (failures.isEmpty()) {
                "PASS: key screens and keyboard, Accessibility Test Framework"
            } else {
                failures.joinToString(
                    "\n"
                )
            }
        )
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
