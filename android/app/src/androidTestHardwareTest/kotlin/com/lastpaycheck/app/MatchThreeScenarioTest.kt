package com.lastpaycheck.app

import android.content.pm.ActivityInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.TimedActivity
import com.lastpaycheck.domain.usecase.MatchThreeGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MatchThreeScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun boardPauseRotationBackgroundAndRewardUseTheSameSavedRound() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val avd = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            ui.automation.executeShellCommand("getprop ro.boot.qemu.avd_name")
        ).bufferedReader().use { it.readText().trim() }
        check(avd == "LP22_Phone")
        ui.openExistingOrFirstGame()
        ui.click("home.puzzle")
        ui.waitFor("screen.puzzle")
        if (ui.saved().clock.isPaused) ui.click("puzzle.pause")
        if (ui.saved().activeActivity == null) ui.click("puzzle.start")
        ui.waitFor("puzzle.board")
        val initial = ui.saved().activeActivity as TimedActivity.Puzzle
        fun legal(): Pair<Int, Int> {
            val board = (ui.saved().activeActivity as TimedActivity.Puzzle).board
            return (0..35).firstNotNullOf { a ->
                listOf(a + 1, a + 6).firstOrNull { b ->
                    MatchThreeGame.swap(board, a, b) is DomainResult.Success
                }?.let { a to it }
            }
        }
        repeat(3) {
            val before = (ui.saved().activeActivity as TimedActivity.Puzzle).board
            val (a, b) = legal()
            ui.click("puzzle.cell.$a")
            ui.click("puzzle.cell.$b")
            ui.await {
                (ui.saved().activeActivity as? TimedActivity.Puzzle)?.board?.movesLeft ==
                    before.movesLeft - 1
            }
        }
        ui.click("puzzle.pause")
        ui.await { ui.saved().clock.isPaused }
        val paused = ui.saved().activeActivity
        ui.screenshot("v22-puzzle-portrait")
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        compose.waitUntil(20_000) {
            compose.activity.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        ui.waitFor("puzzle.board")
        assertEquals(paused, ui.saved().activeActivity)
        ui.screenshot("v22-puzzle-landscape")
        compose.activityRule.scenario.recreate()
        ui.waitFor("puzzle.board")
        assertEquals(paused, ui.saved().activeActivity)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        ui.waitFor("puzzle.board")
        assertEquals(paused, ui.saved().activeActivity)
        ui.click("puzzle.pause")
        ui.await { !ui.saved().clock.isPaused }
        ui.click("puzzle.finish")
        ui.await { ui.saved().lastPuzzleResult?.activityId == initial.id }
        val finished = ui.saved()
        assertEquals(null, finished.activeActivity)
        assertTrue(finished.clock.gameMillis >= 3 * com.lastpaycheck.domain.model.GAME_HOUR_MILLIS)
        ui.screenshot("v22-puzzle-result")
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.puzzle")
        assertEquals(finished.lastPuzzleResult, ui.saved().lastPuzzleResult)
        assertEquals(finished.player.moneyMinor, ui.saved().player.moneyMinor)
        assertEquals(finished.customization, ui.saved().customization)
    }
}
