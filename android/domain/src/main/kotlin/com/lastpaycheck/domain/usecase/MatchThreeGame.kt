package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.MatchBoard
import com.lastpaycheck.domain.model.PuzzleReward
import com.lastpaycheck.domain.model.failure
import kotlin.math.abs

object MatchThreeGame {
    private class Cursor(var seed: Long) {
        fun next(bound: Int): Int {
            seed = seed * 6364136223846793005L + 1442695040888963407L
            return ((seed ushr 1) % bound).toInt()
        }
    }

    fun generate(seed: Long): MatchBoard {
        val random = Cursor(seed)
        repeat(64) {
            val cells = MutableList(36) { -1 }
            for (index in cells.indices) {
                val choices = (0..5).filter { tile ->
                    !(index % 6 >= 2 && cells[index - 1] == tile && cells[index - 2] == tile) &&
                        !(index >= 12 && cells[index - 6] == tile && cells[index - 12] == tile)
                }
                cells[index] = choices[random.next(choices.size)]
            }
            if (hasMoves(cells)) return MatchBoard(cells, random.seed)
        }
        val fallback = List(36) { (it % 6 + it / 6 * 2) % 6 }.toMutableList()
        fallback[2] = 0
        fallback[7] = 0
        return MatchBoard(fallback, random.seed)
    }

    fun matches(cells: List<Int>): Set<Int> {
        if (cells.size != 36) return emptySet()
        val result = mutableSetOf<Int>()
        for (index in cells.indices) {
            if (index % 6 < 4 &&
                cells[index] == cells[index + 1] && cells[index] == cells[index + 2]
            ) {
                result.addAll(listOf(index, index + 1, index + 2))
            }
            if (index < 24 &&
                cells[index] == cells[index + 6] && cells[index] == cells[index + 12]
            ) {
                result.addAll(listOf(index, index + 6, index + 12))
            }
        }
        return result
    }

    fun hasMoves(cells: List<Int>): Boolean {
        if (cells.size != 36) return false
        return cells.indices.any { first ->
            listOf(first + 1, first + 6).any { second ->
                adjacent(first, second) && matches(exchanged(cells, first, second)).isNotEmpty()
            }
        }
    }

    fun reshuffle(board: MatchBoard): MatchBoard {
        if (matches(board.cells).isEmpty() && hasMoves(board.cells)) return board
        val next = generate(board.seed)
        return board.copy(cells = next.cells, seed = next.seed)
    }

    fun swap(board: MatchBoard, first: Int, second: Int): DomainResult<MatchBoard> {
        if (!board.isValid() || board.movesLeft == 0 || !adjacent(first, second)) {
            return failure(GameError.InvalidInput("puzzleSwap"))
        }
        var cells = exchanged(board.cells, first, second)
        var matched = matches(cells)
        if (matched.isEmpty()) return failure(GameError.InvalidInput("puzzleNoMatch"))
        val random = Cursor(board.seed)
        var score = board.score
        var wave = 0
        val cleared = mutableSetOf<Int>()
        while (matched.isNotEmpty() && wave < 32) {
            wave++
            score = (score + matched.size * 10 * wave).coerceAtMost(1_000_000)
            cleared += matched
            val next = cells.toMutableList()
            for (column in 0..5) {
                val remaining = (5 downTo 0).map { it * 6 + column }
                    .filter { it !in matched }.map { cells[it] }
                for (offset in 0..5) {
                    next[(5 - offset) * 6 + column] = remaining.getOrNull(offset) ?: random.next(6)
                }
            }
            cells = next
            matched = matches(cells)
        }
        if (matched.isNotEmpty()) {
            val safe = generate(random.seed)
            cells = safe.cells
            random.seed = safe.seed
        }
        return DomainResult.Success(
            reshuffle(
                board.copy(
                    cells = cells,
                    seed = random.seed,
                    movesLeft = board.movesLeft - 1,
                    score = score,
                    combo = wave,
                    lastCleared = cleared
                )
            )
        )
    }

    fun reward(score: Int): PuzzleReward = PuzzleReward(
        (score.coerceAtLeast(0) / 60).coerceAtMost(12),
        (score.coerceAtLeast(0) / 150).coerceAtMost(4)
    )

    private fun adjacent(a: Int, b: Int) = a in 0..35 && b in 0..35 &&
        abs(a / 6 - b / 6) + abs(a % 6 - b % 6) == 1

    private fun exchanged(cells: List<Int>, a: Int, b: Int): List<Int> =
        cells.toMutableList().apply {
            this[a] = cells[b]
            this[b] = cells[a]
        }
}
