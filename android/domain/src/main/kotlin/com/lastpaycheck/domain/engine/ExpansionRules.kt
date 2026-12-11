package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.Achievements
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.FinancialTransaction
import com.lastpaycheck.domain.model.GAME_HOUR_MILLIS
import com.lastpaycheck.domain.model.GameEffect
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.QuickQuests
import com.lastpaycheck.domain.model.RaceOutcome
import com.lastpaycheck.domain.model.TimedActivity
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.domain.model.failure
import com.lastpaycheck.domain.model.map

internal object ExpansionRules {
    fun reconcile(session: GameSession): GameSession {
        val rewards = QuickQuests.all.filter { it.id in session.expansion.claimedQuests }
            .mapNotNull { it.rewardItemId }.toSet()
        val collector = if ("collector" in session.expansion.achievements) {
            setOf("garage_banner")
        } else {
            emptySet()
        }
        val owned = session.customization.owned + rewards + collector
        return session.copy(customization = session.customization.copy(owned = owned))
    }
    fun restore(session: GameSession, journal: List<FinancialTransaction>): GameSession {
        val metrics = session.expansion.metrics.toMutableMap()
        fun known(id: String, value: Long) {
            metrics[id] = maxOf(metrics[id] ?: 0, value)
        }
        known("cars", session.vehicles.collectedModels.size.toLong())
        known(
            "races",
            session.vehicles.history.count {
                it.outcome == RaceOutcome.WON || it.outcome == RaceOutcome.TOKENS_MISSED
            }.toLong()
        )
        known(
            "cleanRaces",
            session.vehicles.history.count {
                it.outcome == RaceOutcome.WON && it.collisions == 0
            }.toLong()
        )
        val wages = journal.filter { it.category == TransactionCategory.WAGE && it.amountMinor > 0 }
        val income = wages.fold(0L) { total, record ->
            if (Long.MAX_VALUE - total < record.amountMinor) {
                Long.MAX_VALUE
            } else {
                total + record.amountMinor
            }
        }
        known("income", income)
        metrics["history-restored"] = 1
        val restored = session.copy(expansion = session.expansion.copy(metrics = metrics))
        return track(session, GameTransition(restored)).session
    }
    fun track(before: GameSession, transition: GameTransition): GameTransition {
        val next = transition.session
        var progress = next.expansion
        val metrics = progress.metrics.toMutableMap()
        fun add(id: String, count: Long) {
            if (count > 0) {
                val old = metrics[id] ?: 0
                metrics[id] = if (Long.MAX_VALUE - old < count) Long.MAX_VALUE else old + count
            }
        }
        val effect = transition.effect
        val shiftProgress = (next.activeActivity as? WorkShift)?.work
        if (shiftProgress != null) {
            metrics["workStreak"] = maxOf(
                metrics["workStreak"] ?: 0, shiftProgress.peakStreak.toLong()
            )
            metrics["workOrders"] = maxOf(
                metrics["workOrders"] ?: 0,
                shiftProgress.peakOrderStreak.toLong()
            )
            val active = next.activeActivity as WorkShift
            if (active.correct >= 10 && active.job.durationHours * GAME_HOUR_MILLIS -
                active.remainingGameMillis <= active.job.durationHours * GAME_HOUR_MILLIS / 9
            ) {
                add("workSpeed", 1)
            }
        }
        add("workPromotion", (next.player.level - before.player.level).toLong())
        if (effect is GameEffect.Placement && effect.correct) add("boxes", 1)
        if (effect is GameEffect.ShiftFinished) {
            val shift = before.activeActivity as? WorkShift
            val full = shift != null && (
                shift.work.version == 0 &&
                    effect.result.correct + effect.result.errors >= shift.targetBoxes ||
                    effect.result.workedGameMillis >= shift.job.durationHours * GAME_HOUR_MILLIS
                )
            if (full) {
                add("shifts", 1)
                if ((shift?.work?.streak ?: 0) >= 15) add("workDouble", 1)
                if (effect.result.errors == 0 && effect.result.correct > 0) add("perfect", 1)
            }
        }
        if (before.activeActivity is TimedActivity.Course && next.activeActivity == null) {
            add("courses", 1)
        }
        metrics["cars"] = maxOf(metrics["cars"] ?: 0L, next.vehicles.collectedModels.size.toLong())

        val newResults = next.vehicles.history.filter { result ->
            before.vehicles.history.none { it.raceId == result.raceId }
        }
        add(
            "races",
            newResults.count {
                it.outcome == RaceOutcome.WON || it.outcome == RaceOutcome.TOKENS_MISSED ||
                    it.outcome == RaceOutcome.CHALLENGE_MISSED
            }.toLong()
        )
        add(
            "cleanRaces",
            newResults.count {
                it.outcome == RaceOutcome.WON && it.collisions == 0
            }.toLong()
        )
        val oldTokens = before.vehicles.race?.collectedPickupIds?.size ?: 0
        val tokens = next.vehicles.race?.collectedPickupIds?.size
            ?: newResults.lastOrNull()?.collected ?: 0
        add("tokens", (tokens - oldTokens).toLong())
        transition.transactions.forEach {
            when (it.category) {
                TransactionCategory.WAGE -> add("income", it.amountMinor)
                TransactionCategory.PURCHASE -> add("groceries", 1)
                TransactionCategory.CAR_UPGRADE -> add("upgrades", 1)
                TransactionCategory.FURNITURE -> add("furniture", 1)
                else -> Unit
            }
        }
        val earned = Achievements.all.filter { (metrics[it.metric] ?: 0) >= it.target }
            .associate { it.id to next.clock.gameMillis }
        progress = progress.copy(metrics = metrics, achievements = earned + progress.achievements)
        val style = if ("collector" in progress.achievements) {
            next.customization.copy(owned = next.customization.owned + "garage_banner")
        } else {
            next.customization
        }
        return transition.copy(
            session = reconcile(next.copy(expansion = progress, customization = style))
        )
    }

    fun handle(
        session: GameSession,
        action: ExpansionAction,
        ledger: Ledger
    ): DomainResult<GameTransition> {
        val progress = session.expansion
        var next = session
        var reward = 0L
        when (action) {
            is ExpansionAction.PuzzleFinish -> return failure(
                GameError.InvalidInput("puzzleFinish")
            )
            is ExpansionAction.PuzzleSwap -> {
                val puzzle = (session.activeActivity as? TimedActivity.Puzzle)
                    ?.takeIf { it.id == action.activityId }
                    ?: return failure(GameError.InvalidInput("puzzleActivity"))
                return com.lastpaycheck.domain.usecase.MatchThreeGame.swap(
                    puzzle.board,
                    action.first,
                    action.second
                ).map { board ->
                    GameTransition(
                        session.copy(activeActivity = puzzle.copy(board = board)),
                        ledger.transactions
                    )
                }
            }
            is ExpansionAction.Customize -> return CustomizationRules.handle(
                session,
                action.action,
                ledger
            )
            is ExpansionAction.ClaimQuest -> {
                val quest = QuickQuests.all.find { it.id == action.id }
                    ?: return failure(GameError.NotFound(action.id))
                if (action.id in progress.claimedQuests ||
                    progress.count(quest.metric) < quest.target
                ) {
                    return failure(GameError.InvalidInput("quest"))
                }
                reward = quest.rewardMinor
                next = next.copy(
                    player = next.player.copy(
                        experience = Math.addExact(next.player.experience, quest.rewardExperience)
                    )
                )
                next = next.copy(
                    customization = next.customization.copy(
                        owned = next.customization.owned + listOfNotNull(quest.rewardItemId)
                    )
                )
                next = next.copy(
                    expansion = progress.copy(
                        claimedQuests = progress.claimedQuests + action.id
                    )
                )
            }
            is ExpansionAction.OpenGift -> {
                if (action.utcDay !in 0..3_652_500 || action.utcDay <= progress.lastGiftDay) {
                    return failure(GameError.InvalidInput("giftDay"))
                }
                val state = session.randomState * 6364136223846793005L + 1442695040888963407L
                val kind = ((state ushr 1) % 6).toInt()
                val label = when (kind) {
                    0 -> {
                        reward = 2_000
                        "money"
                    }
                    1 -> {
                        next = next.copy(inventory = next.inventory.add("meal", 1))
                        "food"
                    }
                    2 -> {
                        next = next.copy(
                            player = next.player.copy(
                                experience = Math.addExact(next.player.experience, 10)
                            )
                        )
                        "experience"
                    }
                    else -> {
                        val item = listOf("plant", "shirt_gold", "wheels_sport")[kind - 3]
                        if (item in next.customization.owned) {
                            reward = 500
                            "money_small"
                        } else {
                            next = next.copy(
                                customization = next.customization.copy(
                                    owned = next.customization.owned + item
                                )
                            )
                            "item:$item"
                        }
                    }
                }
                next = next.copy(
                    randomState = state,
                    expansion = progress.copy(
                        lastGiftDay = action.utcDay, lastGiftReward = label
                    )
                )
            }
        }
        if (reward > 0) {
            next = next.copy(
                player = next.player.copy(
                    moneyMinor = Math.addExact(next.player.moneyMinor, reward)
                )
            )
            ledger.record(next, TransactionCategory.REWARD, reward)
        }
        return DomainResult.Success(GameTransition(next, ledger.transactions))
    }
}
