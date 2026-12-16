package com.lastpaycheck.app.uitest

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.lastpaycheck.app.MainActivity
import com.lastpaycheck.domain.model.GameError
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@HiltAndroidTest
class NewGameDeviceTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val fixture = object : TestWatcher() {
        override fun starting(description: Description) {
            UiFixtures.reset()
            UiFixtures.sessions = UiSessions(null)
            if (description.methodName.startsWith("failed")) {
                UiFixtures.catalogError = GameError.CatalogUnavailable
            }
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule(order = 3)
    val evidence = DeviceEvidenceRule(compose)

    @Test fun creationThroughNavigationSavesTheCharacterAndDoesNotRepeatOnRecreation() {
        click("start.new")
        click("newgame.start")
        waitFor("character.confirm")
        compose.onNodeWithTag("character.confirm").assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("character.name")))
            .scrollToIfNeeded().performTextInput("Alex")
        compose.activityRule.scenario.onActivity {
            it.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(it.window.decorView.windowToken, 0)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("character.confirm").assertIsEnabled()
        click("character.confirm")
        waitFor("screen.home")
        val saved = UiFixtures.sessions.persisted!!
        assertEquals("Alex", saved.player.name)
        assertEquals(UiFixtures.gameCatalog.initial.moneyMinor, saved.player.moneyMinor)
        compose.activityRule.scenario.recreate()
        waitFor("screen.home")
        assertEquals(saved.id, UiFixtures.sessions.persisted!!.id)
        assertEquals(saved.player, UiFixtures.sessions.persisted!!.player)
        assertEquals(0, UiFixtures.sessions.transactions.size)
    }

    @Test fun failedCatalogPreviewCannotCreateOrReplaceASave() {
        click("start.new")
        waitFor("newgame.start")
        compose.onNodeWithTag("newgame.start").assertIsNotEnabled().performClick()
        assertEquals(null, UiFixtures.sessions.persisted)
    }

    private fun waitFor(tag: String) {
        compose.waitUntil(
            10_000
        ) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(tag).assertIsDisplayed()
    }
    private fun click(tag: String) {
        waitFor(tag)
        compose.onNodeWithTag(tag).scrollToIfNeeded().performClick()
    }
}
