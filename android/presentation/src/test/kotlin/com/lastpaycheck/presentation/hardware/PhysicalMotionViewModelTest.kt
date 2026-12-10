package com.lastpaycheck.presentation.hardware

import androidx.lifecycle.viewModelScope
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.ControlMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhysicalMotionViewModelTest {
    @Test fun physicalCadenceCalibratesBothGamesAndSurvivesPauseAndRecreation() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val workSource = FakeMotionSensorSource()
        val raceSource = FakeMotionSensorSource()
        val settings = HardwareSettingsFake()
        val work = WorkTiltViewModel(workSource, settings)
        val race = RaceTiltViewModel(raceSource, settings)
        val placements = mutableListOf<TiltPlacement>()
        val steering = mutableListOf<RaceTiltCommand>()
        var time = 0L
        fun send(x: Double, count: Int) {
            repeat(count) {
                time += 49_631_250
                workSource.sample(x, 0.76, 9.5, time)
                raceSource.sample(x, 0.76, 9.5, time)
                runCurrent()
            }
        }
        try {
            backgroundScope.launch { work.placements.collect { placements += it } }
            backgroundScope.launch { race.commands.collect { steering += it } }
            runCurrent()
            work.scene(true, "shift", "box", true)
            race.scene(true, "race")
            work.mode(ControlMode.TILT)
            runCurrent()
            race.mode(true)
            runCurrent()
            send(0.55, 30)
            assertTrue(work.state.value.canCalibrate)
            assertTrue(race.state.value.reading.canCalibrate)
            work.calibrate()
            runCurrent()
            send(0.55, 30)
            send(4.5, 80)
            assertEquals(listOf(BoxCategory.FOOD), placements.map { it.zone })
            assertTrue(steering.any { it.target < -0.8 })
            val old = steering.last()
            work.scene(false, "shift", "box", false)
            race.scene(false, "race")
            runCurrent()
            assertFalse(workSource.active)
            assertFalse(raceSource.active)
            assertFalse(race.accept(old))
            work.scene(true, "shift", "box", true)
            race.scene(true, "race")
            runCurrent()
            val count = steering.size
            send(-4.0, 40)
            assertEquals(count, steering.size)
            assertEquals(1, placements.size)
            send(0.55, 40)
            send(-4.0, 60)
            assertTrue(steering.any { it.target > 0.8 })
            assertEquals(BoxCategory.GENERAL, placements.last().zone)
            race.viewModelScope.cancel()
            runCurrent()
            val recreated = RaceTiltViewModel(raceSource, settings)
            try {
                runCurrent()
                recreated.scene(true, "race")
                runCurrent()
                send(-4.0, 40)
                assertFalse(recreated.state.value.reading.armed)
                send(0.55, 40)
                assertTrue(recreated.state.value.reading.armed)
                assertTrue(recreated.state.value.reading.calibrated)
            } finally {
                recreated.viewModelScope.cancel()
            }
        } finally {
            work.viewModelScope.cancel()
            race.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun absentRaceSensorFallsBackWithoutRepeatedSubscriptions() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val source = FakeMotionSensorSource(available = false)
        val race = RaceTiltViewModel(source, HardwareSettingsFake())
        try {
            runCurrent()
            race.mode(true)
            runCurrent()
            repeat(30) { race.scene(true, "race") }
            runCurrent()
            assertEquals(MotionStatus.UNAVAILABLE, race.state.value.motion)
            assertEquals(0, source.observations)
            race.mode(false)
            runCurrent()
            assertFalse(race.state.value.enabled)
        } finally {
            race.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
