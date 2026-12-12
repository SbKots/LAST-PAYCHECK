package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.model.AccelerationSample
import com.lastpaycheck.domain.model.BoxCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhysicalTiltCadenceTest {
    @Test fun physicalCadenceAndLegacyDecimationBothAllowStableCalibration() {
        listOf(49_631_250L, 148_893_750L, 250_000_000L).forEach { period ->
            val work = TiltSortingGesture()
            val race = SmoothRaceSteering()
            var stableWork = false
            var stableRace = false
            repeat(60) {
                val value = AccelerationSample(0.55, 0.76, 9.5, it * period)
                stableWork = work.sample(value, false).canCalibrate || stableWork
                stableRace = race.sample(value).canCalibrate || stableRace
            }
            assertTrue("warehouse period=$period", stableWork)
            assertTrue("race period=$period", stableRace)
            assertNotNull(work.calibrate())
            assertNotNull(race.calibrate())
        }
    }

    @Test fun sparseOrUnstableSamplesCannotCalibrate() {
        val work = TiltSortingGesture()
        repeat(30) {
            assertFalse(
                work.sample(
                    AccelerationSample(0.0, 0.0, 9.8, it * 501_000_000L),
                    false
                ).canCalibrate
            )
        }
        work.reset()
        repeat(40) {
            assertFalse(
                work.sample(
                    AccelerationSample(if (it % 2 == 0) 0.0 else 4.0, 0.0, 9.8, it * 49_631_250L),
                    false
                )
                    .canCalibrate
            )
        }
        assertNull(work.calibrate())
    }

    @Test fun physicalCadenceSortsOnceAndRequiresNeutralBeforeOppositeZone() {
        val work = TiltSortingGesture()
        work.configure(TiltCalibration(-0.55 / 9.80665, 0))
        var time = 0L
        fun send(x: Double, count: Int) = List(count) {
            work.sample(
                AccelerationSample(x, 0.76, 9.5, time.also { time += 49_631_250 }),
                true
            ).zone
        }.filterNotNull()
        assertTrue(send(0.55, 30).isEmpty())
        assertEquals(listOf(BoxCategory.FOOD), send(4.5, 120))
        assertTrue(send(-4.0, 80).isEmpty())
        assertTrue(send(0.55, 40).isEmpty())
        assertEquals(listOf(BoxCategory.GENERAL), send(-4.0, 120))
        send(0.55, 40)
        assertEquals(BoxCategory.FRAGILE, work.confirmCenter(true))
        assertNull(work.confirmCenter(true))
    }

    @Test fun smoothSteeringHandlesEveryDisplayRotationAndContinuousPositions() {
        listOf(0, 90, 180, 270).forEach { rotation ->
            val race = SmoothRaceSteering()
            race.configure(TiltCalibration(0.0, rotation))
            var time = 0L
            fun send(screenX: Double): RaceSteeringReading {
                val (x, y) = when (rotation) {
                    90 -> 0.0 to -screenX
                    180 -> -screenX to 0.0
                    270 -> 0.0 to screenX
                    else -> screenX to 0.0
                }
                return race.sample(
                    AccelerationSample(x, y, 9.5, time.also { time += 49_631_250 }, rotation)
                )
            }
            repeat(30) { send(0.0) }
            repeat(20) { assertEquals(0.0, send(0.2).target!!, 0.0) }
            val targets = List(25) { send(4.0).target!! }
            assertTrue(targets.first() in -0.5..0.0)
            assertTrue(targets.any { it in -0.9..-0.1 })
            assertTrue(targets.zipWithNext().all { (a, b) -> b <= a })
            assertTrue(targets.last() < -0.95)
            val right = List(40) { send(-4.0).target!! }
            assertTrue(right.last() > 0.95)
            assertTrue(right.all { it in -1.0..1.0 })
            repeat(40) { send(0.0) }
            assertEquals(0.0, send(0.0).target!!, 0.0)
        }
    }
}
