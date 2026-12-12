package com.lastpaycheck.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.domain.model.SessionStatus
import com.lastpaycheck.presentation.R as PresentationR

internal class WorkTestPreparation(private val ui: HardwareScenarioUi) {
    private val compose get() = ui.compose
    private fun text(id: Int) = compose.onNodeWithText(compose.activity.getString(id))
    private fun confirm(id: Int) = compose.onNode(
        hasText(compose.activity.getString(id)) and hasClickAction() and
            hasAnyAncestor(isDialog())
    ).performClick()

    private fun home(ui: HardwareScenarioUi) {
        ui.click("tab.${PresentationR.string.game_home_section}")
        ui.waitFor("screen.home")
        if (ui.exists("pause.resume")) ui.click("pause.resume")
    }

    private fun feed(ui: HardwareScenarioUi) {
        home(ui)
        if (ui.saved().player.needs.satiety >= 65) return
        if (ui.saved().inventory.quantity("meal") < 3) {
            ui.click("tab.${PresentationR.string.game_shop_section}")
            ui.waitFor("stores.groceries")
            ui.click("stores.groceries")
            ui.waitFor("screen.groceries")
            val before = ui.saved().inventory.quantity("meal")
            repeat(2) {
                compose.onNodeWithContentDescription(
                    compose.activity.getString(PresentationR.string.a11y_quantity_increase)
                ).performScrollTo().performClick()
            }
            compose.onNodeWithText(
                compose.activity.resources.getQuantityString(
                    PresentationR.plurals.game_buy_portions,
                    3,
                    3
                )
            ).performScrollTo().performClick()
            confirm(PresentationR.string.game_buy)
            ui.await { ui.saved().inventory.quantity("meal") == before + 3 }
            home(ui)
        }
        ui.click("home.fridge")
        ui.waitFor("fridge.eat")
        repeat(3) {
            if (ui.saved().player.needs.satiety < 90) {
                val before = ui.saved().inventory.quantity("meal")
                compose.waitUntil(20_000) {
                    SemanticsProperties.Disabled !in compose.onNodeWithTag("fridge.eat")
                        .fetchSemanticsNode().config
                }
                ui.click("fridge.eat")
                ui.await {
                    ui.saved().inventory.quantity("meal") == before - 1 &&
                        ui.saved().activeActivity == null
                }
            }
        }
        home(ui)
    }

    fun prepare() {
        check(ui.context.packageName.endsWith(".hardwaretest"))
        check(
            ui.saved().id.startsWith("adaptive-qa-") ||
                ui.saved().id.startsWith("physical-tilt-qa-")
        )
        check(ui.saved().status == SessionStatus.ACTIVE)
        home(ui)
        compose.waitUntil(110_000) { ui.saved().activeActivity == null }
        feed(ui)
        if (ui.saved().player.needs.energy < 65) {
            text(PresentationR.string.game_sleep).performScrollTo().performClick()
            confirm(PresentationR.string.game_sleep)
            ui.await { ui.saved().activeActivity != null }
            compose.waitUntil(70_000) { ui.saved().activeActivity == null }
            feed(ui)
        }
    }
}
