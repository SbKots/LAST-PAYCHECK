package com.lastpaycheck.data.local

import com.lastpaycheck.domain.model.MatchBoard
import com.lastpaycheck.domain.model.PuzzleResult
import kotlinx.serialization.Serializable

@Serializable
internal data class StoredMatchBoard(
    val cells: List<Int>,
    val seed: Long,
    val movesLeft: Int,
    val score: Int,
    val combo: Int,
    val lastCleared: Set<Int>
)

internal fun MatchBoard.toStoredPuzzle() = StoredMatchBoard(
    cells,
    seed,
    movesLeft,
    score,
    combo,
    lastCleared
)
internal fun StoredMatchBoard.toPuzzle() = MatchBoard(
    cells,
    seed,
    movesLeft,
    score,
    combo,
    lastCleared
)

@Serializable
internal data class StoredPuzzleResult(
    val activityId: String,
    val score: Int,
    val mood: Int,
    val energy: Int
)
internal fun PuzzleResult.toStoredResult() = StoredPuzzleResult(activityId, score, mood, energy)
internal fun StoredPuzzleResult.toResult() = PuzzleResult(activityId, score, mood, energy)
