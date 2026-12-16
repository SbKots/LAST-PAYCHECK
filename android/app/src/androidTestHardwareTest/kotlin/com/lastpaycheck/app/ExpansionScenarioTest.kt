package com.lastpaycheck.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.presentation.R as PresentationR
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ExpansionScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun questsAchievementsAndParcelPersistWithoutReplacingTheGame() {
        val ui = HardwareScenarioUi(compose)
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd in setOf("Practice23_Phone", "Practice23_Tablet", "LP22_Tablet"))
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        check(ui.saved().id.startsWith("adaptive-qa-"))
        val identity = ui.saved().id
        ui.openExistingOrFirstGame()
        ui.click("tab.${PresentationR.string.game_character_section}")
        fun text(id: Int) = compose.onNodeWithText(compose.activity.getString(id))
        text(PresentationR.string.exp_title).performScrollTo().performClick()
        ui.waitFor("screen.progression")
        ui.screenshot("expansion-quests")
        text(PresentationR.string.exp_achievements).performScrollTo().performClick()
        ui.screenshot("expansion-achievements")
        text(PresentationR.string.exp_gift).performScrollTo().performClick()
        if (ui.exists("pause.resume")) {
            ui.click("pause.resume")
            ui.await { !ui.saved().clock.isPaused }
        }
        val day = LocalDate.now(ZoneOffset.UTC).toEpochDay()
        if (ui.saved().expansion.lastGiftDay < day) {
            text(PresentationR.string.exp_gift_open).performScrollTo().performClick()
            ui.await { ui.saved().expansion.lastGiftDay == day }
        }
        val rewarded = ui.saved().expansion
        assertTrue(rewarded.lastGiftReward.isNotEmpty())
        ui.screenshot("expansion-parcel")
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.progression")
        text(PresentationR.string.exp_gift).performScrollTo().performClick()
        val closed = text(PresentationR.string.exp_gift_opened).fetchSemanticsNode()
        assertTrue(SemanticsProperties.Disabled in closed.config)
        assertEquals(rewarded.lastGiftDay, ui.saved().expansion.lastGiftDay)
        assertEquals(rewarded.lastGiftReward, ui.saved().expansion.lastGiftReward)
        assertEquals(identity, ui.saved().id)
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.click("tab.${PresentationR.string.game_home_section}")
        ui.waitFor("screen.home")
    }
}
