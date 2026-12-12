package com.lastpaycheck.app

import android.content.pm.ActivityInfo
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.presentation.R as PresentationR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WorkBankScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun confirm(id: Int) {
        compose.onNode(
            hasText(compose.activity.getString(id)) and hasClickAction() and
                hasAnyAncestor(isDialog())
        ).performClick()
    }

    private fun text(id: Int) = compose.onNodeWithText(compose.activity.getString(id))

    @Test fun staleConfirmationCannotTurnADepositIntoAnUnrequestedRepayment() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName.endsWith(".hardwaretest"))
        check(ui.saved().id.startsWith("adaptive-qa-"))
        check(ui.saved().bank.activeLoan != null)
        ui.openExistingOrFirstGame()
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        check(ui.saved().activeActivity == null)
        ui.click("tab.${PresentationR.string.game_finance_section}")
        ui.waitFor("finance.bank")
        ui.click("finance.bank")
        ui.waitFor("screen.bank.0")
        val before = ui.saved()
        ui.click("bank.page.1")
        compose.onNode(
            hasSetTextAction() and hasAnyAncestor(hasTestTag("bank.amount"))
        ).performTextInput("1")
        ui.click("bank.submit")
        val button = compose.onNode(
            hasText(compose.activity.getString(PresentationR.string.bank_confirm)) and
                hasClickAction() and hasAnyAncestor(isDialog())
        )
        val staleClick = checkNotNull(
            button.fetchSemanticsNode().config[SemanticsActions.OnClick].action
        )
        button.performClick()
        ui.await { ui.saved().bank.balanceMinor == before.bank.balanceMinor + 100 }
        compose.waitForIdle()
        compose.runOnIdle { staleClick() }
        compose.waitForIdle()
        assertEquals(before.bank.balanceMinor + 100, ui.saved().bank.balanceMinor)
        assertEquals(before.bank.loans, ui.saved().bank.loans)
        assertEquals(before.player.moneyMinor - 100, ui.saved().player.moneyMinor)
        ui.screenshot("work21-bank-confirmation-once")
    }

    @Test fun bankTransfersLoanAndTimedWorkPreserveTheExistingSave() {
        val ui = HardwareScenarioUi(compose)
        val avd = ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(
            avd in setOf("Practice23_Phone", "Practice21_Phone", "Practice23_Tablet", "LP22_Tablet")
        )
        check(ui.context.packageName.endsWith(".hardwaretest"))
        check(ui.saved().id.startsWith("adaptive-qa-"))
        ui.openExistingOrFirstGame()
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        if (ui.saved().activeActivity is WorkShift) {
            ui.click("tab.${PresentationR.string.game_work_section}")
            ui.waitFor("work.box")
            if (ui.exists("pause.resume")) ui.click("pause.resume")
            compose.waitUntil(110_000) { ui.saved().activeActivity == null }
            ui.click("tab.${PresentationR.string.game_home_section}")
            ui.waitFor("screen.home")
        }
        WorkTestPreparation(ui).prepare()
        val initial = ui.saved()
        check(initial.activeActivity == null && initial.vehicles.race == null)
        ui.click("tab.${PresentationR.string.game_finance_section}")
        ui.waitFor("finance.bank")
        ui.click("finance.bank")
        ui.waitFor("screen.bank.0")
        if (!ui.saved().bank.opened) {
            ui.click("bank.open")
            ui.await { ui.saved().bank.opened }
        }
        val before = ui.saved()
        val earnedBefore = ui.transactions().filter {
            it.category == TransactionCategory.WAGE || it.category == TransactionCategory.REWARD
        }.sumOf { it.amountMinor }
        fun amount(page: Int, value: String) {
            ui.click("bank.page.$page")
            ui.waitFor("bank.amount")
            compose.onNode(
                hasSetTextAction() and hasAnyAncestor(hasTestTag("bank.amount"))
            ).performTextInput(value)
            ui.click("bank.submit")
            confirm(PresentationR.string.bank_confirm)
            ui.waitFor("screen.bank.0")
        }
        amount(1, "10")
        ui.await { ui.saved().bank.balanceMinor == before.bank.balanceMinor + 1000 }
        assertEquals(before.player.moneyMinor - 1000, ui.saved().player.moneyMinor)
        amount(2, "10")
        ui.await { ui.saved().bank.balanceMinor == before.bank.balanceMinor }
        assertEquals(before.player.moneyMinor, ui.saved().player.moneyMinor)
        if (ui.saved().bank.activeLoan == null) {
            amount(3, "100")
            ui.await { ui.saved().bank.activeLoan != null }
        }
        val loan = checkNotNull(ui.saved().bank.activeLoan)
        assertEquals(listOf(7L, 14L, 21L, 28L), loan.payments.map { it.dueDay - loan.issuedDay })
        assertEquals(
            earnedBefore,
            ui.transactions().filter {
                it.category == TransactionCategory.WAGE || it.category == TransactionCategory.REWARD
            }.sumOf { it.amountMinor }
        )
        ui.screenshot("work21-bank-portrait")
        for (page in 4..6) {
            ui.click("bank.page.$page")
            ui.waitFor("screen.bank.$page")
            ui.screenshot("work21-bank-page-$page")
            ui.systemBack()
            ui.waitFor("screen.bank.0")
        }
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        compose.waitUntil(20_000) {
            compose.activity.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        ui.waitFor("screen.bank.0")
        ui.screenshot("work21-bank-landscape")
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        compose.waitUntil(20_000) {
            compose.activity.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_PORTRAIT
        }
        ui.waitFor("screen.bank.0")
        compose.waitForIdle()
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.bank.0")
        assertEquals(loan, ui.saved().bank.activeLoan)
        assertEquals(initial.id, ui.saved().id)
        check(ui.saved().player.needs.satiety >= 40 && ui.saved().player.needs.health >= 60) {
            "Feed the isolated QA character before the timed shift"
        }
        ui.click("tab.${PresentationR.string.game_work_section}")
        ui.waitFor("screen.work")
        val wages = ui.wageCount()
        text(PresentationR.string.game_warehouse_helper).performScrollTo().performClick()
        text(PresentationR.string.game_shift_requirements).performScrollTo().performClick()
        text(PresentationR.string.game_start_shift).performScrollTo().performClick()
        ui.waitFor("work.box")
        ui.click("work.mode.TOUCH")
        fun place(right: Boolean) {
            val shift = ui.saved().activeActivity as WorkShift
            val category = if (right) {
                shift.selectedBox.category
            } else {
                BoxCategory.entries.first { it != shift.selectedBox.category }
            }
            SystemClock.sleep(300)
            compose.onNodeWithTag("work.zone.${category.name}").performClick()
            ui.await {
                (ui.saved().activeActivity as? WorkShift)?.processedBoxIds?.size ==
                    shift.processedBoxIds.size + 1
            }
        }
        repeat(15) { place(true) }
        assertEquals(200, (ui.saved().activeActivity as WorkShift).work.multiplierPercent)
        ui.screenshot("work21-combo")
        val premium = (ui.saved().activeActivity as WorkShift).work.premiumMinor
        place(false)
        assertEquals(0, (ui.saved().activeActivity as WorkShift).work.streak)
        assertEquals(premium, (ui.saved().activeActivity as WorkShift).work.premiumMinor)
        text(PresentationR.string.game_pause).performScrollTo().performClick()
        ui.await { ui.saved().clock.isPaused }
        val paused = ui.saved().activeActivity
        compose.activityRule.scenario.recreate()
        ui.waitFor("work.box")
        assertEquals(paused, ui.saved().activeActivity)
        ui.click("pause.resume")
        repeat(10) { place(true) }
        assertTrue((ui.saved().activeActivity as WorkShift).correct > 24)
        ui.screenshot("work21-beyond-24")
        compose.waitUntil(100_000) { ui.saved().activeActivity == null }
        ui.waitFor("screen.work")
        assertEquals(wages + 1, ui.wageCount())
        assertTrue(checkNotNull(ui.saved().lastShiftResult).experienceGained > 0)
        assertTrue(ui.saved().workRecords.mostCorrect >= 25)
        ui.screenshot("work21-shift-result")
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.work")
        assertEquals(wages + 1, ui.wageCount())
        assertEquals(initial.id, ui.saved().id)
    }
}
