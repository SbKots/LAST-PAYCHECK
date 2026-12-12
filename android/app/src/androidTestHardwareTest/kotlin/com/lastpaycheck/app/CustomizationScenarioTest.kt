package com.lastpaycheck.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.presentation.R as PresentationR
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CustomizationScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun roomCharacterCarAndCollectionUseTheSamePersistentInventory() {
        val ui = HardwareScenarioUi(compose)
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd in setOf("Practice23_Phone", "LP22_Tablet"))
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        check(ui.saved().id.startsWith("adaptive-qa-"))
        val originalId = ui.saved().id
        val originalCars = ui.saved().vehicles
        ui.openExistingOrFirstGame()
        ui.click("tab.${PresentationR.string.game_character_section}")
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.style_title))
            .performScrollTo().performClick()
        ui.waitFor("screen.customization")
        if (ui.exists("pause.resume")) {
            ui.click("pause.resume")
            ui.await { !ui.saved().clock.isPaused }
        }
        fun select(id: String) = ui.click("style.item.$id")
        fun buy(id: String) {
            select(id)
            if (id !in ui.saved().customization.owned) {
                ui.click("style.buy.$id")
                compose.onNode(
                    hasText(compose.activity.getString(PresentationR.string.style_buy)) and
                        hasClickAction() and hasAnyAncestor(isDialog())
                ).performClick()
                ui.await { id in ui.saved().customization.owned }
            }
        }
        fun equip(id: String, slot: Int? = null) {
            val kind = StyleCatalog.items.first { it.id == id }.kind
            val style = ui.saved().customization
            if (slot != null && style.layout[slot] == id) return
            if (kind.isCharacter && style.character[kind.name] == id) return
            if (kind.isCar && style.cars[ui.saved().vehicles.activeVehicleId]
                    ?.get(kind.name) == id
            ) {
                return
            }
            ui.waitFor("style.equip.$id")
            ui.click("style.equip.$id")
            if (kind.isCharacter) {
                ui.await { ui.saved().customization.character[kind.name] == id }
            } else if (kind.isCar) {
                ui.await {
                    ui.saved().customization.cars[ui.saved().vehicles.activeVehicleId]
                        ?.get(kind.name) == id
                }
            }
        }
        for (id in listOf("bed_comfort", "lamp", "rug", "desk_study", "wardrobe")) buy(id)
        for ((id, slot) in listOf(
            "bed_comfort" to 2,
            "lamp" to 4,
            "rug" to 3,
            "desk_study" to 1,
            "wardrobe" to 0
        )) {
            select(id)
            ui.screenshot("v23-editor-selected-$id")
            ui.click("style.slot.$slot")
            compose.onNodeWithTag("style.slot.$slot").assertIsSelected()
            equip(id, slot)
            ui.await { ui.saved().customization.layout[slot] == id }
        }
        val progress = ui.saved().expansion
        assertEquals(
            (progress.metrics["furniture"] ?: 0) >= 5,
            "cozy" in progress.achievements
        )
        compose.onNodeWithTag("style.preview.panel").assertIsDisplayed()
        ui.screenshot("custom-apartment-preview")
        ui.click("style.tab.1")
        for (id in listOf(
            "hair_long",
            "hair_gold",
            "shirt_gold",
            "shoes_white",
            "hat_cap",
            "accessory_glasses"
        )) {
            buy(id)
            equip(id)
        }
        ui.await { ui.saved().customization.character["HAIR_COLOR"] == "hair_gold" }
        compose.onNodeWithTag("style.preview.panel").assertIsDisplayed()
        ui.screenshot("custom-character")
        ui.click("style.tab.2")
        for (id in listOf(
            "paint_gold",
            "front_sport",
            "rear_chrome",
            "wheels_sport",
            "spoiler_high",
            "car_stripe"
        )) {
            buy(id)
            equip(id)
        }
        val activeCar = checkNotNull(ui.saved().vehicles.activeVehicleId)
        ui.await { ui.saved().customization.cars[activeCar]?.get("PAINT") == "paint_gold" }
        val styled = ui.saved().customization
        compose.onNodeWithTag("style.preview.panel").assertIsDisplayed()
        ui.screenshot("custom-vehicle")
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.customization")
        assertEquals(styled, ui.saved().customization)
        assertEquals(originalId, ui.saved().id)
        assertEquals(originalCars, ui.saved().vehicles)
        ui.click("style.tab.3")
        ui.screenshot("custom-collection")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.click("tab.${PresentationR.string.game_home_section}")
        ui.waitFor("screen.home")
        ui.screenshot("custom-apartment-live")
    }
}
