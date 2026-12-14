package com.lastpaycheck.app

import android.content.pm.ActivityInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.presentation.R as PresentationR
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ResponsiveLayoutScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun actionsFiltersAndEditorRemainReadableAndReachable() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val args = InstrumentationRegistry.getArguments()
        val config = args.getString("configuration", "responsive")!!
        val localized = ui.context.createConfigurationContext(
            android.content.res.Configuration(ui.context.resources.configuration).apply {
                setLocale(java.util.Locale(if (config.contains("en-")) "en" else "ru"))
            }
        )
        kotlinx.coroutines.runBlocking {
            val settings = com.lastpaycheck.data.local.LocalPersistence(ui.context).settings
            val saved = (settings.observe().first() as DomainResult.Success).value
            settings.update(
                saved.copy(
                    language = if (config.contains("en-")) {
                        com.lastpaycheck.domain.model.AppLanguage.ENGLISH
                    } else {
                        com.lastpaycheck.domain.model.AppLanguage.RUSSIAN
                    },
                    theme = if (config.contains("dark")) {
                        com.lastpaycheck.domain.model.ThemePreference.DARK
                    } else {
                        com.lastpaycheck.domain.model.ThemePreference.LIGHT
                    }
                )
            )
        }
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = if (config.contains("landscape")) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        val expectedOrientation = if (config.contains("landscape")) {
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        } else {
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        }
        compose.waitUntil(20_000) {
            compose.activity.resources.configuration.orientation == expectedOrientation
        }
        compose.waitForIdle()
        ui.openExistingOrFirstGame()
        if (!ui.saved().clock.isPaused) {
            compose.onNodeWithContentDescription(
                localized.getString(PresentationR.string.game_apartment_actions)
            ).performClick()
            compose.onNodeWithText(localized.getString(PresentationR.string.game_pause))
                .performClick()
            ui.await { ui.saved().clock.isPaused }
        }
        val before = ui.saved()
        fun oneLine(id: Int) {
            val label = localized.getString(id)
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            compose.onAllNodesWithText(
                label,
                useUnmergedTree = true
            ).fetchSemanticsNodes().forEach {
                it.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            }
            if (layouts.isEmpty()) {
                ui.screenshot("$config-missing-text")
                java.io.File(ui.context.getExternalFilesDir(null), "$config-missing-tree.txt")
                    .writeText(compose.onRoot(useUnmergedTree = true).printToString())
            }
            assertTrue("Measured text missing: $label", layouts.isNotEmpty())
            layouts.forEach {
                assertEquals("Orphaned letters: $label", 1, it.lineCount)
                assertTrue("Clipped label: $label", it.getLineRight(0) <= it.size.width + 1f)
            }
        }
        compose.onNodeWithTag("home.fridge").performScrollTo().assertIsDisplayed()
        oneLine(PresentationR.string.game_fridge)
        oneLine(PresentationR.string.game_sleep)
        ui.screenshot("$config-home")
        ui.click("tab.${PresentationR.string.game_finance_section}")
        ui.waitFor("finance.balance")
        compose.onNodeWithTag("finance.filters").performScrollTo().assertIsDisplayed()
        for (i in 0..2) {
            compose.onNodeWithTag("finance.filter.$i").performScrollTo()
            compose.onNodeWithTag("finance.filter.$i").assertIsDisplayed()
            java.io.File(ui.context.getExternalFilesDir(null), "$config-filter-tree-$i.txt")
                .writeText(compose.onRoot(useUnmergedTree = true).printToString())
            compose.onNodeWithTag("finance.filter.$i").performClick()
            oneLine(
                listOf(
                    PresentationR.string.progress_filter_all,
                    PresentationR.string.progress_filter_income,
                    PresentationR.string.progress_filter_expense
                )[i]
            )
        }
        ui.screenshot("$config-finances")
        ui.click("tab.${PresentationR.string.game_character_section}")
        compose.onNodeWithText(localized.getString(PresentationR.string.style_title))
            .performScrollTo().performClick()
        try {
            ui.waitFor("screen.customization")
        } catch (failure: Throwable) {
            ui.screenshot("$config-editor-timeout")
            java.io.File(ui.context.getExternalFilesDir(null), "$config-semantics.txt")
                .writeText(compose.onRoot(useUnmergedTree = true).printToString())
            throw failure
        }
        compose.onNodeWithTag("style.items").performScrollTo().assertIsDisplayed()
        val viewport = compose.onNodeWithTag("editor.viewport").fetchSemanticsNode().boundsInRoot
        val footer = compose.onNodeWithTag("editor.footer").fetchSemanticsNode().boundsInRoot
        assertTrue("Footer overlaps scrolling content", viewport.bottom <= footer.top + 1f)
        ui.screenshot("$config-editor")
        assertEquals(before.player.moneyMinor, ui.saved().player.moneyMinor)
        assertEquals(before.customization, ui.saved().customization)
    }
}
