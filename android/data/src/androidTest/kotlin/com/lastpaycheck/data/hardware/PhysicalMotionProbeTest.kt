package com.lastpaycheck.data.hardware

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.domain.model.MotionEvent
import com.lastpaycheck.domain.usecase.TiltSortingGesture
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test

class PhysicalMotionProbeTest {
    @Test fun realSourceDeliversMonotonicSamplesAndReleasesListener() = runBlocking {
        val source = AndroidMotionSensorSource(
            InstrumentationRegistry.getInstrumentation().targetContext
        )
        if (!source.available) return@runBlocking
        val gesture = TiltSortingGesture()
        var first = -1L
        var previous = -1L
        var count = 0
        var started = false
        var stable = false
        withTimeout(12_000) {
            source.observe().takeWhile { event ->
                when (event) {
                    MotionEvent.Started -> started = true
                    is MotionEvent.Sample -> {
                        val value = event.value
                        assertTrue(value.timestampNanos > previous)
                        if (first < 0) first = value.timestampNanos
                        val reading = gesture.sample(value, false)
                        stable = stable || reading.canCalibrate
                        Log.i(
                            "LP_MOTION_PROBE",
                            "xyz=${value.x},${value.y},${value.z} t=${value.timestampNanos} " +
                                "dt=${value.timestampNanos - previous} " +
                                "rotation=${value.rotationDegrees} " +
                                "canCalibrate=${reading.canCalibrate}"
                        )
                        previous = value.timestampNanos
                        count++
                    }
                    else -> error("Sensor failed: $event")
                }
                previous < 0 || previous - first < 5_000_000_000
            }.collect { }
        }
        Log.i("LP_MOTION_PROBE", "started=$started samples=$count stableWindow=$stable")
        assertTrue(started)
        assertTrue(count >= 20)
    }
}
