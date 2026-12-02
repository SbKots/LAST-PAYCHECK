package com.lastpaycheck.app

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationManager
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.lastpaycheck.data.reminders.AndroidReminderNotifier
import com.lastpaycheck.data.reminders.ReturnToGameWorker
import com.lastpaycheck.data.reminders.WorkManagerReminderScheduler
import com.lastpaycheck.presentation.R as PresentationR
import com.lastpaycheck.presentation.reminders.ReminderViewModel
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReminderScenarioTest {
    private val notificationId = AndroidReminderNotifier.NOTIFICATION_ID

    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun open(ui: HardwareScenarioUi): ReminderViewModel {
        check(ui.context.packageName.endsWith(".hardwaretest"))
        compose.waitUntil(30_000) { ui.exists("start.new") || ui.exists("start.continue") }
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.progress_settings))
            .performScrollTo().performClick()
        ui.waitFor("reminder.switch")
        lateinit var model: ReminderViewModel
        compose.activityRule.scenario.onActivity {
            model = ViewModelProvider(it)[ReminderViewModel::class.java]
        }
        ui.await { model.state.value.enabled != null && !model.state.value.busy }
        return model
    }
    private fun active(ui: HardwareScenarioUi) = WorkManager.getInstance(ui.context)
        .getWorkInfosForUniqueWork(WorkManagerReminderScheduler.WORK_NAME).get(10, TimeUnit.SECONDS)
        .filter { !it.state.isFinished }
    private fun toggle(ui: HardwareScenarioUi, model: ReminderViewModel, enabled: Boolean) {
        if (model.state.value.enabled != enabled) ui.click("reminder.switch")
        ui.await { model.state.value.enabled == enabled && !model.state.value.busy }
    }
    private fun checkpoint(ui: HardwareScenarioUi) = File(ui.context.filesDir, "lp22-periodic.txt")
    private fun permissionDialog(ui: HardwareScenarioUi, allow: Boolean): Boolean {
        val labels = if (allow) arrayOf("Allow") else arrayOf("Don’t allow", "Don't allow")
        val deadline = android.os.SystemClock.uptimeMillis() + 2500
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            val root = ui.automation.rootInActiveWindow
            if (labels.any { label ->
                    root?.findAccessibilityNodeInfosByText(label)?.any {
                        it.text?.toString() == label
                    } == true
                }
            ) {
                ui.systemClick(*labels)
                return true
            }
            android.os.SystemClock.sleep(100)
        }
        return false
    }
    private fun deliver(ui: HardwareScenarioUi) {
        val manager = WorkManager.getInstance(ui.context)
        val request = OneTimeWorkRequestBuilder<ReturnToGameWorker>().build()
        manager.enqueueUniqueWork(
            "lp22-instrumentation-delivery",
            ExistingWorkPolicy.REPLACE,
            request
        )
            .result.get(10, TimeUnit.SECONDS)
        ui.await { manager.getWorkInfoById(request.id).get()?.state?.isFinished == true }
        assertEquals(WorkInfo.State.SUCCEEDED, manager.getWorkInfoById(request.id).get()?.state)
    }

    @Test fun aExplicitOptInDenialGrantAndRecreationKeepOnePeriodicTask() {
        val ui = HardwareScenarioUi(compose)
        val before = ui.saved()
        val model = open(ui)
        toggle(ui, model, false)
        assertTrue(active(ui).isEmpty())
        assertFalse(model.state.value.access.permissionGranted)
        ui.screenshot("reminders-default-off")
        ui.click("reminder.switch")
        permissionDialog(ui, false)
        ui.await { model.state.value.enabled == true && !model.state.value.busy }
        model.refreshAccess()
        assertFalse(model.state.value.access.permissionGranted)
        assertEquals(1, active(ui).size)
        ui.screenshot("reminders-denied")
        toggle(ui, model, false)
        ui.click("reminder.switch")
        if (!permissionDialog(ui, true)) {
            ui.click("reminder.settings")
            ui.systemClick("All LAST PAYCHECK notifications")
            ui.systemBack()
            ui.waitFor("reminder.panel")
            model.refreshAccess()
        }
        ui.await { model.state.value.access.permissionGranted }
        assertEquals(
            PackageManager.PERMISSION_GRANTED,
            ui.context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
        )
        val id = active(ui).single().id.toString()
        checkpoint(ui).writeText(id)
        compose.activityRule.scenario.recreate()
        ui.waitFor("reminder.panel")
        assertEquals(id, active(ui).single().id.toString())
        ui.screenshot("reminders-enabled")
        assertEquals(before.player, ui.saved().player)
    }

    @Test fun bRestartAndOfflineWorkerPostARealNotificationWhichOpensTheApp() {
        val ui = HardwareScenarioUi(compose)
        val before = ui.saved()
        val model = open(ui)
        assertEquals(true, model.state.value.enabled)
        assertTrue(model.state.value.access.deliveryAllowed)
        assertEquals(checkpoint(ui).readText(), active(ui).single().id.toString())
        val notifications = ui.context.getSystemService(NotificationManager::class.java)
        ui.automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        deliver(ui)
        ui.await { notifications.activeNotifications.any { it.id == notificationId } }
        val posted = notifications.activeNotifications.single { it.id == notificationId }
        val body = posted.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(body.contains("история") || body.contains("story"))
        ui.automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
        ui.await { ui.systemVisible(body) }
        android.os.SystemClock.sleep(800)
        ui.screenshot("reminders-system-notification")
        ui.systemClick(body)
        ui.waitFor("reminder.panel")
        ui.screenshot("reminders-notification-opened-app")
        deliver(ui)
        ui.await { notifications.activeNotifications.isNotEmpty() }
        toggle(ui, model, false)
        assertTrue(active(ui).isEmpty())
        ui.await { notifications.activeNotifications.none { it.id == notificationId } }
        ui.screenshot("reminders-disabled-cancelled")
        toggle(ui, model, true)
        checkpoint(ui).writeText(active(ui).single().id.toString())
        assertEquals(before.player, ui.saved().player)
        assertEquals(before.vehicles, ui.saved().vehicles)
    }

    @Test fun cRevokedPermissionIsReflectedAfterProcessRestartWithoutClearingOptIn() {
        val ui = HardwareScenarioUi(compose)
        val before = ui.saved()
        val model = open(ui)
        assertEquals(true, model.state.value.enabled)
        assertFalse(model.state.value.access.permissionGranted)
        assertEquals(checkpoint(ui).readText(), active(ui).single().id.toString())
        ui.screenshot("reminders-permission-revoked")
        deliver(ui)
        val manager = ui.context.getSystemService(NotificationManager::class.java)
        assertTrue(manager.activeNotifications.isEmpty())
        toggle(ui, model, false)
        assertTrue(active(ui).isEmpty())
        compose.activityRule.scenario.recreate()
        ui.waitFor("reminder.panel")
        assertEquals(false, model.state.value.enabled)
        assertEquals(before.player, ui.saved().player)
    }
}
