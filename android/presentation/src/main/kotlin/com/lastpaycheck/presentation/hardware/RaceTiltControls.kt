package com.lastpaycheck.presentation.hardware

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.theme.LpSpacing

@Composable
internal fun RaceTiltControls(
    model: RaceTiltViewModel,
    raceId: String,
    enabled: Boolean,
    position: Double,
    targetPosition: Double,
    onSteer: (Double) -> Unit
) {
    val owner = LocalLifecycleOwner.current
    val state by model.state.collectAsStateWithLifecycle()
    val latestRace by rememberUpdatedState(raceId)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestSteer by rememberUpdatedState(onSteer)
    fun update() = model.scene(
        owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && latestEnabled,
        latestRace
    )
    SideEffect { update() }
    DisposableEffect(owner, model) {
        val observer = LifecycleEventObserver { _, _ -> update() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            model.scene(false, latestRace)
        }
    }
    LaunchedEffect(owner, model) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            model.commands.collect { if (model.accept(it)) latestSteer(it.target) }
        }
    }
    MotionDiagnosticPanel(
        model.diagnostics,
        state.motion,
        "race calibrated=${state.reading.calibrated} canCalibrate=${state.reading.canCalibrate} " +
            "armed=${state.reading.armed} target=${state.reading.target}",
        "position=$position targetPosition=$targetPosition",
        model::debug
    )
    Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.sm)) {
        listOf(false, true).forEach { tilt ->
            LpButton(
                stringResource(if (tilt) R.string.tilt_mode else R.string.tilt_touch),
                { model.mode(tilt) },
                Modifier.weight(1f).testTag("race.mode.$tilt"),
                if (state.enabled == tilt) LpButtonStyle.Primary else LpButtonStyle.Secondary,
                !state.saving
            )
        }
    }
    if (state.settingsError) LpCaption(stringResource(R.string.tilt_settings_error))
    if (state.enabled) {
        LpCaption(
            stringResource(
                when {
                    state.motion == MotionStatus.UNAVAILABLE -> R.string.tilt_no_sensor
                    state.motion == MotionStatus.ERROR -> R.string.tilt_error
                    !enabled -> R.string.tilt_inactive
                    !state.reading.calibrated -> R.string.tilt_calibrate_hint
                    !state.reading.armed -> R.string.tilt_return_neutral
                    else -> R.string.race_smooth_hint
                }
            ),
            Modifier.testTag("race.tilt.status")
        )
        LpButton(
            stringResource(R.string.tilt_calibrate),
            model::calibrate,
            Modifier.fillMaxWidth().testTag("race.tilt.calibrate"),
            enabled = enabled && state.reading.canCalibrate && !state.saving
        )
    }
}
