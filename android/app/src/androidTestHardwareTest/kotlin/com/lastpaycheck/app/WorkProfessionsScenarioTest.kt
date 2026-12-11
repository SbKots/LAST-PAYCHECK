package com.lastpaycheck.app

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.domain.model.WorkKind
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.domain.model.kind
import com.lastpaycheck.presentation.R as PresentationR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WorkProfessionsScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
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

    @Test fun pausedStreamsKeepAllQueuesAndShowTheirCombinedCapacity() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        check(ui.saved().id.startsWith("adaptive-qa-"))
        ui.openExistingOrFirstGame()
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        WorkTestPreparation(ui).prepare()
        ui.click("tab.${PresentationR.string.game_work_section}")
        ui.waitFor("screen.work")
        text(PresentationR.string.game_warehouse_senior).performScrollTo().performClick()
        text(PresentationR.string.game_start_shift).performScrollTo().performClick()
        ui.waitFor("work.box")
        ui.click("work.mode.TOUCH")
        ui.click("work.flow.pause.1")
        ui.await { (ui.saved().activeActivity as WorkShift).work.flows?.paused == 1 }
        text(PresentationR.string.game_pause).performScrollTo().performClick()
        ui.await { ui.saved().clock.isPaused }
        val shift = ui.saved().activeActivity as WorkShift
        val flows = checkNotNull(shift.work.flows)
        compose.onNodeWithText(
            compose.activity.getString(
                PresentationR.string.flow_total,
                flows.lanes.sumOf { it.size },
                shift.work.overflow
            )
        ).performScrollTo().assertIsDisplayed()
        ui.screenshot("v23-streams-capacity-paused")
        compose.activityRule.scenario.recreate()
        ui.waitFor("work.box")
        assertEquals(shift, ui.saved().activeActivity)
        ui.click("pause.resume")
        text(PresentationR.string.game_finish_shift).performScrollTo().performClick()
        confirm(PresentationR.string.game_finish_shift)
        ui.await { ui.saved().activeActivity == null }
    }

    @Test fun educationUnlocksDistinctOrderAndQueueGamesWithoutReplacingTheSave() {
        val ui = HardwareScenarioUi(compose)
        val avd = ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd in setOf("Practice23_Phone", "Practice21_Phone", "LP22_Tablet"))
        check(ui.context.packageName.endsWith(".hardwaretest"))
        check(ui.saved().id.startsWith("adaptive-qa-"))
        ui.openExistingOrFirstGame()
        val id = ui.saved().id
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        compose.waitUntil(110_000) { ui.saved().activeActivity == null }
        repeat(6) {
            if (ui.saved().player.level < 2) {
                WorkTestPreparation(ui).prepare()
                text(PresentationR.string.game_training_action).performScrollTo().performClick()
                val experience = ui.saved().player.experience
                text(PresentationR.string.progress_study).performScrollTo().performClick()
                confirm(PresentationR.string.progress_study)
                compose.waitUntil(75_000) {
                    ui.saved().player.experience > experience && ui.saved().activeActivity == null
                }
                assertTrue(ui.saved().player.experience >= experience + 35)
                home(ui)
            }
        }
        assertTrue(ui.saved().player.level >= 2)
        for (kind in listOf(WorkKind.ORDERS, WorkKind.STREAMS)) {
            WorkTestPreparation(ui).prepare()
            ui.click("tab.${PresentationR.string.game_work_section}")
            ui.waitFor("screen.work")
            val name = if (kind == WorkKind.ORDERS) {
                PresentationR.string.game_warehouse_picker
            } else {
                PresentationR.string.game_warehouse_senior
            }
            text(name).performScrollTo().performClick()
            text(PresentationR.string.game_start_shift).performScrollTo().performClick()
            ui.waitFor(if (kind == WorkKind.ORDERS) "screen.picking" else "work.box")
            if (kind == WorkKind.STREAMS) ui.click("work.mode.TOUCH")
            assertEquals(kind, (ui.saved().activeActivity as WorkShift).kind)
            val wages = ui.wageCount()
            if (kind == WorkKind.STREAMS) {
                compose.waitUntil(40_000) {
                    (ui.saved().activeActivity as WorkShift).work.overflow > 0
                }
            }
            repeat(if (kind == WorkKind.ORDERS) 3 else 8) {
                val shift = ui.saved().activeActivity as WorkShift
                if (kind == WorkKind.ORDERS) {
                    val order = checkNotNull(shift.work.picking)
                    for ((item, quantity) in order.required) {
                        repeat(quantity) { ui.click("work.pick.plus.${item.name}") }
                    }
                    ui.click("work.order.confirm")
                } else {
                    SystemClock.sleep(300)
                    compose.onNodeWithTag(
                        "work.zone.${shift.selectedBox.category.name}"
                    ).performClick()
                }
                ui.await {
                    (ui.saved().activeActivity as? WorkShift)?.processedBoxIds?.size?.let {
                        it > shift.processedBoxIds.size
                    } == true
                }
            }
            if (kind == WorkKind.ORDERS) {
                assertTrue((ui.saved().activeActivity as WorkShift).work.completedOrders >= 3)
            }
            ui.screenshot("work21-${kind.name.lowercase()}")
            compose.waitUntil(100_000) { ui.saved().activeActivity == null }
            assertEquals(wages + 1, ui.wageCount())
            assertTrue(checkNotNull(ui.saved().lastShiftResult).correct > 0)
            assertTrue(checkNotNull(ui.saved().lastShiftResult).wageMinor > 0)
            assertEquals(id, ui.saved().id)
            home(ui)
        }
    }
}
