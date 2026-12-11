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
    val rewardItemId: String? = null,
    val rewardExperience: Int = 0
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
        ProgressGoal("upgrade", "upgrades", 1, 1_000),
        ProgressGoal("work-streak", "workStreak", 15, 500, rewardExperience = 10),
        ProgressGoal("work-orders", "workOrders", 3, 800, rewardExperience = 15),
        ProgressGoal("work-double", "workDouble", 1, 800, "hat_cap", 10),
        ProgressGoal("work-speed", "workSpeed", 1, 500, rewardExperience = 10),
        ProgressGoal("work-promotion", "workPromotion", 1, 1_000, rewardExperience = 15)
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
    data class PuzzleFinish(val activityId: String) : ExpansionAction
    data class PuzzleSwap(val activityId: String, val first: Int, val second: Int) : ExpansionAction
}

fun GameSession.repairCost(car: OwnedVehicle): Long = if ("driver" in expansion.achievements) {
    marketPrice(car.repairPrice) / 100 * 95 + marketPrice(car.repairPrice) % 100 * 95 / 100
} else {
    marketPrice(car.repairPrice)
}
