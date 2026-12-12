package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.MatchBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchThreeGameTest {
    private fun legal(board: MatchBoard): Pair<Int, Int> = (0..35).firstNotNullOf { a ->
        listOf(a + 1, a + 6).firstOrNull { b ->
            MatchThreeGame.swap(board, a, b) is DomainResult.Success
        }?.let { a to it }
    }

    @Test fun generationIsDeterministicMatchFreeAndAlwaysHasALegalMove() {
        repeat(200) { seed ->
            val board = MatchThreeGame.generate(seed.toLong())
            assertEquals(board, MatchThreeGame.generate(seed.toLong()))
            assertTrue(board.isValid())
            assertTrue(MatchThreeGame.matches(board.cells).isEmpty())
            assertTrue(MatchThreeGame.hasMoves(board.cells))
        }
    }

    @Test fun invalidSwapsDoNotConsumeMovesOrChangeTheBoard() {
        val board = MatchThreeGame.generate(7)
        listOf(-1 to 0, 0 to 36, 5 to 6, 0 to 35, 1 to 1).forEach { (a, b) ->
            assertTrue(MatchThreeGame.swap(board, a, b) is DomainResult.Failure)
        }
        val invalid = (0..34).first { a ->
            MatchThreeGame.swap(
                board,
                a,
                a + 1
            ) is DomainResult.Failure
        }
        assertTrue(MatchThreeGame.swap(board, invalid, invalid + 1) is DomainResult.Failure)
        assertEquals(20, board.movesLeft)
        val (a, b) = legal(board)
        assertTrue(MatchThreeGame.swap(board.copy(movesLeft = 0), a, b) is DomainResult.Failure)
    }

    @Test fun matchingCombosCollapseRefillAndReshuffleRemainDeterministic() {
        var sawCascade = false
        repeat(40) { seed ->
            var board = MatchThreeGame.generate(seed.toLong())
            repeat(20) {
                val (a, b) = legal(board)
                val next = (MatchThreeGame.swap(board, a, b) as DomainResult.Success).value
                assertEquals(next, (MatchThreeGame.swap(board, a, b) as DomainResult.Success).value)
                assertEquals(board.movesLeft - 1, next.movesLeft)
                assertTrue(next.score >= board.score + 30)
                assertTrue(next.lastCleared.size >= 3)
                assertTrue(next.isValid())
                assertTrue(MatchThreeGame.matches(next.cells).isEmpty())
                assertTrue(MatchThreeGame.hasMoves(next.cells))
                sawCascade = sawCascade || next.combo > 1
                board = next
            }
        }
        assertTrue(sawCascade)
    }

    @Test fun deadBoardIsSafelyReplacedWithoutResettingTheScoreOrMoveBudget() {
        val cells = List(36) { (it % 6 + it / 6) % 6 }
        assertTrue(MatchThreeGame.matches(cells).isEmpty())
        assertFalse(MatchThreeGame.hasMoves(cells))
        val dead = MatchBoard(cells, 42, movesLeft = 9, score = 400)
        val shuffled = MatchThreeGame.reshuffle(dead)
        assertEquals(9, shuffled.movesLeft)
        assertEquals(400, shuffled.score)
        assertTrue(MatchThreeGame.hasMoves(shuffled.cells))
        assertTrue(MatchThreeGame.matches(shuffled.cells).isEmpty())
        assertEquals(shuffled, MatchThreeGame.reshuffle(dead))
    }

    @Test fun crossingLinesCountTheirIntersectionOnceAndRewardsAreBounded() {
        val cells = List(36) { (it % 6 + it / 6) % 6 }.toMutableList()
        listOf(0, 1, 2, 6, 12).forEach { cells[it] = 5 }
        assertEquals(setOf(0, 1, 2, 6, 12), MatchThreeGame.matches(cells))
        assertEquals(0, MatchThreeGame.reward(-1).mood)
        assertEquals(0, MatchThreeGame.reward(0).energy)
        assertEquals(12, MatchThreeGame.reward(Int.MAX_VALUE).mood)
        assertEquals(4, MatchThreeGame.reward(Int.MAX_VALUE).energy)
        val board = MatchThreeGame.generate(3).copy(score = 999_999)
        val (a, b) = legal(board)
        assertEquals(
            1_000_000,
            (MatchThreeGame.swap(board, a, b) as DomainResult.Success).value.score
        )
    }
}
