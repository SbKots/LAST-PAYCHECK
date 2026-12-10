package com.lastpaycheck.presentation.hardware

import com.lastpaycheck.domain.model.AccelerationSample
import com.lastpaycheck.domain.model.TiltDirection
import com.lastpaycheck.domain.usecase.InterpretTilt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MotionDiagnosticState(
    val enabled: Boolean = false,
    val available: Boolean = false,
    val sample: AccelerationSample? = null,
    val intervalNanos: Long = 0,
    val neutral: Double? = null,
    val neutralRotation: Int? = null,
    val tilt: Double = 0.0,
    val direction: TiltDirection = TiltDirection.NEUTRAL,
    val command: String = "—"
)

class MotionDiagnostics {
    private val mutable = MutableStateFlow(MotionDiagnosticState())
    val state = mutable.asStateFlow()
    private var previous = -1L
    private var published = -1L

    fun enable(enabled: Boolean, available: Boolean) {
        previous = -1
        published = -1
        mutable.value = MotionDiagnosticState(enabled = enabled, available = available)
    }

    fun sample(
        value: AccelerationSample,
        neutral: Double?,
        rotation: Int?,
        direction: TiltDirection? = null
    ) {
        if (!state.value.enabled) return
        val interval = if (previous < 0) 0 else value.timestampNanos - previous
        previous = value.timestampNanos
        if (published >= 0 && value.timestampNanos - published in 0..199_999_999) return
        published = value.timestampNanos
        val tilt = InterpretTilt.horizontal(value) -
            (neutral.takeIf { rotation == value.rotationDegrees } ?: 0.0)
        mutable.value = state.value.copy(
            sample = value, intervalNanos = interval, neutral = neutral, neutralRotation = rotation,
            tilt = tilt,
            direction = direction ?: when {
                tilt < -0.18 -> TiltDirection.LEFT
                tilt > 0.18 -> TiltDirection.RIGHT
                else -> TiltDirection.NEUTRAL
            }
        )
    }

    fun command(value: String) {
        if (state.value.enabled) mutable.value = state.value.copy(command = value)
    }
}
