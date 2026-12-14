package com.lastpaycheck.presentation.game

import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.FinancialOverview
import com.lastpaycheck.domain.model.GameStatistics
import com.lastpaycheck.presentation.DeviceEvidenceRule
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.scrollToIfNeeded
import com.lastpaycheck.presentation.ui.components.AdaptiveNavigation
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import io.mockk.every
import io.mockk.mockk
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class AdaptiveDeviceTest(
    private val name: String,
    private val size: String,
    private val density: Int,
    private val language: String,
    private val dark: Boolean,
    private val font: Float
) {
    @get:Rule(order = 0)
    val display = object : ExternalResource() {
        private var previousSize: String? = null
        private var previousDensity: String? = null
        override fun before() {
            check(shell("getprop ro.kernel.qemu").trim() == "1")
            previousSize = override(shell("wm size"))
            previousDensity = override(shell("wm density"))
            shell("wm size $size")
            shell("wm density $density")
        }
        override fun after() {
            shell("wm size ${previousSize ?: "reset"}")
            shell("wm density ${previousDensity ?: "reset"}")
        }
        private fun override(value: String) = Regex("Override[^:]*: ([0-9x]+)")
            .find(value)?.groupValues?.get(1)
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule(order = 2)
    val evidence = DeviceEvidenceRule(compose)

    @Test fun actionsFiltersAndEditorRemainReachableWithoutClippedLabelsOrFooterOverlap() {
        val context = compose.activity
        val config = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
            fontScale = font
        }
        val localized = android.view.ContextThemeWrapper(context, 0).apply {
            applyOverrideConfiguration(config)
        }
        val session = UiGameFixture.session
        val game = mockk<MainViewModel>(relaxed = true)
        every { game.sectionBusy } returns MutableStateFlow(false)
        every { game.state } returns MutableStateFlow(MainUiState.Content(session))
        val finances = mockk<FinanceViewModel>(relaxed = true)
        val statistics = GameStatistics(session.id, 0, 0, emptyMap(), 1, 0, session.player, null)
        every { finances.state } returns MutableStateFlow(
            DomainResult.Success(FinancialOverview(session, statistics, emptyList()))
        )
        val page = mutableIntStateOf(0)
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides config,
                LocalDensity provides Density(context.resources.displayMetrics.density, font)
            ) {
                LastPaycheckTheme(darkTheme = dark) {
                    AdaptiveNavigation {
                        when (page.intValue) {
                            0 -> GameHomeScreen(
                                MainUiState.Content(session), {}, {}, {}, {}, {}, {}, {}, {}, {}, {}
                            )
                            1 -> FinanceScreen(session.id, finances, game, {}, {})
                            else -> CustomizationScreen(session, game) {}
                        }
                        HomeSections({}, {}, {}, {}, {}, R.string.game_home_section)
                    }
                }
            }
        }
        for (id in listOf(
            R.string.game_home_section,
            R.string.game_work_section,
            R.string.game_shop_section,
            R.string.game_finance_section,
            R.string.game_character_section
        )) {
            val tab = compose.onNodeWithTag("tab.$id").scrollToIfNeeded()
            tab.assertIsDisplayed().assertHasClickAction()
                .assertContentDescriptionEquals(localized.getString(id))
            val bounds = tab.fetchSemanticsNode().boundsInRoot
            val minimum = context.resources.displayMetrics.density * 48
            assertTrue(
                "Small navigation target: $name",
                bounds.width >= minimum && bounds.height >= minimum
            )
        }
        compose.onNodeWithTag("home.fridge").scrollToIfNeeded().assertIsDisplayed()
        oneLine(localized.getString(R.string.game_fridge))
        oneLine(localized.getString(R.string.game_sleep))
        evidence.capture("$name-home")
        compose.runOnIdle { page.intValue = 1 }
        compose.onNodeWithTag("finance.filters").scrollToIfNeeded()
        for (index in 0..2) {
            compose.onNodeWithTag("finance.filter.$index").scrollToIfNeeded().performClick()
            oneLine(
                localized.getString(
                    listOf(
                        R.string.progress_filter_all,
                        R.string.progress_filter_income,
                        R.string.progress_filter_expense
                    )[index]
                )
            )
        }
        evidence.capture("$name-finances")
        compose.runOnIdle { page.intValue = 2 }
        compose.onNodeWithTag("style.items").scrollToIfNeeded().assertIsDisplayed()
        val viewport = compose.onNodeWithTag("editor.viewport").fetchSemanticsNode().boundsInRoot
        val footer = compose.onNodeWithTag("editor.footer").fetchSemanticsNode().boundsInRoot
        assertTrue("Footer overlaps viewport: $name", viewport.bottom <= footer.top + 1)
        evidence.capture("$name-editor")
    }

    private fun oneLine(text: String) {
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().forEach {
            it.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        }
        assertTrue("No measured label: $text", layouts.isNotEmpty())
        layouts.forEach {
            assertEquals("Orphaned letters: $text ($name)", 1, it.lineCount)
            assertTrue("Clipped label: $text ($name)", !it.hasVisualOverflow)
        }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    ).bufferedReader().use { it.readText() }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun configurations(): List<Array<Any>> {
            val windows = listOf(
                Triple("compact", "1080x1920", 420),
                Triple("medium", "1920x1080", 420),
                Triple("expanded", "2560x1600", 240)
            )
            val cases = windows.flatMapIndexed { windowIndex, (window, size, density) ->
                listOf(1f, 1.5f, 2f).flatMapIndexed { fontIndex, font ->
                    listOf("ru", "en").mapIndexed { languageIndex, language ->
                        val dark = (windowIndex + fontIndex + languageIndex) % 2 == 1
                        val theme = if (dark) "dark" else "light"
                        arrayOf<Any>(
                            "$window-$language-$theme-${(font * 100).toInt()}",
                            size,
                            density,
                            language,
                            dark,
                            font
                        )
                    }
                }
            }
            return cases + listOf(
                arrayOf("compact-landscape-ru-dark-200", "960x540", 420, "ru", true, 2f),
                arrayOf("medium-portrait-en-light-150", "1600x2400", 320, "en", false, 1.5f),
                arrayOf("expanded-portrait-ru-dark-100", "1600x2560", 240, "ru", true, 1f)
            )
        }
    }
}
