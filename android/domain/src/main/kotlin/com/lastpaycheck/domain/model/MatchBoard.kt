package com.lastpaycheck.domain.model

/** Persistable board: six tile types, deterministic random stream and a bounded move budget. */
data class MatchBoard(
    val cells: List<Int>,
    val seed: Long,
    val movesLeft: Int = 20,
    val score: Int = 0,
    val combo: Int = 0,
    val lastCleared: Set<Int> = emptySet()
) {
    fun isValid() = cells.size == 36 && cells.all { it in 0..5 } &&
        movesLeft in 0..20 && score in 0..1_000_000 && combo in 0..32 &&
        lastCleared.all { it in 0..35 }
}

data class PuzzleReward(val mood: Int, val energy: Int)
data class PuzzleResult(val activityId: String, val score: Int, val mood: Int, val energy: Int)
