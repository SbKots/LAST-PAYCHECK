package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.CargoFlows
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameEffect
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.PickingOrder
import com.lastpaycheck.domain.model.ShelfItem
import com.lastpaycheck.domain.model.WarehouseBox
import com.lastpaycheck.domain.model.WorkAction
import com.lastpaycheck.domain.model.WorkKind
import com.lastpaycheck.domain.model.WorkPay
import com.lastpaycheck.domain.model.WorkProgress
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.domain.model.failure
import com.lastpaycheck.domain.model.kind
import com.lastpaycheck.domain.repository.RandomSource

internal class WorkScenarioRules(private val random: RandomSource) {
    private fun order(shift: WorkShift, index: Int, now: Long): PickingOrder {
        val items = ShelfItem.entries
        val required = (0 until 2 + index % 2).associate {
            items[(index + it) % items.size] to 1 + (index + it) % 3
        }
        return PickingOrder(
            "${shift.id}:order:$index",
            required,
            deadline = now + shift.job.durationHours * 600_000L
        )
    }

    fun initialize(shift: WorkShift, seed: Long, now: Long): Pair<WorkShift, Long> {
        if (shift.kind == WorkKind.ORDERS) {
            val next = order(shift, 0, now)
            return shift.copy(
                selectedBox = WarehouseBox(next.id, BoxCategory.FOOD),
                work = WorkProgress(version = 2, picking = next, lastArrivalGameMillis = now)
            ) to seed
        }
        var state = seed
        val lanes = List(3) { lane ->
            List(2) { position ->
                val draw = random.next(state, BoxCategory.entries.size)
                state = draw.nextState
                WarehouseBox("${shift.id}:flow:$lane:$position", BoxCategory.entries[draw.value])
            }
        }
        val flows = CargoFlows(lanes, priority = setOf(lanes[2].first().id))
        return shift.copy(
            selectedBox = lanes.first().first(),
            work = WorkProgress(version = 2, flows = flows, lastArrivalGameMillis = now)
        ) to state
    }

    fun handle(
        session: GameSession,
        shiftId: String,
        action: WorkAction
    ): DomainResult<GameTransition> {
        val shift = session.activeActivity as? WorkShift ?: return failure(GameError.NoActiveShift)
        if (shift.id != shiftId || shift.work.version != 2) {
            return failure(GameError.InvalidInput("workScenario"))
        }
        var next = shift
        when (action) {
            is WorkAction.Pick -> {
                val order = shift.work.picking ?: return failure(GameError.InvalidInput("picking"))
                if (order.id != action.orderId || action.delta !in setOf(-1, 1)) {
                    return failure(GameError.InvalidInput("order"))
                }
                val quantity = (order.basket[action.item] ?: 0) + action.delta
                if (quantity !in 0..5) return failure(GameError.InvalidInput("quantity"))
                next = shift.copy(
                    work = shift.work.copy(
                        picking = order.copy(basket = order.basket + (action.item to quantity))
                    )
                )
            }
            is WorkAction.ConfirmOrder -> {
                val order = shift.work.picking ?: return failure(GameError.InvalidInput("picking"))
                if (order.id != action.orderId) return failure(GameError.BoxAlreadyPlaced)
                val correct = session.clock.gameMillis < order.deadline && ShelfItem.entries.all {
                    (order.required[it] ?: 0) == (order.basket[it] ?: 0)
                }
                next = finishOrder(shift, correct, session.clock.gameMillis)
            }
            is WorkAction.SelectFlow -> {
                val flows = shift.work.flows ?: return failure(GameError.InvalidInput("flows"))
                if (action.lane !in 0..2 || flows.lanes[action.lane].isEmpty()) {
                    return failure(GameError.InvalidInput("lane"))
                }
                next = shift.copy(
                    selectedBox = flows.lanes[action.lane].first(),
                    work = shift.work.copy(flows = flows.copy(selected = action.lane))
                )
            }
            is WorkAction.PauseFlow -> {
                val flows = shift.work.flows ?: return failure(GameError.InvalidInput("flows"))
                if (action.lane !in 0..2 || flows.paused != null ||
                    session.clock.gameMillis < flows.pauseReadyAt
                ) {
                    return failure(GameError.Busy)
                }
                val until = session.clock.gameMillis + shift.job.durationHours * 360_000L
                next = shift.copy(
                    work = shift.work.copy(
                        flows = flows.copy(
                            paused = action.lane, pausedUntil = until,
                            pauseReadyAt = until + shift.job.durationHours * 360_000L
                        )
                    )
                )
            }
        }
        return DomainResult.Success(
            GameTransition(
                session.copy(activeActivity = next),
                effect = if (action is WorkAction.ConfirmOrder) {
                    GameEffect.Placement(next.correct > shift.correct)
                } else {
                    GameEffect.Applied
                }
            )
        )
    }

    private fun finishOrder(shift: WorkShift, correct: Boolean, now: Long): WorkShift {
        val current = checkNotNull(shift.work.picking)
        val processed = shift.processedBoxIds + current.id
        val nextOrder = order(shift, processed.size, now)
        val streak = if (correct) shift.work.streak + 1 else 0
        val count = shift.work.completedOrders + if (correct) 1 else 0
        val bonus = if (correct) {
            WorkPay.basePremium(shift.job) * current.required.values.sum() *
                shift.work.multiplierPercent / 100
        } else {
            0
        }
        return shift.copy(
            correct = shift.correct + if (correct) 1 else 0,
            errors = shift.errors + if (correct) 0 else 1,
            selectedBox = WarehouseBox(nextOrder.id, BoxCategory.FOOD),
            processedBoxIds = processed,
            work = shift.work.copy(
                picking = nextOrder,
                completedOrders = count,
                streak = streak,
                peakStreak = maxOf(shift.work.peakStreak, streak),
                orderStreak = streak,
                peakOrderStreak = maxOf(shift.work.peakOrderStreak, streak),
                premiumMinor = Math.addExact(shift.work.premiumMinor, bonus)
            )
        )
    }

    fun place(
        session: GameSession,
        shift: WorkShift,
        zone: BoxCategory
    ): DomainResult<GameTransition> {
        val flows = shift.work.flows
            ?: return failure(GameError.InvalidInput("useOrderConfirmation"))
        val cargo = flows.lanes[flows.selected].firstOrNull()
            ?: return failure(GameError.InvalidInput("emptyFlow"))
        val right = cargo.category == zone
        val lanes = flows.lanes.mapIndexed { index, lane ->
            if (index == flows.selected) lane.drop(1) else lane
        }
        val selected = if (lanes[flows.selected].isNotEmpty()) {
            flows.selected
        } else {
            lanes.indexOfFirst { it.isNotEmpty() }.coerceAtLeast(0)
        }
        val streak = if (right) shift.work.streak + 1 else 0
        val bonus = if (right) {
            WorkPay.basePremium(shift.job) * shift.work.multiplierPercent / 100 *
                if (cargo.id in flows.priority) 2 else 1
        } else {
            0
        }
        val next = shift.copy(
            correct = shift.correct + if (right) 1 else 0,
            errors = shift.errors + if (right) 0 else 1,
            processedBoxIds = shift.processedBoxIds + cargo.id,
            selectedBox = lanes[selected].firstOrNull()
                ?: WarehouseBox(
                    "${shift.id}:waiting:${shift.processedBoxIds.size}", BoxCategory.FOOD
                ),
            boxReadyAtGameMillis = session.clock.gameMillis + shift.job.durationHours * 10_000L,
            work = shift.work.copy(
                flows = flows.copy(
                    lanes = lanes,
                    selected = selected,
                    priority = flows.priority - cargo.id
                ),
                streak = streak,
                peakStreak = maxOf(shift.work.peakStreak, streak),
                premiumMinor = Math.addExact(shift.work.premiumMinor, bonus)
            )
        )
        return DomainResult.Success(
            GameTransition(
                session.copy(activeActivity = next),
                effect = GameEffect.Placement(right, cargo.category, zone)
            )
        )
    }

    fun advance(session: GameSession): GameSession {
        var shift = session.activeActivity as? WorkShift ?: return session
        if (shift.work.version != 2) return session
        val now = session.clock.gameMillis
        shift.work.picking?.let {
            while (now >= checkNotNull(shift.work.picking).deadline) {
                shift = finishOrder(shift, false, checkNotNull(shift.work.picking).deadline)
            }
            return session.copy(activeActivity = shift)
        }
        var flows = shift.work.flows ?: return session
        val interval = shift.job.durationHours * 120_000L
        var seed = session.randomState
        while (now - shift.work.lastArrivalGameMillis >= interval) {
            val at = shift.work.lastArrivalGameMillis + interval
            val laneIndex = (at / interval % 3).toInt()
            val draw = random.next(seed, BoxCategory.entries.size)
            seed = draw.nextState
            val box = WarehouseBox("${shift.id}:flow-arrival:$at", BoxCategory.entries[draw.value])
            val lane = flows.lanes[laneIndex]
            val pausedAtArrival = laneIndex == flows.paused && at < flows.pausedUntil
            val lost = if (!pausedAtArrival && lane.size == 4) lane.first() else null
            val replacement = if (pausedAtArrival) {
                lane
            } else {
                (if (lost != null) lane.drop(1) else lane) + box
            }
            val lanes = flows.lanes.mapIndexed { i, list ->
                if (i == laneIndex) replacement else list
            }
            val validIds = lanes.flatten().map { it.id }.toSet()
            flows = flows.copy(
                lanes = lanes,
                priority = (
                    flows.priority + if (at / interval % 4 == 0L) setOf(box.id) else emptySet()
                    )
                    .intersect(validIds)
            )
            shift = shift.copy(
                errors = shift.errors + if (lost != null) 1 else 0,
                processedBoxIds = shift.processedBoxIds + listOfNotNull(lost?.id),
                work = shift.work.copy(
                    lastArrivalGameMillis = at,
                    overflow = shift.work.overflow + if (lost != null) 1 else 0,
                    streak = if (lost != null) 0 else shift.work.streak
                )
            )
        }
        val selected = if (flows.lanes[flows.selected].isNotEmpty()) {
            flows.selected
        } else {
            flows.lanes.indexOfFirst { it.isNotEmpty() }.coerceAtLeast(0)
        }
        flows = flows.copy(
            selected = selected, paused = flows.paused.takeIf { now < flows.pausedUntil }
        )
        return session.copy(
            randomState = seed,
            activeActivity = shift.copy(
                selectedBox = flows.lanes[selected].firstOrNull() ?: shift.selectedBox,
                work = shift.work.copy(flows = flows)
            )
        )
    }
}
