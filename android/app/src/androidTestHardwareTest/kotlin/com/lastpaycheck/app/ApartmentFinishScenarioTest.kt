package com.lastpaycheck.app

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.presentation.R as PresentationR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ApartmentFinishScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun renovationPersistsAndIsSharedWithTheFridge() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd == "LP22_Tablet")
        check(ui.saved().id.startsWith("adaptive-qa-"))
        ui.openExistingOrFirstGame()
        ui.click("tab.${PresentationR.string.game_character_section}")
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.style_title))
            .performScrollTo().performClick()
        ui.waitFor("screen.customization")
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        ui.await { !ui.saved().clock.isPaused }
        val before = ui.saved()
        var cost = 0L
        for ((id, slot, price) in listOf(
            Triple("wall_graphite", "WALL", 2000L),
            Triple("floor_dark_tile", "FLOOR", 3000L)
        )) {
            ui.click("style.item.$id")
            val old = ui.saved().customization.finishes
            if (id !in ui.saved().customization.owned) {
                ui.click("style.buy.$id")
                compose.onNode(
                    hasText(compose.activity.getString(PresentationR.string.style_buy)) and
                        hasClickAction() and hasAnyAncestor(isDialog())
                ).performClick()
                ui.await { id in ui.saved().customization.owned }
                assertEquals(old, ui.saved().customization.finishes)
                cost += price
            }
            if (ui.saved().customization.finishes[slot] != id) ui.click("style.equip.$id")
            ui.await { ui.saved().customization.finishes[slot] == id }
            ui.screenshot("v23-$id")
        }
        val style = ui.saved().customization
        assertEquals(before.player.moneyMinor - cost, ui.saved().player.moneyMinor)
        assertEquals(before.customization.layout, style.layout)
        assertEquals(before.customization.character, style.character)
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.customization")
        assertEquals(style, ui.saved().customization)
        ui.click("style.item.wall_beige")
        ui.click("style.equip.wall_beige")
        ui.await { ui.saved().customization.finishes["WALL"] == "wall_beige" }
        ui.click("style.item.wall_graphite")
        ui.click("style.equip.wall_graphite")
        ui.await { ui.saved().customization.finishes["WALL"] == "wall_graphite" }
        assertEquals(before.player.moneyMinor - cost, ui.saved().player.moneyMinor)
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.click("tab.${PresentationR.string.game_home_section}")
        ui.screenshot("v23-finished-home")
        ui.click("home.fridge")
        ui.waitFor("fridge.eat")
        ui.screenshot("v23-finished-fridge")
        assertTrue(ui.saved().isValid())
        assertEquals(style, ui.saved().customization)
    }
}
