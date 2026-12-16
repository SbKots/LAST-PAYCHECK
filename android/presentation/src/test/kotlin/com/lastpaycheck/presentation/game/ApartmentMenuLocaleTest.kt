package com.lastpaycheck.presentation.game

import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "en-rUS-w411dp-h891dp")
class ApartmentMenuLocaleTest {
    @get:Rule val compose = createComposeRule()

    @Test fun openMenuTracksRussianAndEnglishWithoutInvokingGameActions() {
        val language = mutableStateOf("en")
        var saved = 0
        var paused = 0
        compose.setContent {
            val context = LocalContext.current
            val activity = LocalActivity.current
            val configuration = LocalConfiguration.current
            val localized = remember(configuration, language.value) {
                Configuration(configuration).apply { setLocale(Locale(language.value)) }
            }
            val localizedContext = remember(context, localized) {
                context.createConfigurationContext(localized)
            }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localized,
                LocalActivity provides activity
            ) {
                LastPaycheckTheme {
                    GameHomeScreen(
                        MainUiState.Content(UiGameFixture.session), {}, {}, { paused++ },
                        { saved++ }, {}, {}, {}, {}, {}, {}
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("Apartment actions").performClick()
        compose.onNodeWithText("Save game").assertIsDisplayed()
        compose.runOnIdle { language.value = "ru" }
        compose.onNodeWithText("Сохранить").assertIsDisplayed()
        compose.onNodeWithText("Пауза", substring = false).assertIsDisplayed()
        compose.onNodeWithText("Назад").assertIsDisplayed()
        compose.onNodeWithText("Настройки").assertIsDisplayed()
        compose.onNodeWithText("Должность:", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Save game").assertDoesNotExist()
        compose.runOnIdle { language.value = "en" }
        compose.onNodeWithText("Save game").assertIsDisplayed()
        compose.onNodeWithText("Pause").assertIsDisplayed()
        compose.onNodeWithText("Back").assertIsDisplayed()
        compose.onNodeWithText("Settings").assertIsDisplayed()
        compose.onNodeWithText("Job:", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Сохранить").assertDoesNotExist()
        assertEquals(0, saved)
        assertEquals(0, paused)
        compose.onNodeWithText("Save game").performClick()
        assertEquals(1, saved)
    }
}
