package com.lastpaycheck.app

import android.content.pm.ActivityInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.presentation.R as PresentationR
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PolishVisualScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun draftButtonsStayOnOneLineAndGamePagesShowVerifiedCarNames() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val before = ui.saved()
        val configuration = androidx.test.platform.app.InstrumentationRegistry.getArguments()
            .getString("configuration", "polish")
        kotlinx.coroutines.runBlocking {
            val settings = com.lastpaycheck.data.local.LocalPersistence(ui.context).settings
            val saved = (settings.observe().first() as DomainResult.Success).value
            settings.update(
                saved.copy(
                    language = com.lastpaycheck.domain.model.AppLanguage.SYSTEM,
                    theme = if (configuration!!.contains("dark")) {
                        com.lastpaycheck.domain.model.ThemePreference.DARK
                    } else {
                        com.lastpaycheck.domain.model.ThemePreference.LIGHT
                    }
                )
            )
        }
        ui.waitFor("start.new")
        ui.click("start.new")
        ui.waitFor("newgame.start")
        ui.click("newgame.start")
        ui.waitFor("character.name")
        compose.onNodeWithTag("character.items").performScrollTo()
        fun checkTextAndCapture(suffix: String) {
            val nodes = compose.onAllNodesWithText(
                compose.activity.getString(PresentationR.string.polish_try_on),
                useUnmergedTree = true
            ).fetchSemanticsNodes()
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            nodes.forEach { node ->
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            }
            assertTrue("Try-on text must expose its real measured layout", layouts.isNotEmpty())
            layouts.forEach { assertEquals("No orphaned button letters", 1, it.lineCount) }
            ui.screenshot("$configuration-character-$suffix")
        }
        checkTextAndCapture("portrait")
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        compose.waitUntil(20_000) {
            compose.activity.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        compose.onNodeWithTag("character.items").performScrollTo()
        checkTextAndCapture("landscape")
        assertEquals(before.identity, ui.saved().identity)
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        compose.waitUntil(20_000) {
            compose.activity.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_PORTRAIT
        }
        repeat(2) {
            if (!ui.exists("start.new")) {
                compose.activityRule.scenario.onActivity {
                    it.onBackPressedDispatcher.onBackPressed()
                }
            }
            compose.waitForIdle()
        }
        ui.openExistingOrFirstGame()
        ui.click("tab.${PresentationR.string.game_work_section}")
        ui.waitFor("screen.work")
        ui.screenshot("$configuration-work")
        ui.click("tab.${PresentationR.string.game_finance_section}")
        ui.waitFor("finance.balance")
        ui.screenshot("$configuration-finances")
        ui.click("tab.${PresentationR.string.game_shop_section}")
        ui.waitFor("stores.dealership")
        ui.click("stores.dealership")
        ui.waitFor("vehicle.details.city-hatch")
        listOf("Audi A1" to "city-hatch", "Audi A4" to "family-wagon", "BMW M4" to "sport-coupe")
            .forEach { (label, id) ->
                compose.onNodeWithTag("vehicle.details.$id").performScrollTo()
                ui.screenshot("$configuration-${label.replace(' ', '-')}")
            }
        assertEquals(before.player.moneyMinor, ui.saved().player.moneyMinor)
        assertEquals(before.vehicles, ui.saved().vehicles)
    }
}
