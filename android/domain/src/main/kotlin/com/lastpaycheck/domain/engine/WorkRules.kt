package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.GameEffect
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.WarehouseBox
import com.lastpaycheck.domain.model.WorkKind
import com.lastpaycheck.domain.model.WorkPay
import com.lastpaycheck.domain.model.WorkProgress
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.domain.model.kind
import com.lastpaycheck.domain.repository.RandomSource

internal class WorkRules(private val random: RandomSource) {
    private val scenarios = WorkScenarioRules(random)
    fun interact(
        session: GameSession,
        shiftId: String,
        action: com.lastpaycheck.domain.model.WorkAction
    ) = scenarios.handle(session, shiftId, action)
    fun placeScenario(session: GameSession, shift: WorkShift, zone: BoxCategory) =
        scenarios.place(session, shift, zone)
    fun initialize(shift: WorkShift, seed: Long, now: Long): Pair<WorkShift, Long> {
        if (shift.kind != WorkKind.SORTING) return scenarios.initialize(shift, seed, now)
        var state = seed
        fun next(): BoxCategory {
            val draw = random.next(state, BoxCategory.entries.size)
            state = draw.nextState
            return BoxCategory.entries[draw.value]
        }
        val order = if (shift.kind == WorkKind.ORDERS) List(2) { next() } else emptyList()
        val queue = if (shift.kind == WorkKind.STREAMS) {
            List(3) { WarehouseBox("${shift.id}:queue:$it", next()) }
        } else {
            emptyList()
        }
        val progress = WorkProgress(
            version = 1,
            order = order,
            queue = queue,
            priorityIds = queue.take(1).map { it.id }.toSet(),
            lastArrivalGameMillis = now
        )
        val selected = when (shift.kind) {
            WorkKind.ORDERS -> shift.selectedBox.copy(category = order.first())
            WorkKind.STREAMS -> queue.first()
            else -> shift.selectedBox
        }
        return shift.copy(selectedBox = selected, work = progress) to state
    }

    fun place(session: GameSession, shift: WorkShift, zone: BoxCategory): GameTransition {
        val right = shift.selectedBox.category == zone
        val count = shift.processedBoxIds.size + 1
        val streak = if (right) shift.work.streak + 1 else 0
        var progress = shift.work.copy(
            streak = streak,
            peakStreak = maxOf(shift.work.peakStreak, streak),
            orderStreak = if (right) shift.work.orderStreak else 0
        )
        val unit = WorkPay.basePremium(shift.job)
        val priority = shift.selectedBox.id in progress.priorityIds
        val bonus = if (right) {
            unit * progress.multiplierPercent / 100 *
                (if (priority) 2 else 1)
        } else {
            0
        }
        progress = progress.copy(premiumMinor = Math.addExact(progress.premiumMinor, bonus))
        var seed = session.randomState
        fun box(id: String): WarehouseBox {
            val draw = random.next(seed, BoxCategory.entries.size)
            seed = draw.nextState
            return WarehouseBox(id, BoxCategory.entries[draw.value])
        }
        var selected = box("${shift.id}:speed:$count")
        if (shift.kind == WorkKind.ORDERS) {
            val position = if (right) progress.orderPosition + 1 else 0
            if (right && position < progress.order.size) {
                progress = progress.copy(orderPosition = position)
                selected = selected.copy(category = progress.order[position])
            } else {
                val completed = progress.completedOrders + if (right) 1 else 0
                val order = List((2 + completed / 3).coerceAtMost(4)) {
                    box("order:$it").category
                }
                progress = progress.copy(
                    order = order, orderPosition = 0,
                    completedOrders = completed,
                    orderStreak = if (right) progress.orderStreak + 1 else 0,
                    peakOrderStreak = maxOf(
                        progress.peakOrderStreak,
                        if (right) progress.orderStreak + 1 else 0
                    ),
                    premiumMinor = Math.addExact(progress.premiumMinor, if (right) unit * 3 else 0)
                )
                selected = selected.copy(category = order.first())
            }
        } else if (shift.kind == WorkKind.STREAMS) {
            val queue = progress.queue.drop(1)
            val appended = box("${shift.id}:queue:placed:$count")
            val nextQueue = queue.ifEmpty { listOf(appended) }
            val ids = progress.priorityIds.intersect(nextQueue.map { it.id }.toSet()) +
                if (count % 3 == 0 && nextQueue.any { it.id == appended.id }) {
                    setOf(appended.id)
                } else {
                    emptySet()
                }
            progress = progress.copy(queue = nextQueue, priorityIds = ids)
            selected = nextQueue.first()
        }
        val next = shift.copy(
            selectedBox = selected,
            correct = shift.correct + if (right) 1 else 0,
            errors = shift.errors + if (right) 0 else 1,
            processedBoxIds = shift.processedBoxIds + shift.selectedBox.id,
            boxPosition = 0.0,
            boxReadyAtGameMillis = session.clock.gameMillis +
                shift.job.durationHours * 10_000L,
            work = progress
        )
        return GameTransition(
            session.copy(activeActivity = next, randomState = seed),
            effect = GameEffect.Placement(right, shift.selectedBox.category, zone)
        )
    }

    fun advance(session: GameSession): GameSession {
        var shift = session.activeActivity as? WorkShift ?: return session
        if (shift.work.version == 2) return scenarios.advance(session)
        if (shift.work.version == 0 || shift.kind != WorkKind.STREAMS) return session
        var seed = session.randomState
        val interval = shift.job.durationHours * 120_000L
        while (session.clock.gameMillis - shift.work.lastArrivalGameMillis >= interval) {
            val at = shift.work.lastArrivalGameMillis + interval
            val draw = random.next(seed, BoxCategory.entries.size)
            seed = draw.nextState
            val box = WarehouseBox("${shift.id}:arrival:$at", BoxCategory.entries[draw.value])
            val overflow = shift.work.queue.size == 5
            val lost = if (overflow) shift.work.queue.first() else null
            val queue = (if (overflow) shift.work.queue.drop(1) else shift.work.queue) + box
            val priority = shift.work.priorityIds.intersect(queue.map { it.id }.toSet()) +
                if (at / interval % 3 == 0L) setOf(box.id) else emptySet()
            shift = shift.copy(
                selectedBox = queue.first(), errors = shift.errors + if (overflow) 1 else 0,
                processedBoxIds = shift.processedBoxIds + listOfNotNull(lost?.id),
                work = shift.work.copy(
                    queue = queue, priorityIds = priority,
                    lastArrivalGameMillis = at,
                    overflow = shift.work.overflow + if (overflow) 1 else 0,
                    streak = if (overflow) 0 else shift.work.streak
                )
            )
        }
        return session.copy(activeActivity = shift, randomState = seed)
    }
}
