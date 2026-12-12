package com.lastpaycheck.app

import android.Manifest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.presentation.R as PresentationR
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PromoScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun manualRewardRecreatesAndDuplicateCannotPayTwice() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd in setOf("LP22_Phone", "LP22_Tablet"))
        ui.openExistingOrFirstGame()
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        ui.click("tab.${PresentationR.string.game_character_section}")
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.exp_title))
            .performScrollTo().performClick()
        ui.waitFor("screen.progression")
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.promo_title))
            .performScrollTo().performClick()
        ui.waitFor("promo.manual")
        val arguments = InstrumentationRegistry.getArguments()
        val scanned = arguments.getString("promoMode") == "scan"
        if (scanned) {
            ui.automation.grantRuntimePermission(ui.context.packageName, Manifest.permission.CAMERA)
            ui.click("promo.scan")
            ui.waitFor("promo.code")
            compose.waitUntil(20_000) {
                compose.onNodeWithContentDescription(
                    compose.activity.getString(PresentationR.string.promo_code)
                ).fetchSemanticsNode().config
                    .getOrNull(SemanticsProperties.EditableText)?.text?.startsWith("LPC1.") == true
            }
        } else {
            ui.click("promo.manual")
            ui.waitFor("promo.code")
            compose.onNodeWithContentDescription(
                compose.activity.getString(PresentationR.string.promo_code)
            ).performScrollTo().performTextReplacement("WELCOME100")
        }
        val before = ui.saved()
        val alreadyUsed = "welcome100-v1" in before.redeemedPromos
        if (arguments.getString("requireFreshPromo") == "true") assertTrue(!alreadyUsed)
        val previousIds = ui.transactions().map { it.id }.toSet()
        ui.click("promo.activate")
        if (!alreadyUsed) ui.await { "welcome100-v1" in ui.saved().redeemedPromos }
        val expected = before.player.moneyMinor + if (alreadyUsed) 0 else 10000
        assertEquals(expected, ui.saved().player.moneyMinor)
        val rewards = ui.transactions().filter {
            it.id !in previousIds && it.category == TransactionCategory.REWARD
        }
        assertEquals(
            if (alreadyUsed) emptyList() else listOf(10000L),
            rewards.map { it.amountMinor }
        )
        ui.click("promo.activate")
        assertEquals(expected, ui.saved().player.moneyMinor)
        assertEquals(rewards, ui.transactions().filter { it.id !in previousIds })
        File(ui.context.getExternalFilesDir(null), "promo-verification-$scanned.txt").writeText(
            "mode=${if (scanned) "camera" else "manual"}; " +
                "credited=${expected - before.player.moneyMinor}; " +
                "newRewardRows=${rewards.size}; duplicateCredit=0"
        )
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

    @Test fun deniedCameraKeepsManualEntryAndTheSavedGameAvailable() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        ui.openExistingOrFirstGame()
        val id = ui.saved().id
        ui.click("tab.${PresentationR.string.game_character_section}")
        ui.click("hero.promos")
        ui.waitFor("promo.manual")
        ui.click("promo.scan")
        ui.systemClick("permission_deny_button", "Don’t allow", "Don't allow")
        ui.click("promo.manual")
        ui.waitFor("promo.code")
        compose.onNodeWithContentDescription(
            compose.activity.getString(PresentationR.string.promo_code)
        ).performScrollTo().performTextReplacement("WELCOME100")
        assertEquals(id, ui.saved().id)
        ui.screenshot("promo-camera-denied-manual-available")
    }
}
