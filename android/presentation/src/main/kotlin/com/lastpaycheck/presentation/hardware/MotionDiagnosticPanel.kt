package com.lastpaycheck.presentation.hardware

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal val LocalMotionDiagnosticsAvailable = staticCompositionLocalOf { true }

@Composable
internal fun MotionDiagnosticPanel(
    diagnostics: MotionDiagnostics,
    status: MotionStatus,
    pipeline: String,
    feedback: String,
    onEnabled: (Boolean) -> Unit
) {
    if (!LocalMotionDiagnosticsAvailable.current) return
    val state by diagnostics.state.collectAsStateWithLifecycle()
    LpButton(
        stringResource(
            if (state.enabled) R.string.motion_debug_hide else R.string.motion_debug_show
        ),
        { onEnabled(!state.enabled) },
        Modifier.testTag("motion.debug.toggle"),
        LpButtonStyle.Secondary
    )
    if (!state.enabled) return
    val sample = state.sample
    val details = String.format(
        Locale.ROOT,
        "sensor=%s subscription=%s\nX=%.3f Y=%.3f Z=%.3f\nt=%d ns Δt=%.1f ms rotation=%d°\n" +
            "neutral=%s@%s° tilt=%.3f direction=%s\ncommand=%s\n%s\n%s",
        state.available,
        status,
        sample?.x ?: 0.0,
        sample?.y ?: 0.0,
        sample?.z ?: 0.0,
        sample?.timestampNanos ?: 0,
        state.intervalNanos / 1_000_000.0,
        sample?.rotationDegrees ?: 0,
        state.neutral,
        state.neutralRotation,
        state.tilt,
        state.direction,
        state.command,
        pipeline,
        feedback
    )
    LpCaption(details, Modifier.testTag("motion.debug.values"))
    val latest by rememberUpdatedState(details)
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                Log.i("LP_MOTION", latest.replace('\n', ' '))
                delay(500)
            }
        }
    }
}
