package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.model.AccelerationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmoothRaceSteeringTest {
    @Test fun calibrationRequiresStableGravityAndNeutralBeforeSteering() {
        val control = SmoothRaceSteering()
        var time = 0L
        fun sample(x: Double = 0.0, rotation: Int = 0) = control.sample(
            AccelerationSample(x, 0.0, 9.80665, time.also { time += 100_000_000 }, rotation)
        )
        repeat(8) { assertNull(sample().target) }
        assertTrue(sample().canCalibrate)
        assertEquals(TiltCalibration(0.0, 0), control.calibrate())
        repeat(12) { assertNull(sample(-4.0).target) }
        repeat(12) { sample() }
        assertEquals(0.0, sample().target!!, 0.001)
        val first = sample(-3.5).target!!
        assertTrue(first in 0.0..0.8)
        repeat(15) { sample(-3.5) }
        assertTrue(sample(-3.5).target!! > 0.75)
        assertFalse(sample(rotation = 90).calibrated)
        assertNull(sample(rotation = 90).target)
    }

    @Test fun deadZoneRotationCoordinatesStaleSamplesAndGapsAreSafe() {
        val control = SmoothRaceSteering()
        control.configure(TiltCalibration(0.0, 90))
        var time = 0L
        fun send(y: Double) = control.sample(
            AccelerationSample(
                0.0,
                y,
                9.80665,
                time.also { time += 100_000_000 },
                90
            )
        )
        repeat(12) { send(0.1) }
        assertEquals(0.0, send(0.1).target!!, 0.0)
        repeat(15) { send(4.0) }
        assertTrue(send(4.0).target!! > 0.9)
        assertNull(control.sample(AccelerationSample(Double.NaN, 0.0, 9.8, time)).target)
        assertNull(control.sample(AccelerationSample(0.0, 0.0, 9.8, 0, 90)).target)
        time += 1_000_000_000
        assertNull(send(4.0).target)
        repeat(10) { assertNull(send(4.0).target) }
    }
}
