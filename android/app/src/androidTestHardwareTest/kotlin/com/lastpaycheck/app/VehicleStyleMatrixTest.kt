package com.lastpaycheck.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.presentation.R as PresentationR
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class VehicleStyleMatrixTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun allThreeBodiesKeepTheirOwnPaintBumpersWheelsAndSpoilers() {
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
        ui.click("style.tab.2")
        val before = ui.saved()
        val sets = listOf(
            listOf("paint_mint", "front_sport", "rear_sport", "wheels_sport", "spoiler_low"),
            listOf("paint_red", "front_chrome", "rear_chrome", "wheels_gold", "spoiler_high")
        )
        for (car in before.vehicles.garage) {
            ui.click("style.car.${car.definition.id}")
            for ((variant, parts) in sets.withIndex()) {
                for (id in parts) {
                    ui.click("style.item.$id")
                    val kind = checkNotNull(StyleCatalog.find(id)).kind.name
                    if (ui.saved().customization.cars[car.definition.id]?.get(kind) != id) {
                        compose.waitForIdle()
                        ui.click("style.equip.$id")
                        ui.await {
                            ui.saved().customization.cars[car.definition.id]?.get(kind) == id
                        }
                    }
                }
                ui.screenshot("v22-car-${car.definition.id}-$variant")
            }
        }
        assertEquals(before.player.moneyMinor, ui.saved().player.moneyMinor)
        assertEquals(before.vehicles, ui.saved().vehicles)
        assertEquals(before.bank, ui.saved().bank)
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.customization")
        assertEquals(3, ui.saved().customization.cars.size)
    }
}
