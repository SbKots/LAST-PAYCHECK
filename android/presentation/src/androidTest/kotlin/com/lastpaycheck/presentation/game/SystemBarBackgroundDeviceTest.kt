package com.lastpaycheck.presentation.game

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.presentation.DeviceEvidenceRule
import com.lastpaycheck.presentation.ui.components.AdaptiveNavigation
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SystemBarBackgroundDeviceTest {
    @get:Rule(order = 0)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule(order = 1)
    val evidence = DeviceEvidenceRule(compose)

    @Test fun insetBackgroundAndStatusIconsFollowLightDarkLightChanges() {
        val dark = mutableStateOf(false)
        compose.setContent {
            val isDark = dark.value
            SideEffect {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark }
                compose.activity.enableEdgeToEdge(
                    statusBarStyle = style,
                    navigationBarStyle = style
                )
            }
            LastPaycheckTheme(darkTheme = isDark) {
                AdaptiveNavigation { Box(Modifier.fillMaxSize()) }
            }
        }
        for ((index, isDark) in listOf(false, true, false).withIndex()) {
            compose.runOnIdle { dark.value = isDark }
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val statusHeight = checkNotNull(ViewCompat.getRootWindowInsets(view))
                .getInsets(WindowInsetsCompat.Type.statusBars()).top
            assertTrue("Status bar must be visible", statusHeight > 0)
            val expected = Color.parseColor(if (isDark) "#12171C" else "#F7F5F1")
            compose.waitUntil(5_000) {
                val bitmap = InstrumentationRegistry.getInstrumentation()
                    .uiAutomation.takeScreenshot()
                bitmap?.let {
                    val actual = it.getPixel(it.width / 2, statusHeight / 2)
                    it.recycle()
                    actual == expected
                } ?: false
            }
            compose.runOnIdle {
                val controller = WindowCompat.getInsetsController(compose.activity.window, view)
                assertEquals(!isDark, controller.isAppearanceLightStatusBars)
            }
            evidence.capture("system-bars-$index-${if (isDark) "dark" else "light"}")
        }
    }
}
