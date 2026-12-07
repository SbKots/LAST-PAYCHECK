package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.model.AccelerationSample
import kotlin.math.abs
import kotlin.math.sign

data class RaceSteeringReading(
    val calibrated: Boolean = false,
    val canCalibrate: Boolean = false,
    val armed: Boolean = false,
    val target: Double? = null
)

class SmoothRaceSteering {
    private val calibrationGate = TiltSortingGesture()
    private var calibration: TiltCalibration? = null
    private var timestamp = -1L
    private var filtered = 0.0
    private var neutralSince = -1L
    private var armed = false

    fun configure(value: TiltCalibration?) {
        calibration = value
        calibrationGate.configure(value)
        timestamp = -1
        filtered = 0.0
        neutralSince = -1
        armed = false
    }

    fun calibrate(): TiltCalibration? = calibrationGate.calibrate()?.also(::configure)

    fun sample(sample: AccelerationSample): RaceSteeringReading {
        if (!sample.x.isFinite() || !sample.y.isFinite() || !sample.z.isFinite() ||
            sample.timestampNanos < 0 || sample.timestampNanos <= timestamp ||
            sample.rotationDegrees !in listOf(0, 90, 180, 270)
        ) {
            return RaceSteeringReading()
        }
        val gate = calibrationGate.sample(sample, false)
        val gap = if (timestamp < 0) 0.0 else (sample.timestampNanos - timestamp) / 1_000_000.0
        timestamp = sample.timestampNanos
        if (gap > 500 || !gate.calibrated ||
            sample.x * sample.x + sample.y * sample.y + sample.z * sample.z !in 49.0..169.0
        ) {
            filtered = 0.0
            neutralSince = -1
            armed = false
            return RaceSteeringReading(gate.calibrated, gate.canCalibrate)
        }
        val raw = (InterpretTilt.horizontal(sample) - (calibration?.horizontal ?: 0.0))
            .coerceIn(-1.0, 1.0)
        filtered += (raw - filtered) * gap / (180 + gap)
        if (!armed) {
            if (abs(raw) <= 0.08) {
                if (neutralSince < 0) neutralSince = timestamp
                armed = timestamp - neutralSince >= 250_000_000
            } else {
                neutralSince = -1
            }
        }
        val target = if (abs(filtered) <= 0.08) {
            0.0
        } else {
            sign(filtered) * ((abs(filtered) - 0.08) / 0.32).coerceIn(0.0, 1.0)
        }
        return RaceSteeringReading(true, gate.canCalibrate, armed, target.takeIf { armed })
    }
}
