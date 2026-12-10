package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.model.ActivityRequest
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.GAME_HOUR_MILLIS
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.TimedActivity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchThreeSessionTest {
    private fun pair(puzzle: TimedActivity.Puzzle): Pair<Int, Int> = (0..35).firstNotNullOf { a ->
        listOf(a + 1, a + 6).firstOrNull { b ->
            MatchThreeGame.swap(puzzle.board, a, b) is DomainResult.Success
        }?.let { a to it }
    }

    @Test fun boardCommandsAndRewardsAreDurableAndIdempotentAndChargeGameTime() = runTest {
        val initial = sampleSession().let {
            it.copy(player = it.player.copy(needs = Needs.of(90, 40, 40, 100)))
        }
        val game = Fixture(initial = initial).open()
        val actions = ExpansionUseCase(game.coordinator)
        game.activity(game.key("start"), ActivityRequest.Puzzle).ok()
        val id = (game.session.activeActivity as TimedActivity.Puzzle).id
        repeat(20) { index ->
            val puzzle = game.session.activeActivity as TimedActivity.Puzzle
            val (a, b) = pair(puzzle)
            val key = game.key("swap-$index")
            val action = ExpansionAction.PuzzleSwap(id, a, b)
            actions(key, action).ok()
            val once = game.session
            actions(key, action).ok()
            assertEquals(once, game.session)
        }
        val played = game.session.activeActivity as TimedActivity.Puzzle
        assertEquals(0, played.board.movesLeft)
        assertTrue(played.board.score >= 600)
        val finish = game.key("finish")
        actions(finish, ExpansionAction.PuzzleFinish(id)).ok()
        val completed = game.session
        assertEquals(null, completed.activeActivity)
        assertEquals(played.board.score, completed.lastPuzzleResult?.score)
        assertTrue(completed.clock.gameMillis in 3 * GAME_HOUR_MILLIS..3 * GAME_HOUR_MILLIS + 143)
        assertTrue(completed.player.needs.energy in 40.0..44.0)
        assertTrue(completed.player.needs.satiety < initial.player.needs.satiety)
        assertEquals(initial.player.moneyMinor, completed.player.moneyMinor)
        assertEquals(initial.bank, completed.bank)
        actions(finish, ExpansionAction.PuzzleFinish(id)).ok()
        assertEquals(completed, game.session)
        actions(game.key("stale"), ExpansionAction.PuzzleFinish(id))
            .failsWith(GameError.InvalidInput("puzzleActivity"))
        assertEquals(completed.lastPuzzleResult, game.session.lastPuzzleResult)
    }

    @Test fun pauseBlocksInputAndElapsedTimeAndAutomaticCompletionCannotPayTwice() = runTest {
        val game = Fixture().open()
        val actions = ExpansionUseCase(game.coordinator)
        game.activity(game.key("start"), ActivityRequest.Puzzle).ok()
        val puzzle = game.session.activeActivity as TimedActivity.Puzzle
        SetPauseUseCase(game.coordinator)(PauseReason.MANUAL, true).ok()
        val before = game.session.activeActivity
        actions(game.key("paused"), ExpansionAction.PuzzleSwap(puzzle.id, 0, 1))
            .failsWith(GameError.Paused)
        game.tick(10_000).ok()
        assertEquals(before, game.session.activeActivity)
        SetPauseUseCase(game.coordinator)(PauseReason.MANUAL, false).ok()
        game.tick(75_000).ok()
        val result = game.session.lastPuzzleResult
        assertEquals(puzzle.id, result?.activityId)
        assertEquals(null, game.session.activeActivity)
        game.tick(100).ok()
        assertEquals(result, game.session.lastPuzzleResult)
        game.activity(game.key("second"), ActivityRequest.Puzzle).ok()
        assertEquals(null, game.session.lastPuzzleResult)
        assertEquals(20, (game.session.activeActivity as TimedActivity.Puzzle).board.movesLeft)
    }
}
