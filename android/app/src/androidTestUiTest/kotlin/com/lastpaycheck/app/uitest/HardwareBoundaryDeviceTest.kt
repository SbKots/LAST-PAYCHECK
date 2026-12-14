package com.lastpaycheck.app.uitest

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.app.MainActivity
import com.lastpaycheck.domain.model.AccelerationSample
import com.lastpaycheck.domain.model.MotionEvent
import com.lastpaycheck.presentation.R
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

@HiltAndroidTest
class HardwareBoundaryDeviceTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val fixture = object : ExternalResource() {
        override fun before() {
            UiFixtures.reset()
            check(shell("getprop ro.kernel.qemu").trim() == "1")
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule(order = 3)
    val evidence = DeviceEvidenceRule(compose)
    private var timestamp = 0L

    @Test fun denialPermanentDenialSettingsReturnAndGrantKeepTheGameIntact() {
        openHardware()
        check(
            compose.activity.checkSelfPermission(Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_DENIED
        ) {
            "Revoke CAMERA for com.lastpaycheck.uitest first; see run-ui-tests.sh"
        }
        val before = UiFixtures.sessions.persisted!!.player
        click("hardware.camera.permission")
        systemButton("permission_deny_button")
        compose.onNodeWithText(compose.activity.getString(R.string.hardware_permission_denied))
            .scrollToIfNeeded().assertIsDisplayed()
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            compose.activity.checkSelfPermission(Manifest.permission.CAMERA)
        )
        evidence.capture("camera-runtime-denial")
        click("hardware.camera.permission")
        systemButton("permission_deny_button")
        waitFor("hardware.camera.settings")
        evidence.capture("camera-permanent-denial")
        click("hardware.camera.settings")
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.waitUntil(5_000) {
            automation.rootInActiveWindow?.packageName?.toString() == "com.android.settings"
        }
        automation.grantRuntimePermission("com.lastpaycheck.uitest", Manifest.permission.CAMERA)
        automation.performGlobalAction(
            android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
        )
        waitFor("hardware.camera.capture")
        val bitmap = android.graphics.Bitmap.createBitmap(
            32,
            24,
            android.graphics.Bitmap.Config.ARGB_8888
        )
        bitmap.eraseColor(android.graphics.Color.GREEN)
        val jpeg = java.io.ByteArrayOutputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it)
            it.toByteArray()
        }
        bitmap.recycle()
        UiFixtures.camera.result = com.lastpaycheck.domain.model.CameraResult.Frame(jpeg, 0)
        click("hardware.camera.capture")
        waitFor("hardware.camera.frame")
        evidence.capture("camera-fake-frame-granted")
        UiFixtures.camera.available = false
        click("hardware.camera.capture")
        compose.onNodeWithText(compose.activity.getString(R.string.hardware_no_camera))
            .scrollToIfNeeded().assertIsDisplayed()
        assertEquals(before, UiFixtures.sessions.persisted!!.player)
    }

    @Test fun syntheticMotionReachesUiAndStopsInBackgroundAndAfterLeaving() {
        openHardware()
        click("hardware.motion.toggle")
        compose.waitUntil(5_000) { UiFixtures.motion.subscriptions == 1 }
        click("hardware.diagnostics")
        samples(0.0, 12)
        samples(5.0, 25)
        compose.onNodeWithTag("hardware.direction")
            .assertTextEquals(compose.activity.getString(R.string.hardware_left))
        samples(0.0, 25)
        compose.onNodeWithTag("hardware.direction")
            .assertTextEquals(compose.activity.getString(R.string.hardware_neutral))
        samples(-5.0, 25)
        compose.onNodeWithTag("hardware.direction")
            .assertTextEquals(compose.activity.getString(R.string.hardware_right))
        samples(0.0, 25, rotation = 90)
        compose.onNodeWithText(compose.activity.getString(R.string.hardware_calibrate))
            .scrollToIfNeeded().performClick()
        samples(0.0, 12, rotation = 90)
        samples(0.0, 25, rotation = 90, y = -5.0)
        compose.onNodeWithTag("hardware.direction")
            .assertTextEquals(compose.activity.getString(R.string.hardware_left))
        val before = UiFixtures.sessions.persisted!!.player.moneyMinor
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.waitUntil(5_000) { UiFixtures.motion.subscriptions == 0 }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitFor("hardware.motion.toggle")
        assertEquals(before, UiFixtures.sessions.persisted!!.player.moneyMinor)
        click("hardware.motion.toggle")
        compose.waitUntil(5_000) { UiFixtures.motion.subscriptions == 1 }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) { UiFixtures.motion.subscriptions == 0 }
    }

    @Test fun absentMotionSensorReportsFallbackInsteadOfSubscribing() {
        UiFixtures.motion.available = false
        openHardware()
        click("hardware.motion.toggle")
        compose.onNodeWithTag("hardware.motion.status")
            .assertTextEquals(compose.activity.getString(R.string.hardware_no_sensor))
        assertEquals(0, UiFixtures.motion.subscriptions)
    }

    private fun samples(x: Double, count: Int, rotation: Int = 0, y: Double = 0.0) {
        repeat(count) {
            timestamp += 50_000_000
            compose.runOnIdle {
                check(
                    UiFixtures.motion.events.tryEmit(
                        MotionEvent.Sample(
                            AccelerationSample(x, y, 9.81, timestamp, rotation)
                        )
                    )
                )
            }
            compose.waitForIdle()
        }
    }
    private fun openHardware() {
        click("start.continue")
        click("tab.${R.string.game_work_section}")
        waitFor("screen.work")
        compose.onNodeWithText(compose.activity.getString(R.string.hardware_title))
            .scrollToIfNeeded().performClick()
        waitFor("screen.hardware")
    }
    private fun exists(tag: String): Boolean = try {
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    } catch (error: IllegalStateException) {
        if (error.message?.contains("No compose hierarchies") == true) false else throw error
    }
    private fun waitFor(tag: String) {
        compose.waitUntil(
            10_000
        ) { exists(tag) }
    }
    private fun click(tag: String) {
        waitFor(tag)
        compose.onNodeWithTag(tag).scrollToIfNeeded().performClick()
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    ).bufferedReader().use { it.readText() }
    private fun AccessibilityNodeInfo.descendants(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@descendants)
        for (index in 0 until childCount) getChild(index)?.let { yieldAll(it.descendants()) }
    }
    private fun systemButton(suffix: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (automation.rootInActiveWindow?.packageName == compose.activity.packageName &&
                suffix == "permission_deny_button" &&
                exists("hardware.camera.settings")
            ) {
                return
            }
            val root = automation.rootInActiveWindow
            val legacyWarning = root?.findAccessibilityNodeInfosByText(
                "This app was built for an older version of Android"
            ).orEmpty()
            if (legacyWarning.isNotEmpty()) {
                root?.findAccessibilityNodeInfosByViewId("android:id/button1")
                    ?.forEach { it.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
            }
            val nodes = root?.descendants()?.filter {
                it.viewIdResourceName?.endsWith("/$suffix") == true ||
                    (
                        suffix == "permission_deny_button" &&
                            it.viewIdResourceName?.endsWith(
                                "/permission_deny_and_dont_ask_again_button"
                            ) == true
                        )
            }
            if (nodes?.any { it.performAction(AccessibilityNodeInfo.ACTION_CLICK) } == true) return
            SystemClock.sleep(100)
        }
        val window = automation.rootInActiveWindow?.descendants()?.map {
            "${it.viewIdResourceName}: ${it.text}"
        }?.toList()
        error("Permission dialog action missing: $suffix; $window")
    }
}
