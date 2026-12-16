package com.lastpaycheck.app

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.lastpaycheck.data.hardware.AndroidWorkCameraSource
import com.lastpaycheck.data.promo.AndroidQrImageDecoder
import com.lastpaycheck.domain.model.CameraResult
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Requires the signed promo image on the QA emulator virtual-scene wall. */
class PromoCameraFixtureTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun cameraFrameContainsSignedPromoDecodedWithoutUiSubstitution() = runBlocking {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        ui.automation.grantRuntimePermission(ui.context.packageName, Manifest.permission.CAMERA)
        val frame = AndroidWorkCameraSource(ui.context).capture()
        assertTrue("Actual emulator camera: $frame", frame is CameraResult.Frame)
        frame as CameraResult.Frame
        File(ui.context.getExternalFilesDir(null), "v23-qr-camera.jpg").writeBytes(frame.jpeg)
        val token = AndroidQrImageDecoder().decode(frame.jpeg)
        assertTrue("QR not visible in virtual scene", token?.startsWith("LPC1.local-2026.") == true)
    }
}
