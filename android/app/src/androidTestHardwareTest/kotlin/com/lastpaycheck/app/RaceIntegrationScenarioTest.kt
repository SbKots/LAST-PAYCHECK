package com.lastpaycheck.app

import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.presentation.R as PresentationR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RaceIntegrationScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun existingGarageCanRaceAndRestoreWithoutAnotherPrize() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        check(ui.saved().id.startsWith("adaptive-qa-"))
        ui.openExistingOrFirstGame()
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        WorkTestPreparation(ui).prepare()
        val before = ui.saved()
        check(before.activeActivity == null && before.vehicles.race == null)
        checkNotNull(before.vehicles.activeVehicle)
        val oldPrizes = ui.transactions().filter {
            it.category == TransactionCategory.RACE_PRIZE
        }.map { it.id }.toSet()
        ui.click("home.city")
        ui.waitFor("screen.city")
        ui.click("city.${PresentationR.string.city_garage}")
        ui.waitFor("garage.races")
        val car = before.vehicles.garage.maxBy { it.condition }
        if (car.definition.id != before.vehicles.activeVehicleId) {
            ui.click("garage.car.${car.definition.id}")
            ui.waitFor("vehicle.select")
            ui.click("vehicle.select")
            ui.await { ui.saved().vehicles.activeVehicleId == car.definition.id }
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            ui.waitFor("garage.races")
        }
        ui.click("garage.races")
        ui.waitFor("race.prepare.night-standard")
        ui.click("race.prepare.night-standard")
        ui.click("race.start")
        ui.waitFor("race.pause")
        val track = checkNotNull(ui.saved().vehicles.race).definition
        ui.click("race.mode.false")
        ui.click("race.pause")
        ui.await { ui.saved().clock.isPaused }
        val paused = ui.saved()
        compose.activityRule.scenario.recreate()
        ui.waitFor("race.pause")
        assertEquals(paused.vehicles, ui.saved().vehicles)
        ui.screenshot("v23-race-paused")
        ui.click("race.pause")
        val deadline = SystemClock.uptimeMillis() + 150_000
        while (!ui.exists("screen.race.result") && SystemClock.uptimeMillis() < deadline) {
            try {
                val progress = compose.onNodeWithTag("race.progress").fetchSemanticsNode()
                    .config[SemanticsProperties.Text].joinToString { it.text }
                val distance = Regex("\\d+").find(progress)!!.value.toInt()
                fun lane() = Regex("\\d+").find(
                    compose.onNodeWithTag("race.track").fetchSemanticsNode()
                        .config[SemanticsProperties.StateDescription]
                )!!.value.toInt() - 1
                val currentLane = lane()
                val obstacle = track.obstacles.firstOrNull { it.distanceMeters > distance }
                if (obstacle != null && obstacle.distanceMeters - distance < 100 &&
                    obstacle.lane == currentLane
                ) {
                    val tag = if (currentLane == 2) "race.left" else "race.right"
                    ui.await {
                        SemanticsProperties.Disabled !in compose.onNodeWithTag(tag)
                            .fetchSemanticsNode().config
                    }
                    compose.onNodeWithTag(tag).performClick()
                    ui.await { ui.exists("screen.race.result") || lane() != currentLane }
                }
            } catch (ended: AssertionError) {
                if (!ui.exists("screen.race.result")) throw ended
            }
            SystemClock.sleep(250)
        }
        ui.waitFor("screen.race.result")
        val finished = ui.saved()
        assertEquals(before.id, finished.id)
        assertEquals(before.vehicles.completed + 1, finished.vehicles.completed)
        val result = finished.vehicles.history.last()
        assertTrue(result.toString(), result.rewardMinor > 0)
        val newPrizes = ui.transactions().filter {
            it.category == TransactionCategory.RACE_PRIZE && it.id !in oldPrizes
        }
        assertEquals(1, newPrizes.size)
        assertEquals(result.rewardMinor, newPrizes.single().amountMinor)
        ui.screenshot("v23-race-result")
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.race.result")
        assertEquals(finished.vehicles, ui.saved().vehicles)
        assertEquals(
            newPrizes,
            ui.transactions().filter {
                it.category == TransactionCategory.RACE_PRIZE && it.id !in oldPrizes
            }
        )
    }
}
