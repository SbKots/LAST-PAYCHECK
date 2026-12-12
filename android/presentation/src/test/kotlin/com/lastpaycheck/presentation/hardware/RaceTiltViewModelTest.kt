package com.lastpaycheck.presentation.hardware

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RaceTiltViewModelTest {
    @Test fun calibratedStreamIsThrottledAndBackgroundInvalidatesItsLease() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val source = FakeMotionSensorSource()
        val model = RaceTiltViewModel(source, HardwareSettingsFake())
        var time = 0L
        fun send(x: Double = 0.0, rotation: Int = 0, count: Int = 12) {
            repeat(count) {
                source.sample(
                    x,
                    0.0,
                    9.80665,
                    time.also { time += 100_000_000 },
                    rotation
                )
            }
        }
        val commands = mutableListOf<RaceTiltCommand>()
        try {
            backgroundScope.launch { model.commands.collect { commands += it } }
            runCurrent()
            model.scene(true, "race")
            runCurrent()
            assertFalse(source.active)
            model.mode(true)
            runCurrent()
            send()
            runCurrent()
            assertTrue(model.state.value.reading.canCalibrate)
            model.calibrate()
            runCurrent()
            send()
            runCurrent()
            send(-4.0)
            runCurrent()
            assertTrue(commands.any { it.target > 0.5 })
            assertTrue(commands.size < 20)
            val old = commands.last()
            assertTrue(model.accept(old))
            model.scene(false, "race")
            runCurrent()
            assertFalse(source.active)
            assertFalse(model.accept(old))
            model.scene(true, "race")
            runCurrent()
            commands.clear()
            send(-4.0)
            runCurrent()
            assertTrue(commands.isEmpty())
            send(rotation = 90)
            runCurrent()
            assertFalse(model.state.value.reading.calibrated)
            model.mode(false)
            runCurrent()
            assertFalse(source.active)
        } finally {
            model.viewModelScope.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
