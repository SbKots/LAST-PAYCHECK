package com.lastpaycheck.presentation.game

import android.content.Context
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.presentation.DeviceEvidenceRule
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.scrollToIfNeeded
import com.lastpaycheck.presentation.ui.demo.DesignSystemGallery
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DemoControlsDeviceTest {
    @get:Rule(order = 0)
    val compose = createComposeRule()

    @get:Rule(order = 1)
    val evidence = DeviceEvidenceRule(compose)
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun invalidQuantityShowsErrorAndValidQuantityShowsActualSubmittedValue() {
        compose.setContent { DesignSystemGallery("demo-1", false, {}) }
        compose.onNode(hasSetTextAction()).scrollToIfNeeded().performTextReplacement("0")
        compose.onNodeWithText(
            context.getString(R.string.design_system_confirm)
        ).scrollToIfNeeded().performClick()
        compose.onNodeWithText(
            context.getString(R.string.design_system_quantity_error)
        ).assertExists()
        compose.onNode(hasSetTextAction()).scrollToIfNeeded().performTextReplacement("3")
        compose.onNodeWithText(
            context.getString(R.string.design_system_confirm)
        ).scrollToIfNeeded().performClick()
        compose.onNodeWithText(
            context.getString(R.string.design_system_quantity_confirmed, 3)
        ).assertExists()
        compose.onNodeWithText(
            context.getString(R.string.design_system_reset)
        ).scrollToIfNeeded().performClick()
        compose.onNodeWithText(
            context.getString(R.string.design_system_unavailable)
        ).assertIsNotEnabled()
    }

    @Test fun themeAndRetryButtonsDispatchOnlyTheirOwnCallbacks() {
        var theme = 0
        var retry = 0
        compose.setContent {
            DesignSystemGallery(
                "offline",
                true,
                { theme++ },
                "cache",
                { retry++ }
            )
        }
        compose.onNodeWithText(
            context.getString(R.string.use_light_theme)
        ).scrollToIfNeeded().performClick()
        assertEquals(1, theme)
        assertEquals(0, retry)
        compose.onNodeWithText(
            context.getString(R.string.catalog_retry)
        ).scrollToIfNeeded().performClick()
        assertEquals(1, retry)
    }
}
