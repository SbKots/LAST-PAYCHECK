package com.lastpaycheck.app

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.presentation.R as PresentationR
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CharacterEditorScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun creationDraftRotationFurnitureAndRestoredAppearance() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd == "LP22_Phone")
        val sessions = LocalPersistence(ui.context).sessions
        fun noSave() = runBlocking {
            (sessions.load(CheckpointChoice.LATEST) as? DomainResult.Failure)?.error ==
                GameError.NoSession
        }
        if (noSave()) {
            ui.waitFor("start.new")
            ui.click("start.new")
            ui.waitFor("newgame.start")
            ui.click("newgame.start")
            ui.waitFor("character.name")
            compose.onNodeWithContentDescription(
                compose.activity.getString(PresentationR.string.progress_character_name)
            ).performScrollTo().performTextInput("Nika")
            compose.onNodeWithContentDescription(
                compose.activity.getString(PresentationR.string.character_age)
            ).performScrollTo().performTextReplacement("32")
            ui.click("character.category.HAIR")
            ui.click("character.item.hair_long")
            ui.click("character.category.SKIN")
            compose.onNodeWithTag(
                "character.items"
            ).performScrollToNode(hasTestTag("character.item.skin_deep"))
            ui.click("character.item.skin_deep")
            assertTrue(noSave())
            ui.screenshot("v22-character-portrait")
            compose.activityRule.scenario.recreate()
            ui.waitFor("character.name")
            compose.onNodeWithTag("character.item.skin_deep").assertIsSelected()
            compose.activityRule.scenario.onActivity {
                it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            compose.waitUntil(20_000) {
                compose.activity.resources.configuration.orientation ==
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE
            }
            assertTrue(noSave())
            ui.screenshot("v22-character-landscape")
            ui.click("character.confirm")
            ui.waitFor("screen.home")
        } else {
            check(ui.saved().player.name == "Nika" && ui.saved().player.age == 32)
            ui.openExistingOrFirstGame()
        }
        val created = ui.saved()
        assertEquals("Nika", created.player.name)
        assertEquals(32, created.player.age)
        assertEquals("hair_long", created.customization.character["HAIR"])
        assertEquals("skin_deep", created.customization.character["SKIN"])
        assertTrue(created.customization.isValid())
        ui.screenshot("v22-apartment-created")
        ui.click("tab.${PresentationR.string.game_character_section}")
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.style_title))
            .performScrollTo().performClick()
        ui.waitFor("screen.customization")
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        ui.click("style.tab.0")
        ui.click("style.item.plant")
        val money = ui.saved().player.moneyMinor
        val layout = ui.saved().customization.layout
        if ("plant" !in ui.saved().customization.owned) {
            ui.click("style.buy.plant")
            compose.onNode(
                hasText(compose.activity.getString(PresentationR.string.style_buy)) and
                    hasClickAction() and hasAnyAncestor(isDialog())
            ).performClick()
            ui.await { "plant" in ui.saved().customization.owned }
            assertEquals(layout, ui.saved().customization.layout)
            assertEquals(money - 1500, ui.saved().player.moneyMinor)
        }
        ui.click("style.slot.3")
        ui.screenshot("v22-slot-selection-check")
        compose.onNodeWithTag("style.slot.3").assertIsSelected()
        compose.waitForIdle()
        ui.click("style.equip.plant")
        ui.await { ui.saved().customization.layout[3] == "plant" }
        ui.click("style.slot.4")
        compose.onNodeWithTag("style.slot.4").assertIsSelected()
        compose.waitForIdle()
        ui.click("style.equip.plant")
        ui.await { ui.saved().customization.layout[4] == "plant" }
        ui.screenshot("v22-apartment-editor")
        ui.click("style.item.poster")
        assertFalse("poster" in ui.saved().customization.owned)
        assertEquals("plant", ui.saved().customization.layout[4])
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.customization")
        assertEquals(created.id, ui.saved().id)
        assertEquals("plant", ui.saved().customization.layout[4])
        assertEquals(32, ui.saved().player.age)
        assertEquals(created.customization.character, ui.saved().customization.character)
        ui.screenshot("v22-editor-restored")
    }
}
