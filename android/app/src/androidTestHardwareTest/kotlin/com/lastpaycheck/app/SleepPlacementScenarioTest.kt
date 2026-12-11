package com.lastpaycheck.app

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ThemePreference
import com.lastpaycheck.domain.model.TimedActivity
import com.lastpaycheck.presentation.R as PresentationR
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SleepPlacementScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun realSleepUsesMovedBedAndSurvivesRecreationInBothOrientations() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd == "LP22_Tablet" && ui.saved().id.startsWith("adaptive-qa-"))
        check("bed_comfort" in ui.saved().customization.owned)
        val originalId = ui.saved().id
        ui.openExistingOrFirstGame()
        if (ui.saved().player.needs.satiety < 35) WorkTestPreparation(ui).prepare()
        if (ui.saved().clock.isPaused) {
            compose.onNodeWithText(compose.activity.getString(PresentationR.string.progress_resume))
                .performScrollTo().performClick()
            ui.await { !ui.saved().clock.isPaused }
        }
        for (slot in listOf(0, 2)) {
            compose.waitUntil(75_000) { ui.saved().activeActivity == null }
            ui.click("tab.${PresentationR.string.game_character_section}")
            compose.onNodeWithText(compose.activity.getString(PresentationR.string.style_title))
                .performScrollTo().performClick()
            ui.waitFor("screen.customization")
            ui.click("style.tab.0")
            ui.click("style.item.bed_comfort")
            ui.click("style.slot.$slot")
            ui.click("style.equip.bed_comfort")
            ui.await { ui.saved().customization.layout[slot] == "bed_comfort" }
            ui.click("tab.${PresentationR.string.game_home_section}")
            ui.waitFor("screen.home")
            runBlocking {
                val settings = LocalPersistence(ui.context).settings
                val current = (settings.observe().first() as DomainResult.Success).value
                settings.update(
                    current.copy(
                        theme = if (slot == 0) {
                            ThemePreference.LIGHT
                        } else {
                            ThemePreference.DARK
                        }
                    )
                )
            }
            compose.activityRule.scenario.onActivity {
                it.requestedOrientation = if (slot == 0) {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
            }
            compose.waitForIdle()
            compose.onNodeWithText(compose.activity.getString(PresentationR.string.game_sleep))
                .performScrollTo().performClick()
            compose.onNode(
                hasText(compose.activity.getString(PresentationR.string.game_sleep)) and
                    hasClickAction() and hasAnyAncestor(isDialog())
            ).performClick()
            ui.await { ui.saved().activeActivity is TimedActivity.Sleep }
            compose.onNodeWithContentDescription(
                compose.activity.getString(PresentationR.string.game_apartment_actions)
            ).performClick()
            compose.onNodeWithText(compose.activity.getString(PresentationR.string.game_pause))
                .performClick()
            ui.await { ui.saved().clock.isPaused }
            ui.screenshot("v231-sleep-bed-$slot")
            compose.activityRule.scenario.recreate()
            ui.waitFor("screen.home")
            assertTrue(ui.saved().activeActivity is TimedActivity.Sleep)
            assertEquals("bed_comfort", ui.saved().customization.layout[slot])
            assertEquals(originalId, ui.saved().id)
            ui.screenshot("v231-sleep-bed-$slot-restored")
            if (slot == 0) {
                compose.onNodeWithText(
                    compose.activity.getString(PresentationR.string.progress_resume)
                )
                    .performScrollTo().performClick()
                ui.await { !ui.saved().clock.isPaused }
            }
        }
    }
}
