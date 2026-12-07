package com.lastpaycheck.app

import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.accessibility.disableAccessibilityChecks
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.domain.model.AppLanguage
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.presentation.R as PresentationR
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GameplayResizeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun text(id: Int) = compose.onNodeWithText(compose.activity.getString(id))
    private fun awaitEnabled(tag: String) {
        compose.waitUntil(20_000) {
            SemanticsProperties.Disabled !in compose.onNodeWithTag(tag).fetchSemanticsNode().config
        }
    }
    private fun turn(orientation: Int) {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = orientation }
        val expected = if (orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        } else {
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        }
        compose.waitUntil(
            20_000
        ) { compose.activity.resources.configuration.orientation == expected }
        compose.waitForIdle()
    }
    private fun confirm(id: Int) {
        compose.onNode(
            hasText(compose.activity.getString(id)) and hasClickAction() and
                hasAnyAncestor(isDialog())
        ).performClick()
    }

    private fun shell(command: String): String {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand(command)
        ).bufferedReader().use { it.readText().trim() }
    }

    @Test fun liveWindowResizeKeepsTheSessionAndNavigation() {
        val ui = HardwareScenarioUi(compose)
        check(
            shell("getprop ro.boot.qemu.avd_name") in
                setOf("Practice23_Phone", "Practice23_Tablet")
        )
        ui.openExistingOrFirstGame()
        if (!ui.exists("pause.notice")) {
            compose.onNodeWithContentDescription(
                compose.activity.getString(PresentationR.string.game_apartment_actions)
            ).performClick()
            text(PresentationR.string.game_pause).performClick()
            ui.waitFor("pause.notice")
        }
        val before = ui.saved()
        val density = compose.activity.resources.displayMetrics.density
        try {
            shell("wm size ${(700 * density).toInt()}x${(1000 * density).toInt()}")
            ui.waitFor("layout.Medium")
            ui.screenshot("window-medium-live")
            ui.click("tab.${PresentationR.string.game_finance_section}")
            ui.waitFor("finance.balance")
            ui.click("tab.${PresentationR.string.game_home_section}")
            ui.waitFor("screen.home")
            assertEquals(before.id, ui.saved().id)
            assertEquals(before.player, ui.saved().player)
            assertEquals(before.vehicles, ui.saved().vehicles)
        } finally {
            shell("wm size reset")
        }
    }

    @Test fun languageSelectionPersistsAcrossActivityRecreation() {
        val ui = HardwareScenarioUi(compose)
        ui.waitFor("start.continue")
        text(PresentationR.string.progress_settings).performScrollTo().performClick()
        ui.waitFor("reminder.panel")
        val local = LocalPersistence(ui.context)
        fun language() = runBlocking {
            (local.settings.observe().first() as DomainResult.Success).value.language
        }
        text(PresentationR.string.progress_language_en).performScrollTo().performClick()
        ui.await { language() == AppLanguage.ENGLISH }
        compose.activityRule.scenario.recreate()
        ui.waitFor("reminder.panel")
        val english = ui.context.createConfigurationContext(
            android.content.res.Configuration(ui.context.resources.configuration).apply {
                setLocale(java.util.Locale.ENGLISH)
            }
        )
        compose.onNodeWithText(english.getString(PresentationR.string.progress_theme_dark))
            .assertExists()
        ui.screenshot("language-english-persisted")
        compose.onNodeWithText(english.getString(PresentationR.string.progress_language_ru))
            .performScrollTo().performClick()
        ui.await { language() == AppLanguage.RUSSIAN }
        compose.activityRule.scenario.recreate()
        ui.waitFor("reminder.panel")
        val russian = ui.context.createConfigurationContext(
            android.content.res.Configuration(ui.context.resources.configuration).apply {
                setLocale(java.util.Locale.forLanguageTag("ru"))
            }
        )
        compose.onNodeWithText(russian.getString(PresentationR.string.progress_theme_dark))
            .assertExists()
        ui.screenshot("language-russian-persisted")
        compose.onNodeWithText(russian.getString(PresentationR.string.progress_language_system))
            .performScrollTo().performClick()
        ui.await { language() == AppLanguage.SYSTEM }
    }

    @Test fun activeSortingAndTiltModeSurviveRealRotationWithoutRepeatingPlacement() {
        val ui = HardwareScenarioUi(compose)
        check(ui.saved().id.startsWith("adaptive-qa-"))
        ui.openExistingOrFirstGame()
        ui.click("tab.${PresentationR.string.game_work_section}")
        if (ui.saved().activeActivity == null) {
            ui.waitFor("screen.work")
            text(PresentationR.string.game_shift_requirements).performScrollTo().performClick()
            if (ui.exists("pause.resume")) ui.click("pause.resume")
            ui.await { !ui.saved().clock.isPaused }
            text(PresentationR.string.game_start_shift).performScrollTo().performClick()
        } else {
            ui.waitFor("work.box")
            if (ui.exists("pause.resume")) {
                ui.click("pause.resume")
                ui.await { !ui.saved().clock.isPaused }
            }
        }
        ui.waitFor("work.box")
        val category = (ui.saved().activeActivity as WorkShift).selectedBox.category
        awaitEnabled("work.zone.${category.name}")
        ui.click("work.zone.${category.name}")
        val boxId = (ui.saved().activeActivity as WorkShift).selectedBox.id
        compose.waitUntil(20_000) {
            SemanticsProperties.Disabled !in compose.onNodeWithTag("work.place")
                .fetchSemanticsNode().config
        }
        ui.click("work.place")
        ui.await { (ui.saved().activeActivity as WorkShift).selectedBox.id != boxId }
        val nextCategory = (ui.saved().activeActivity as WorkShift).selectedBox.category
        compose.waitUntil(20_000) {
            SemanticsProperties.Disabled !in compose.onNodeWithTag("work.zone.${nextCategory.name}")
                .fetchSemanticsNode().config
        }
        ui.click("work.zone.${nextCategory.name}")
        text(PresentationR.string.game_pause).performScrollTo().performClick()
        ui.await { ui.saved().clock.isPaused }
        val shift = ui.saved().activeActivity as WorkShift
        turn(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        ui.waitFor("work.box")
        compose.onNodeWithTag("work.zone.${nextCategory.name}").assertIsSelected()
        assertEquals(shift, ui.saved().activeActivity)
        ui.screenshot("sorting-landscape")
        val backBounds = compose.onNodeWithContentDescription(
            compose.activity.getString(PresentationR.string.game_back)
        ).fetchSemanticsNode().boundsInRoot
        assertTrue(backBounds.height / compose.activity.resources.displayMetrics.density >= 48f)
        compose.enableAccessibilityChecks()
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.disableAccessibilityChecks()
        ui.click("work.mode.TILT")
        ui.waitFor("work.tilt.status")
        turn(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        ui.waitFor("work.tilt.status")
        assertEquals(shift, ui.saved().activeActivity)
        ui.screenshot("tilt-portrait")
        ui.click("work.mode.TOUCH")
        text(PresentationR.string.game_unpause).performScrollTo().performClick()
        ui.await { !ui.saved().clock.isPaused }
        text(PresentationR.string.game_finish_shift).performScrollTo().performClick()
        confirm(PresentationR.string.game_finish_shift)
        ui.await { ui.saved().activeActivity == null }
        ui.screenshot("sorting-result")
    }

    @Test fun activeRaceKeepsTokensComboVehicleAndPhysicsStateAcrossRotation() {
        val ui = HardwareScenarioUi(compose)
        check(ui.saved().id.startsWith("adaptive-qa-"))
        if (ui.saved().vehicles.race != null) {
            ui.waitFor("start.continue")
            ui.click("start.continue")
            ui.waitFor("race.pause")
            if (ui.saved().clock.isPaused) ui.click("race.pause")
            ui.await { !ui.saved().clock.isPaused }
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            confirm(PresentationR.string.race_abandon)
            ui.await { ui.saved().vehicles.race == null }
            text(PresentationR.string.city_garage).performScrollTo().performClick()
        } else {
            ui.openExistingOrFirstGame()
            ui.click("home.city")
            ui.waitFor("screen.city")
            ui.click("city.${PresentationR.string.city_garage}")
        }
        ui.waitFor("garage.races")
        val car = checkNotNull(ui.saved().vehicles.activeVehicle)
        if (car.condition < 100 && ui.saved().vehicles.race == null) {
            ui.click("garage.car.${car.definition.id}")
            if (ui.exists("pause.resume")) ui.click("pause.resume")
            ui.await { !ui.saved().clock.isPaused }
            compose.onNodeWithText(
                compose.activity.getString(PresentationR.string.vehicle_repair, "").trim(),
                substring = true
            ).performScrollTo().performClick()
            confirm(PresentationR.string.vehicle_confirm)
            ui.await { ui.saved().vehicles.activeVehicle?.condition == 100 }
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            ui.waitFor("garage.races")
        }
        ui.click("garage.races")
        if (ui.saved().vehicles.race != null) {
            text(PresentationR.string.race_resume).performScrollTo().performClick()
            ui.waitFor("race.pause")
            if (ui.saved().clock.isPaused) ui.click("race.pause")
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            confirm(PresentationR.string.race_abandon)
            ui.await { ui.saved().vehicles.race == null }
            text(PresentationR.string.city_garage).performScrollTo().performClick()
            ui.waitFor("garage.races")
            ui.click("garage.races")
        }
        ui.waitFor("race.prepare.night-standard")
        ui.click("race.prepare.night-standard")
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        ui.await { !ui.saved().clock.isPaused }
        compose.waitUntil(20_000) {
            SemanticsProperties.Disabled !in compose.onNodeWithTag("race.start")
                .fetchSemanticsNode().config
        }
        ui.click("race.start")
        ui.waitFor("race.pause")
        ui.click("race.mode.true")
        ui.motion()
        awaitEnabled("race.tilt.calibrate")
        ui.click("race.tilt.calibrate")
        ui.motion()
        android.os.SystemClock.sleep(900)
        ui.motion(-4.0)
        ui.await { (ui.saved().vehicles.race?.targetPosition ?: 0.0) > 1.5 }
        ui.click("race.mode.false")
        ui.screenshot("race-tilt-steered")
        compose.waitUntil(25_000) {
            ui.saved().vehicles.race?.collectedPickupIds?.isNotEmpty() == true
        }
        ui.click("race.pause")
        ui.await { ui.saved().clock.isPaused }
        val before = ui.saved()
        assertNotNull(before.vehicles.race)
        assertTrue(checkNotNull(before.vehicles.race).streak > 0)
        ui.screenshot("race-before-rotation")
        turn(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        ui.waitFor("race.track")
        assertEquals(before.vehicles, ui.saved().vehicles)
        assertEquals(before.player, ui.saved().player)
        compose.onNodeWithTag("race.track").performScrollTo()
        val bounds = compose.onNodeWithTag("race.track").fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(bounds.width / bounds.height - 100f / 170) < 0.02f)
        ui.screenshot("race-landscape")
        turn(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        ui.waitFor("race.track")
        assertEquals(before.vehicles, ui.saved().vehicles)
        compose.activityRule.scenario.recreate()
        ui.waitFor("race.track")
        assertEquals(before.vehicles, ui.saved().vehicles)
        ui.screenshot("race-portrait")
        val density = compose.activity.resources.displayMetrics.density
        try {
            shell("wm size ${(700 * density).toInt()}x${(1000 * density).toInt()}")
            ui.waitFor("layout.Medium")
            ui.waitFor("race.track")
            assertEquals(before.vehicles, ui.saved().vehicles)
            ui.screenshot("race-medium")
        } finally {
            shell("wm size reset")
        }
        ui.automation.performGlobalAction(
            android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
        )
        compose.waitUntil(20_000) {
            ui.automation.rootInActiveWindow?.packageName?.toString()?.contains("launcher") == true
        }
        ui.context.startActivity(
            Intent(ui.context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        )
        compose.waitUntil(20_000) {
            ui.automation.rootInActiveWindow?.packageName?.toString() == ui.context.packageName
        }
        compose.waitUntil(20_000) { ui.exists("start.continue") || ui.exists("race.track") }
        if (ui.exists("start.continue")) ui.click("start.continue")
        ui.waitFor("race.track")
        assertEquals(before.vehicles, ui.saved().vehicles)
        compose.enableAccessibilityChecks()
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.disableAccessibilityChecks()
        ui.click("race.pause")
        ui.await { !ui.saved().clock.isPaused }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        confirm(PresentationR.string.race_abandon)
        ui.await { ui.saved().vehicles.race == null }
        ui.screenshot("race-result")
    }
}
