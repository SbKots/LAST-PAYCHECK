package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.BankEntry
import com.lastpaycheck.domain.model.BankEntryKind
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.PaymentSource
import com.lastpaycheck.domain.model.RaceOutcome
import com.lastpaycheck.domain.model.RaceRecord
import com.lastpaycheck.domain.model.RaceResult
import com.lastpaycheck.domain.model.RaceState
import com.lastpaycheck.domain.model.SessionStatus
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.VehicleAction
import com.lastpaycheck.domain.model.VehicleFailure
import com.lastpaycheck.domain.model.VehicleUpgrade
import com.lastpaycheck.domain.model.failure
import com.lastpaycheck.domain.model.marketPrice
import com.lastpaycheck.domain.model.repairCost
import com.lastpaycheck.domain.model.saleQuote
import com.lastpaycheck.domain.model.upgradeCost
import kotlin.math.abs
import kotlin.math.min

/**
 * Applies vehicle commands and deterministic race steps to domain snapshots. Resolving a race clears
 * the active race and emits one prize journal entry through the transition ledger; rendering never pays.
 */
internal class VehicleRules {
    fun handle(
        session: GameSession,
        key: OperationKey,
        command: GameCommand.Vehicle,
        ledger: Ledger
    ): DomainResult<GameTransition> {
        val progress = session.vehicles
        val action = command.action
        if (session.activeActivity != null) return failure(GameError.Busy)
        if (progress.race != null && action !is VehicleAction.Drive &&
            action !is VehicleAction.Abandon && action !is VehicleAction.Steer
        ) {
            return failure(GameError.Busy)
        }
        var cars = progress.garage
        var next = progress
        var money = session.player.moneyMinor
        var bankBalance = session.bank.balanceMinor
        var bankEntries = session.bank.entries
        val bankPayment = when (action) {
            is VehicleAction.Buy -> action.source == PaymentSource.BANK
            is VehicleAction.Upgrade -> action.source == PaymentSource.BANK
            else -> false
        }
        if (bankPayment && !session.bank.opened) {
            return failure(
                GameError.InvalidInput("bankClosed")
            )
        }
        fun charge(amount: Long, category: TransactionCategory): Boolean {
            if (amount > if (bankPayment) bankBalance else money) return false
            if (bankPayment) bankBalance -= amount else money -= amount
            if (bankPayment) {
                bankEntries = (
                    bankEntries + BankEntry(
                        "${key.id}:purchase",
                        session.clock.gameMillis, BankEntryKind.PURCHASE, amount
                    )
                    ).takeLast(200)
            }
            ledger.record(session, category, -amount)
            return true
        }
        fun insufficient(amount: Long) = failure(
            GameError.InsufficientFunds(
                amount,
                if (bankPayment) bankBalance else money
            )
        )
        fun car(id: String) = cars.find { it.definition.id == id }
        when (action) {
            is VehicleAction.Buy -> {
                if (car(action.modelId) != null) return vehicleFailure(VehicleFailure.ALREADY_OWNED)
                val definition = command.catalog?.vehicles?.find { it.id == action.modelId }
                    ?: return failure(GameError.NotFound(action.modelId))
                val price = session.marketPrice(definition.priceMinor)
                if (action.quotedPriceMinor != null && action.quotedPriceMinor != price) {
                    return failure(GameError.PriceChanged(price))
                }
                if (!charge(
                        session.marketPrice(definition.priceMinor),
                        TransactionCategory.CAR_PURCHASE
                    )
                ) {
                    return insufficient(session.marketPrice(definition.priceMinor))
                }
                cars = cars + OwnedVehicle(
                    definition, purchasePriceMinor = session.marketPrice(definition.priceMinor),
                    purchaseId = key.id
                )
                next = next.copy(
                    activeVehicleId = next.activeVehicleId ?: definition.id,
                    everOwnedModelIds = progress.collectedModels + definition.id
                )
            }
            is VehicleAction.Sell -> {
                val owned = car(action.modelId) ?: return vehicleFailure(VehicleFailure.NOT_OWNED)
                if (action.purchaseId != null && action.purchaseId != owned.purchaseId) {
                    return failure(GameError.InvalidInput("staleOwnership"))
                }
                val quote = session.saleQuote(owned)
                if (quote.payoutMinor != action.quotedPayoutMinor) {
                    return failure(GameError.PriceChanged(quote.payoutMinor))
                }
                money = Math.addExact(money, quote.payoutMinor)
                Math.addExact(money, bankBalance)
                next = next.copy(everOwnedModelIds = progress.collectedModels)
                ledger.record(session, TransactionCategory.CAR_SALE, quote.payoutMinor)
                cars = cars.filterNot { it.definition.id == action.modelId }
                if (next.activeVehicleId == action.modelId) {
                    next = next.copy(activeVehicleId = cars.firstOrNull()?.definition?.id)
                }
            }
            is VehicleAction.Select -> {
                if (car(action.modelId) == null) return vehicleFailure(VehicleFailure.NOT_OWNED)
                next = next.copy(activeVehicleId = action.modelId)
            }
            is VehicleAction.Upgrade -> {
                val owned = car(action.modelId) ?: return vehicleFailure(VehicleFailure.NOT_OWNED)
                val level = owned.level(action.part)
                if (level >= 3) return vehicleFailure(VehicleFailure.MAX_UPGRADE)
                val price = session.upgradeCost(owned, action.part)
                if (action.quotedPriceMinor != null && action.quotedPriceMinor != price) {
                    return failure(GameError.PriceChanged(price))
                }
                if (!charge(price, TransactionCategory.CAR_UPGRADE)) return insufficient(price)
                cars = cars.map {
                    if (it == owned) {
                        it.copy(upgrades = it.upgrades + (action.part to level + 1))
                    } else {
                        it
                    }
                }
            }
            is VehicleAction.Repair -> {
                val owned = car(action.modelId) ?: return vehicleFailure(VehicleFailure.NOT_OWNED)
                if (owned.condition == 100) return failure(GameError.InvalidInput("condition"))
                val price = session.repairCost(owned)
                if (action.quotedPriceMinor != null && action.quotedPriceMinor != price) {
                    return failure(GameError.PriceChanged(price))
                }
                if (!charge(price, TransactionCategory.CAR_REPAIR)) {
                    return insufficient(session.repairCost(owned))
                }
                cars = cars.map { if (it == owned) it.copy(condition = 100) else it }
            }
            is VehicleAction.StartRace -> {
                val owned = progress.activeVehicle
                    ?: return vehicleFailure(VehicleFailure.NO_ACTIVE_CAR)
                val definition = command.catalog?.races?.find { it.id == action.eventId }
                    ?: return failure(GameError.NotFound(action.eventId))
                if (progress.wins < definition.requiredWins) {
                    return vehicleFailure(VehicleFailure.RACE_LOCKED)
                }
                if (owned.condition < definition.requiredCondition) {
                    return vehicleFailure(
                        VehicleFailure.DAMAGED
                    )
                }
                if (!charge(definition.entryFeeMinor, TransactionCategory.RACE_ENTRY)) {
                    return insufficient(definition.entryFeeMinor)
                }
                next = next.copy(race = RaceState(key.id, definition, owned.definition.id))
            }
            is VehicleAction.Drive -> {
                val race = progress.race?.takeIf { it.id == action.raceId }
                    ?: return vehicleFailure(VehicleFailure.NO_RACE)
                if (action.laneDelta !in -1..1) return failure(GameError.InvalidInput("laneDelta"))
                val owned = checkNotNull(progress.activeVehicle)
                if (action.laneDelta != 0 &&
                    race.elapsedMillis - race.lastSteerMillis < owned.steeringCooldownMillis
                ) {
                    return vehicleFailure(VehicleFailure.STEERING_WAIT)
                }
                next = next.copy(
                    race = race.copy(
                        lane = (race.lane + action.laneDelta).coerceIn(0, 2),
                        targetPosition = if (action.laneDelta == 0) {
                            race.targetPosition
                        } else {
                            (race.lane + action.laneDelta).coerceIn(0, 2).toDouble()
                        },
                        previousLane = if (action.laneDelta != 0) race.lane else race.previousLane,
                        braking = action.braking,
                        lastSteerMillis = if (action.laneDelta != 0) {
                            race.elapsedMillis
                        } else {
                            race.lastSteerMillis
                        }
                    )
                )
            }
            is VehicleAction.Steer -> {
                val race = progress.race?.takeIf { it.id == action.raceId }
                    ?: return vehicleFailure(VehicleFailure.NO_RACE)
                if (action.normalized !in -1.0..1.0) {
                    return failure(GameError.InvalidInput("steering"))
                }
                val target = action.normalized + 1.0
                next = next.copy(
                    race = race.copy(
                        targetPosition = target,
                        lane = kotlin.math.round(target).toInt().coerceIn(0, 2)
                    )
                )
            }
            is VehicleAction.Abandon -> {
                val race = progress.race?.takeIf { it.id == action.raceId }
                    ?: return vehicleFailure(VehicleFailure.NO_RACE)
                return DomainResult.Success(finish(session, race, RaceOutcome.ABANDONED, ledger))
            }
        }
        return DomainResult.Success(
            GameTransition(
                session.copy(
                    bank = session.bank.copy(balanceMinor = bankBalance, entries = bankEntries),
                    player = session.player.copy(moneyMinor = money),
                    vehicles = next.copy(garage = cars),
                    customization = if (action is VehicleAction.Sell) {
                        session.customization.copy(
                            cars = session.customization.cars - action.modelId
                        )
                    } else {
                        session.customization
                    }
                ),
                ledger.transactions
            )
        )
    }

    fun advance(session: GameSession, elapsedMillis: Long, ledger: Ledger): GameSession {
        var race = session.vehicles.race ?: return session
        if (session.status == SessionStatus.FINISHED) {
            return finish(session, race, RaceOutcome.HEALTH, ledger).session
        }
        var owned = checkNotNull(session.vehicles.activeVehicle)
        var remaining =
            min(elapsedMillis, race.definition.limitSeconds * 1000L - race.elapsedMillis)
        var current = session
        while (remaining > 0) {
            val millis = min(100L, remaining)
            val seconds = millis / 1000.0
            val delta = race.targetPosition - race.position
            val step = min(abs(delta), 800.0 / owned.steeringCooldownMillis * seconds)
            val position = (race.position + kotlin.math.sign(delta) * step).coerceIn(0.0, 2.0)
            val crossed = abs(kotlin.math.round(position).toInt() - race.collisionLane)
            val collisionLane = kotlin.math.round((position + race.position) * 0.5).toInt()
            var speed = if (race.braking) {
                (race.speedMps - owned.braking * seconds).coerceAtLeast(0.0)
            } else {
                (race.speedMps + owned.acceleration * seconds).coerceAtMost(
                    min(owned.maxSpeedKmh, race.definition.speedLimitKmh.toDouble()) / 3.6
                )
            }
            val distance = min(
                race.definition.lengthMeters.toDouble(),
                race.distanceMeters + (speed + race.speedMps) * 0.5 * seconds
            )
            val hits = race.definition.obstacles.count {
                it.distanceMeters > race.distanceMeters &&
                    it.distanceMeters <= distance && it.lane == collisionLane
            }
            if (hits > 0) {
                val damage = (
                    20 - owned.level(VehicleUpgrade.RELIABILITY) * 3 -
                        (if (race.braking) owned.level(VehicleUpgrade.BRAKES) * 2 else 0)
                    ).coerceAtLeast(5)
                owned = owned.copy(condition = (owned.condition - damage * hits).coerceAtLeast(0))
                speed *= 0.35
            }
            val collected = race.definition.pickups.filter {
                it.id !in race.collectedPickupIds && it.distanceMeters > race.distanceMeters &&
                    it.distanceMeters <= distance && it.lane == collisionLane
            }.map { it.id }
            race = race.copy(
                elapsedMillis = race.elapsedMillis + millis, distanceMeters = distance,
                speedMps = speed,
                collisions = (race.collisions + hits).coerceAtMost(race.definition.collisionLimit),
                collectedPickupIds = race.collectedPickupIds + collected,
                streak = (if (hits > 0) 0 else race.streak) + collected.size,
                peakStreak = maxOf(
                    race.peakStreak,
                    (if (hits > 0) 0 else race.streak) + collected.size
                ),
                position = position,
                steers = (race.steers + crossed).coerceAtMost(100_000)
            )
            current = current.copy(
                vehicles = current.vehicles.copy(
                    race = race,
                    garage = current.vehicles.garage.map {
                        if (it.definition.id == owned.definition.id) owned else it
                    }
                )
            )
            val outcome = when {
                race.collisions >= race.definition.collisionLimit ||
                    owned.condition == 0 -> RaceOutcome.CRASHED
                distance >= race.definition.lengthMeters -> {
                    when {
                        race.collectedPickupIds.size < race.definition.requiredPickups ->
                            RaceOutcome.TOKENS_MISSED
                        race.definition.requiredClean && race.collisions > 0 ||
                            race.peakStreak < race.definition.requiredStreak ||
                            race.steers < race.definition.requiredSteers ->
                            RaceOutcome.CHALLENGE_MISSED
                        else -> RaceOutcome.WON
                    }
                }
                race.elapsedMillis >= race.definition.limitSeconds * 1000L -> RaceOutcome.TIMEOUT
                else -> null
            }
            if (outcome != null) return finish(current, race, outcome, ledger).session
            remaining -= millis
        }
        return current
    }

    private fun finish(
        session: GameSession,
        race: RaceState,
        outcome: RaceOutcome,
        ledger: Ledger
    ): GameTransition {
        val base = if (outcome == RaceOutcome.WON) race.definition.rewardMinor else 0
        val bonus = if (outcome == RaceOutcome.WON) race.pendingBonusMinor else 0
        val reward = Math.addExact(base, bonus)
        ledger.record(session, TransactionCategory.RACE_PRIZE, reward)
        val result = RaceResult(
            race.id,
            race.definition.id,
            race.vehicleId,
            outcome,
            race.elapsedMillis,
            race.collisions,
            reward,
            base,
            bonus,
            race.collectedPickupIds.size,
            race.streak
        )
        val progress = session.vehicles
        val old = progress.records[race.definition.id] ?: RaceRecord()
        val record = old.copy(
            attempts = Math.addExact(old.attempts, 1),
            bestWinMillis = if (outcome == RaceOutcome.WON) {
                minOf(old.bestWinMillis ?: Long.MAX_VALUE, race.elapsedMillis.coerceAtLeast(1))
            } else {
                old.bestWinMillis
            },
            mostTokens = maxOf(old.mostTokens, race.collectedPickupIds.size),
            bestStreak = maxOf(old.bestStreak, race.peakStreak),
            mostSteers = maxOf(old.mostSteers, race.steers),
            farthestMeters = maxOf(old.farthestMeters, race.distanceMeters.toInt())
        )
        return GameTransition(
            session.copy(
                player = session.player.copy(
                    moneyMinor = Math.addExact(session.player.moneyMinor, reward)
                ),
                vehicles = progress.copy(
                    race = null,
                    history = (progress.history + result).takeLast(100),
                    completed = Math.addExact(progress.completed, 1),
                    wins = Math.addExact(progress.wins, if (outcome == RaceOutcome.WON) 1 else 0),
                    records = progress.records + (race.definition.id to record)
                )
            ),
            ledger.transactions
        )
    }

    private fun vehicleFailure(reason: VehicleFailure) = failure(GameError.Vehicle(reason))
}
