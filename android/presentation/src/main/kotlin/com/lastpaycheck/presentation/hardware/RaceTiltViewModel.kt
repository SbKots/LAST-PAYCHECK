package com.lastpaycheck.presentation.hardware

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSettings
import com.lastpaycheck.domain.model.MotionEvent
import com.lastpaycheck.domain.model.TiltDirection
import com.lastpaycheck.domain.repository.MotionSensorSource
import com.lastpaycheck.domain.repository.SettingsRepository
import com.lastpaycheck.domain.usecase.RaceSteeringReading
import com.lastpaycheck.domain.usecase.SmoothRaceSteering
import com.lastpaycheck.domain.usecase.TiltCalibration
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RaceTiltState(
    val enabled: Boolean = false,
    val saving: Boolean = true,
    val motion: MotionStatus = MotionStatus.STOPPED,
    val reading: RaceSteeringReading = RaceSteeringReading(),
    val settingsError: Boolean = false
)

data class RaceTiltCommand(val raceId: String, val target: Double, val lease: Long)

@HiltViewModel
class RaceTiltViewModel @Inject constructor(
    private val source: MotionSensorSource,
    private val settings: SettingsRepository
) : ViewModel() {
    private val mutable = MutableStateFlow(RaceTiltState())
    val state = mutable.asStateFlow()
    private val events = MutableSharedFlow<RaceTiltCommand>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val commands = events.asSharedFlow()
    val diagnostics = MotionDiagnostics()
    fun debug(enabled: Boolean) = diagnostics.enable(enabled, source.available)
    private val steering = SmoothRaceSteering()
    private var preferences: GameSettings? = null
    private var collecting: Job? = null
    private var saving: Job? = null
    private var active = false
    private var race = ""
    private var lease = 0L
    private var blocked = false
    private var lastTarget: Double? = null
    private var lastEmit = -1L

    init {
        viewModelScope.launch {
            settings.observe().collect { result ->
                if (result is DomainResult.Success) {
                    if (preferences != result.value) stop()
                    preferences = result.value
                    mutable.value = state.value.copy(
                        enabled = result.value.raceTilt, saving = false, settingsError = false
                    )
                    start()
                } else {
                    stop()
                    mutable.value = state.value.copy(
                        enabled = false, saving = false, settingsError = true
                    )
                }
            }
        }
    }

    fun scene(visible: Boolean, raceId: String) {
        if (active != visible || race != raceId) stop()
        active = visible
        race = raceId
        start()
    }

    fun mode(tilt: Boolean) {
        preferences?.let { save(it.copy(raceTilt = tilt)) }
    }

    fun calibrate() {
        if (!active) return
        val value = steering.calibrate() ?: return
        preferences?.let {
            save(
                it.copy(calibration = value.horizontal, calibrationRotation = value.rotationDegrees)
            )
        }
    }

    fun accept(command: RaceTiltCommand): Boolean {
        val accepted = active && state.value.enabled && !state.value.saving &&
            command.raceId == race && command.lease == lease
        if (accepted) diagnostics.command("steer:${command.target}")
        return accepted
    }

    private fun save(value: GameSettings) {
        if (saving?.isActive == true) return
        stop()
        mutable.value = state.value.copy(saving = true)
        saving = viewModelScope.launch {
            when (val result = settings.update(value)) {
                is DomainResult.Success -> {
                    preferences = result.value
                    mutable.value = state.value.copy(enabled = value.raceTilt, saving = false)
                    start()
                }
                is DomainResult.Failure -> mutable.value = state.value.copy(
                    enabled = false, saving = false, settingsError = true
                )
            }
        }
    }

    private fun start() {
        if (!active || race.isBlank() || !state.value.enabled || state.value.saving ||
            collecting?.isActive == true || blocked
        ) {
            return
        }
        if (!source.available) {
            blocked = true
            mutable.value = state.value.copy(motion = MotionStatus.UNAVAILABLE)
            return
        }
        val prefs = preferences ?: return
        steering.configure(
            prefs.calibrationRotation?.let { TiltCalibration(prefs.calibration, it) }
        )
        val token = lease
        collecting = viewModelScope.launch {
            try {
                source.observe().collect { event ->
                    if (lease != token || !active) return@collect
                    when (event) {
                        MotionEvent.Started -> mutable.value = state.value.copy(
                            motion = MotionStatus.ACTIVE
                        )
                        MotionEvent.Unavailable -> fail(MotionStatus.UNAVAILABLE)
                        MotionEvent.Failure -> fail(MotionStatus.ERROR)
                        is MotionEvent.Sample -> {
                            val reading = steering.sample(event.value)
                            diagnostics.sample(
                                event.value, prefs.calibration, prefs.calibrationRotation,
                                when {
                                    (reading.target ?: 0.0) < 0 -> TiltDirection.LEFT
                                    (reading.target ?: 0.0) > 0 -> TiltDirection.RIGHT
                                    else -> TiltDirection.NEUTRAL
                                }
                            )
                            mutable.value = state.value.copy(reading = reading)
                            val target = reading.target
                            val now = event.value.timestampNanos
                            if (target != null &&
                                (
                                    lastTarget == null ||
                                        abs(target - checkNotNull(lastTarget)) >= 0.04 ||
                                        now - lastEmit >= 500_000_000
                                    ) &&
                                (lastEmit < 0 || now - lastEmit >= 50_000_000)
                            ) {
                                lastTarget = target
                                lastEmit = now
                                events.tryEmit(RaceTiltCommand(race, target, lease))
                            }
                        }
                    }
                }
                if (token == lease) fail(MotionStatus.ERROR)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (token == lease) fail(MotionStatus.ERROR)
            }
        }
    }

    private fun fail(status: MotionStatus) {
        blocked = true
        collecting?.cancel()
        mutable.value = state.value.copy(motion = status, reading = RaceSteeringReading())
    }

    private fun stop() {
        lease++
        collecting?.cancel()
        collecting = null
        blocked = false
        lastTarget = null
        lastEmit = -1
        steering.configure(null)
        mutable.value = state.value.copy(
            motion = MotionStatus.STOPPED, reading = RaceSteeringReading()
        )
    }
}
