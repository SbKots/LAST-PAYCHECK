package com.lastpaycheck.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.lastpaycheck.presentation.R as PresentationR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PromoScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun manualRewardRecreatesAndDuplicateCannotPayTwice() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        check(ui.saved().id.startsWith("adaptive-qa-"))
        ui.openExistingOrFirstGame()
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        ui.click("tab.${PresentationR.string.game_character_section}")
        ui.waitFor("promo.code")
        compose.onNodeWithContentDescription(
            compose.activity.getString(PresentationR.string.promo_code)
        ).performScrollTo()
            .performTextReplacement("WELCOME100")
        val before = ui.saved()
        val alreadyUsed = "welcome100-v1" in before.redeemedPromos
        ui.click("promo.activate")
        if (!alreadyUsed) ui.await { "welcome100-v1" in ui.saved().redeemedPromos }
        val expected = before.player.moneyMinor + if (alreadyUsed) 0 else 10000
        assertEquals(expected, ui.saved().player.moneyMinor)
        ui.click("promo.activate")
        assertEquals(expected, ui.saved().player.moneyMinor)
        ui.screenshot("v23-promo-russian")
        compose.activityRule.scenario.recreate()
        ui.waitFor("promo.code")
        compose.onNodeWithContentDescription(
            compose.activity.getString(PresentationR.string.promo_code)
        ).performScrollTo()
            .performTextReplacement("WELCOME100")
        ui.click("promo.activate")
        assertEquals(expected, ui.saved().player.moneyMinor)
        assertTrue(ui.saved().isValid())
        ui.screenshot("v23-promo-restored")
    }
}
