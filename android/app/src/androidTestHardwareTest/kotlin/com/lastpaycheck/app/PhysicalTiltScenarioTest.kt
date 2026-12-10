package com.lastpaycheck.app

import android.content.pm.ActivityInfo
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameClock
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.Inventory
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.presentation.R as PresentationR
import com.lastpaycheck.presentation.hardware.MotionStatus
import com.lastpaycheck.presentation.hardware.RaceTiltViewModel
import com.lastpaycheck.presentation.hardware.WorkTiltViewModel
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement

class PhysicalTiltScenarioTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule val rules: TestRule = RuleChain.outerRule(
        TestRule { base, _ ->
            object : Statement() {
                override fun evaluate() {
                    assumeTrue(
                        InstrumentationRegistry.getArguments().getString("physicalTilt") == "true"
                    )
                    check(context.packageName == "com.lastpaycheck.hardwaretest")
                    initializeEmptyTestInstallation()
                    base.evaluate()
                }
            }
        }
    ).around(compose)

    private fun initializeEmptyTestInstallation() = runBlocking {
        val sessions = LocalPersistence(context).sessions
        when (val loaded = sessions.load(CheckpointChoice.LATEST)) {
            is DomainResult.Success -> check(loaded.value.id.startsWith("physical-tilt-qa-"))
            is DomainResult.Failure -> {
                check(loaded.error == GameError.NoSession)
                val catalog = (TrainingGameCatalogRepository().get() as DomainResult.Success).value
                val cars = (DemoVehicleCatalogRepository().get() as DomainResult.Success).value
                val car = OwnedVehicle(cars.vehicles.first())
                val session = GameSession(
                    "physical-tilt-qa-${UUID.randomUUID()}",
                    catalog.version,
                    PlayerState(100_000, Needs.of(100, 100, 100, 100), catalog.jobs.first().id),
                    catalog.scenarios.first(),
                    catalog.initial.dailyRentMinor,
                    clock = GameClock(pauseReasons = setOf(PauseReason.MANUAL)),
                    inventory = Inventory(mapOf("meal" to 3)),
                    vehicles = VehicleProgress(listOf(car), car.definition.id)
                )
                check(sessions.replace(null, session) is DomainResult.Success)
            }
        }
    }

    private fun request(text: String) {
        Log.i("LP_MOTION_SCENARIO", "REQUEST $text")
        compose.activityRule.scenario.onActivity {
            it.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val root = it.findViewById<android.widget.FrameLayout>(android.R.id.content)
            val banner = root.findViewWithTag<android.widget.TextView>("tilt-test-instruction")
                ?: android.widget.TextView(it).apply {
                    tag = "tilt-test-instruction"
                    textSize = 20f
                    setTextColor(android.graphics.Color.BLACK)
                    setBackgroundColor(android.graphics.Color.rgb(255, 220, 100))
                    setPadding(12, 12, 12, 12)
                    root.addView(
                        this,
                        android.widget.FrameLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            android.view.Gravity.TOP
                        )
                    )
                }
            banner.text = text
            Toast.makeText(it, text, Toast.LENGTH_LONG).show()
        }
    }

    private fun await(condition: () -> Boolean) {
        compose.waitUntil(90_000, condition)
    }

    private fun confirm(id: Int) {
        compose.onNode(
            hasText(context.getString(id)) and hasClickAction() and hasAnyAncestor(isDialog())
        ).performClick()
    }

    @Test fun warehouseUsesRealGesturesWithoutRepeatingAHeldTilt() {
        val ui = HardwareScenarioUi(compose)
        ui.openExistingOrFirstGame()
        WorkTestPreparation(ui).prepare()
        if (InstrumentationRegistry.getArguments().getString("waitForUser") == "true") {
            compose.onNodeWithContentDescription(
                context.getString(PresentationR.string.game_apartment_actions)
            ).performClick()
            compose.onNodeWithText(
                context.getString(PresentationR.string.game_pause)
            ).performClick()
            ui.await { ui.saved().clock.isPaused }
            val token = UUID.randomUUID().toString()
            val ready = File(context.filesDir, "physical-tilt-ready.txt")
            request("Проверка готова и стоит на паузе. Ждите команды в чате.")
            File(context.filesDir, "physical-tilt-request.txt").writeText(token)
            compose.waitUntil(300_000) { ready.exists() && ready.readText().trim() == token }
            ui.click("pause.resume")
            ui.await { !ui.saved().clock.isPaused }
        }
        ui.click("tab.${PresentationR.string.game_work_section}")
        ui.waitFor("screen.work")
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        if (ui.saved().activeActivity !is WorkShift) {
            compose.onNodeWithText(context.getString(PresentationR.string.game_warehouse_helper))
                .performScrollTo().performClick()
            compose.onNodeWithText(context.getString(PresentationR.string.game_start_shift))
                .performClick()
        }
        ui.waitFor("work.box")
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        lateinit var model: WorkTiltViewModel
        compose.activityRule.scenario.onActivity {
            model = ViewModelProvider(it)[WorkTiltViewModel::class.java]
        }
        ui.click("work.mode.TILT")
        compose.activityRule.scenario.onActivity { model.debug(true) }
        request("Держите телефон ровно: калибровка склада")
        await { model.state.value.canCalibrate }
        ui.click("work.tilt.calibrate")
        fun ready() = model.state.value.armed && ui.saved().let {
            it.clock.gameMillis >= (it.activeActivity as WorkShift).boxReadyAtGameMillis
        }
        await(::ready)
        val before = (ui.saved().activeActivity as WorkShift).processedBoxIds.size
        request("Наклоните телефон ВЛЕВО и удерживайте")
        await { (ui.saved().activeActivity as WorkShift).processedBoxIds.size > before }
        assertEquals("sort:FOOD", model.diagnostics.state.value.command)
        SystemClock.sleep(1500)
        assertEquals(before + 1, (ui.saved().activeActivity as WorkShift).processedBoxIds.size)
        ui.screenshot("physical-work-left")
        request("Верните телефон в НЕЙТРАЛЬ")
        await(::ready)
        request("Наклоните телефон ВПРАВО")
        await { (ui.saved().activeActivity as WorkShift).processedBoxIds.size > before + 1 }
        assertEquals("sort:GENERAL", model.diagnostics.state.value.command)
        ui.screenshot("physical-work-right")
        request("Верните телефон в НЕЙТРАЛЬ для зоны B")
        await(::ready)
        ui.click("work.tilt.center")
        await { (ui.saved().activeActivity as WorkShift).processedBoxIds.size > before + 2 }
        assertEquals("sort:FRAGILE", model.diagnostics.state.value.command)
        File(context.getExternalFilesDir(null), "v22-physical-work-check.txt").writeText(
            "PASS real left/right; held tilt once; neutral confirmed B; processed=${before + 3}"
        )
        Log.i("LP_MOTION_SCENARIO", "PASS warehouse A/C/B processed=${before + 3}")
        compose.onNodeWithText(context.getString(PresentationR.string.game_finish_shift))
            .performScrollTo().performClick()
        confirm(PresentationR.string.game_finish_shift)
        ui.await { ui.saved().activeActivity == null }
        request("Склад проверен")
    }

    @Test fun raceUsesRealTiltAndChangesContinuousVehiclePosition() {
        val ui = HardwareScenarioUi(compose)
        ui.openExistingOrFirstGame()
        check(ui.saved().activeActivity == null)
        ui.click("home.city")
        ui.waitFor("screen.city")
        ui.click("city.${PresentationR.string.city_garage}")
        ui.waitFor("garage.races")
        ui.click("garage.races")
        ui.waitFor("race.prepare.night-standard")
        ui.click("race.prepare.night-standard")
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        ui.click("race.start")
        ui.waitFor("race.pause")
        ui.click("race.mode.true")
        lateinit var model: RaceTiltViewModel
        compose.activityRule.scenario.onActivity {
            model = ViewModelProvider(it)[RaceTiltViewModel::class.java]
            model.debug(true)
        }
        request("Гонка: держите телефон ровно")
        await { model.state.value.reading.canCalibrate }
        ui.click("race.tilt.calibrate")
        await { model.state.value.reading.armed }
        request("Гонка: наклоните ВЛЕВО")
        await { (ui.saved().vehicles.race?.position ?: 1.0) < 0.6 }
        val left = checkNotNull(ui.saved().vehicles.race)
        assertTrue(left.targetPosition < 0.6)
        Log.i(
            "LP_MOTION_SCENARIO",
            "race LEFT position=${left.position} target=${left.targetPosition}"
        )
        ui.screenshot("physical-race-left")
        request("Гонка: наклоните ВПРАВО")
        await { (ui.saved().vehicles.race?.position ?: 1.0) > 1.4 }
        val right = checkNotNull(ui.saved().vehicles.race)
        assertTrue(right.targetPosition > 1.4)
        Log.i("LP_MOTION_SCENARIO", "PASS race RIGHT position=${right.position}")
        ui.click("race.pause")
        ui.screenshot("physical-race-right")
        request("Гонка проверена: игра на паузе")
    }

    @Test fun pausedRaceSurvivesRecreationRotationAndBackgroundWithoutAListener() {
        val ui = HardwareScenarioUi(compose)
        ui.waitFor("start.continue")
        ui.click("start.continue")
        ui.waitFor("race.pause")
        val before = ui.saved()
        check(before.clock.isPaused)
        checkNotNull(before.vehicles.race)
        compose.activityRule.scenario.recreate()
        ui.waitFor("race.pause")
        listOf(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        ).forEach { orientation ->
            compose.activityRule.scenario.onActivity { it.requestedOrientation = orientation }
            val expected = if (orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
            } else {
                android.content.res.Configuration.ORIENTATION_PORTRAIT
            }
            await { compose.activity.resources.configuration.orientation == expected }
            ui.waitFor("race.pause")
            assertEquals(before.vehicles, ui.saved().vehicles)
            compose.activityRule.scenario.onActivity {
                assertEquals(
                    MotionStatus.STOPPED,
                    ViewModelProvider(it)[RaceTiltViewModel::class.java].state.value.motion
                )
            }
            ui.screenshot("physical-race-orientation-$expected")
        }
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        assertEquals(before.vehicles, ui.saved().vehicles)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        ui.waitFor("race.pause")
        assertEquals(before.vehicles, ui.saved().vehicles)
        Log.i(
            "LP_MOTION_SCENARIO",
            "PASS paused recreation/rotation/background; position preserved"
        )
    }

    @Test fun landscapeRaceRemapsRealSensorAxesAndRecalibrates() {
        val ui = HardwareScenarioUi(compose)
        ui.waitFor("start.continue")
        ui.click("start.continue")
        ui.waitFor("race.pause")
        check(ui.saved().clock.isPaused)
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        await {
            compose.activity.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        request("Поверните телефон ГОРИЗОНТАЛЬНО и держите ровно")
        SystemClock.sleep(5000)
        ui.click("race.pause")
        lateinit var model: RaceTiltViewModel
        compose.activityRule.scenario.onActivity {
            model = ViewModelProvider(it)[RaceTiltViewModel::class.java]
            model.debug(true)
        }
        await { model.state.value.reading.canCalibrate }
        ui.click("race.tilt.calibrate")
        await { model.state.value.reading.armed }
        val rotation = checkNotNull(model.diagnostics.state.value.sample).rotationDegrees
        assertTrue(rotation == 90 || rotation == 270)
        request("Горизонтально: наклоните ВЛЕВО")
        await { (ui.saved().vehicles.race?.position ?: 1.0) < 0.6 }
        val left = checkNotNull(ui.saved().vehicles.race)
        assertTrue(left.targetPosition < 0.6)
        Log.i("LP_MOTION_SCENARIO", "landscape LEFT rotation=$rotation position=${left.position}")
        ui.screenshot("physical-race-landscape-left")
        request("Горизонтально: наклоните ВПРАВО")
        await { (ui.saved().vehicles.race?.position ?: 1.0) > 1.4 }
        val right = checkNotNull(ui.saved().vehicles.race)
        assertTrue(right.targetPosition > 1.4)
        Log.i("LP_MOTION_SCENARIO", "PASS landscape RIGHT position=${right.position}")
        ui.click("race.pause")
        ui.screenshot("physical-race-landscape-right")
        request("Горизонтальное управление проверено")
    }
}
