package com.lastpaycheck.domain.model

data class ExpansionProgress(
    val metrics: Map<String, Long> = emptyMap(),
    val claimedQuests: Set<String> = emptySet(),
    val achievements: Map<String, Long> = emptyMap(),
    val lastGiftDay: Long = -1,
    val lastGiftReward: String = ""
) {
    fun count(metric: String) = metrics[metric] ?: 0L
    fun isValid() = metrics.values.all { it >= 0 } && lastGiftDay in -1..3_652_500 &&
        achievements.values.all { it >= 0 } &&
        claimedQuests.all { id -> QuickQuests.all.any { it.id == id } } &&
        achievements.keys.all { id -> Achievements.all.any { it.id == id } }
}

data class ProgressGoal(
    val id: String,
    val metric: String,
    val target: Long,
    val rewardMinor: Long = 0,
    val rewardItemId: String? = null
) {
    fun status(progress: ExpansionProgress): QuestStatus = when {
        id in progress.claimedQuests -> QuestStatus.CLAIMED
        progress.count(metric) >= target -> QuestStatus.COMPLETED
        progress.count(metric) > 0 -> QuestStatus.IN_PROGRESS
        else -> QuestStatus.AVAILABLE
    }
}

enum class QuestStatus { AVAILABLE, IN_PROGRESS, COMPLETED, CLAIMED }

object QuickQuests {
    val all = listOf(
        ProgressGoal("boxes", "boxes", 10, 1_000, "poster"),
        ProgressGoal("perfect", "perfect", 1, 1_500, "shirt_work"),
        ProgressGoal("groceries", "groceries", 1, 500),
        ProgressGoal("course", "courses", 1, 1_000),
        ProgressGoal("race", "races", 1, 1_000),
        ProgressGoal("tokens", "tokens", 5, 1_000),
        ProgressGoal("income", "income", 20_000, 1_500),
        ProgressGoal("upgrade", "upgrades", 1, 1_000)
    )
}

object Achievements {
    val all = listOf(
        ProgressGoal("veteran", "shifts", 10),
        ProgressGoal("driver", "cleanRaces", 5),
        ProgressGoal("scholar", "courses", 5),
        ProgressGoal("cozy", "furniture", 5),
        ProgressGoal("collector", "cars", 3)
    )
}

sealed interface ExpansionAction {
    data class ClaimQuest(val id: String) : ExpansionAction
    data class OpenGift(val utcDay: Long) : ExpansionAction
    data class Customize(val action: CustomizationAction) : ExpansionAction
}

fun GameSession.repairCost(car: OwnedVehicle): Long = if ("driver" in expansion.achievements) {
    car.repairPrice / 100 * 95 + car.repairPrice % 100 * 95 / 100
} else {
    car.repairPrice
}
