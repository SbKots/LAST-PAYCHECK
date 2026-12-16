package com.lastpaycheck.presentation.hardware

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.domain.model.AccelerationSample
import com.lastpaycheck.domain.model.CameraResult
import com.lastpaycheck.domain.model.PreparedSortDirection
import com.lastpaycheck.domain.model.TiltDirection
import com.lastpaycheck.domain.model.TiltReading
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.game.UiGameFixture
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HardwareScreenContractTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val model = mockk<HardwareViewModel>(relaxed = true)
    private val state = MutableStateFlow(HardwareUiState())

    @Test fun releaseHidesDiagnosticsWithoutDisablingHardwareControls() {
        every { model.state } returns state
        state.value = HardwareUiState(cameraAvailable = true)
        val diagnostics = MotionDiagnostics().apply { enable(true, true) }
        compose.setContent {
            LastPaycheckTheme {
                CompositionLocalProvider(LocalMotionDiagnosticsAvailable provides false) {
                    HardwareScreen(UiGameFixture.session, model, diagnosticsAvailable = false) {}
                    MotionDiagnosticPanel(diagnostics, MotionStatus.ACTIVE, "QA", "") {
                        error("Release diagnostics must not be interactive")
                    }
                }
            }
        }
        compose.onNodeWithTag("hardware.diagnostics").assertDoesNotExist()
        compose.onNodeWithTag("hardware.axes").assertDoesNotExist()
        compose.onNodeWithTag("motion.debug.toggle").assertDoesNotExist()
        compose.onNodeWithTag("motion.debug.values").assertDoesNotExist()
        compose.onNodeWithTag("hardware.motion.toggle").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("hardware.camera.permission").performScrollTo().assertIsDisplayed()
        verify(exactly = 0) { model.enableMotion() }
        verify(exactly = 0) { model.capture() }
    }

    @Test fun motionStatusAndDiagnosticAxesReflectSourceAndToggleSendsOneCommand() {
        every { model.state } returns state
        compose.setContent { LastPaycheckTheme { HardwareScreen(UiGameFixture.session, model) {} } }
        val labels = mapOf(
            MotionStatus.STOPPED to R.string.hardware_stopped,
            MotionStatus.STARTING to R.string.hardware_starting,
            MotionStatus.ACTIVE to R.string.hardware_active,
            MotionStatus.UNAVAILABLE to R.string.hardware_no_sensor,
            MotionStatus.ERROR to R.string.hardware_sensor_error
        )
        for ((status, label) in labels) {
            compose.runOnIdle { state.value = state.value.copy(motionStatus = status) }
            compose.onNodeWithTag(
                "hardware.motion.status",
                true
            ).assertTextEquals(context.getString(label))
        }
        compose.runOnIdle { state.value = HardwareUiState() }
        compose.onNodeWithTag("hardware.motion.toggle").performScrollTo().performClick()
        verify(exactly = 1) { model.enableMotion() }
        val reading = TiltReading(AccelerationSample(1.0, 2.0, 9.0, 1000), 0.2, TiltDirection.RIGHT)
        compose.runOnIdle {
            state.value = state.value.copy(
                motionStatus = MotionStatus.ACTIVE, reading = reading,
                prepared = PreparedSortDirection(TiltDirection.RIGHT, 1)
            )
        }
        compose.onNodeWithTag("hardware.diagnostics").performScrollTo().performClick()
        compose.onNodeWithTag("hardware.axes", true).assertTextEquals(
            context.getString(R.string.hardware_axes, 1.0, 2.0, 9.0, 0)
        )
        compose.onNodeWithTag("hardware.motion.toggle").performScrollTo().performClick()
        verify(exactly = 1) { model.disableMotion() }
    }

    @Test fun pendingPermissionAndBusyCameraBlockDuplicateRequests() {
        every { model.state } returns state
        state.value = HardwareUiState(
            cameraAvailable = true,
            permission = CameraPermission.RATIONALE,
            permissionLoading = true
        )
        compose.setContent { LastPaycheckTheme { HardwareScreen(UiGameFixture.session, model) {} } }
        compose.onNodeWithTag("hardware.camera.permission").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { state.value = state.value.copy(permissionLoading = false) }
        compose.onNodeWithTag("hardware.camera.permission").performScrollTo().performClick()
        verify(exactly = 1) { model.requestPermission(any()) }
        compose.runOnIdle {
            state.value = state.value.copy(permission = CameraPermission.GRANTED, cameraBusy = true)
        }
        compose.onNodeWithTag("hardware.camera.capture").performScrollTo().assertIsNotEnabled()
        verify(exactly = 0) { model.capture() }
        compose.runOnIdle { state.value = state.value.copy(cameraBusy = false) }
        compose.onNodeWithTag("hardware.camera.capture").performScrollTo().performClick()
        verify(exactly = 1) { model.capture() }
    }

    @Test fun damagedCameraBytesDisplayErrorInsteadOfCrashing() {
        compose.setContent {
            LastPaycheckTheme { CameraImage(CameraResult.Frame(byteArrayOf(1, 2, 3), 90)) }
        }
        compose.onNodeWithText(context.getString(R.string.hardware_camera_error)).assertExists()
    }

    @Test fun validCameraFrameHasAccessibleVisiblePreview() {
        val bitmap = Bitmap.createBitmap(20, 30, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
            it.toByteArray()
        }
        bitmap.recycle()
        compose.setContent { LastPaycheckTheme { CameraImage(CameraResult.Frame(bytes, 90)) } }
        compose.onNodeWithTag("hardware.camera.frame").assertIsDisplayed()
            .assertContentDescriptionEquals(context.getString(R.string.hardware_frame))
    }
}
