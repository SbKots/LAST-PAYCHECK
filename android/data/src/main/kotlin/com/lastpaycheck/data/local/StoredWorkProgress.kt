package com.lastpaycheck.data.local

import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.WarehouseBox
import com.lastpaycheck.domain.model.WorkProgress
import com.lastpaycheck.domain.model.WorkRecords
import kotlinx.serialization.Serializable

@Serializable
internal data class StoredWorkProgress(
    val version: Int = 0,
    val streak: Int = 0,
    val peak: Int = 0,
    val premium: Long = 0,
    val order: List<BoxCategory> = emptyList(),
    val position: Int = 0,
    val orders: Int = 0,
    val queue: List<StoredWorkBox> = emptyList(),
    val priority: Set<String> = emptySet(),
    val arrival: Long = 0,
    val overflow: Int = 0,
    val orderStreak: Int = 0,
    val peakOrderStreak: Int = 0,
    val picking: StoredPicking? = null,
    val flows: StoredFlows? = null
)

@Serializable
internal data class StoredWorkBox(val id: String, val category: BoxCategory)

internal fun WorkProgress.toStoredWork() = StoredWorkProgress(
    version, streak, peakStreak,
    premiumMinor, order, orderPosition, completedOrders,
    queue.map { StoredWorkBox(it.id, it.category) }, priorityIds, lastArrivalGameMillis, overflow,
    orderStreak, peakOrderStreak,
    picking?.let { StoredPicking(it.id, it.required, it.basket, it.deadline) },
    flows?.let { f ->
        StoredFlows(
            f.lanes.map { lane -> lane.map { StoredWorkBox(it.id, it.category) } },
            f.selected,
            f.priority,
            f.paused,
            f.pausedUntil,
            f.pauseReadyAt
        )
    }
)

internal fun StoredWorkProgress.toWork() = WorkProgress(
    version, streak, peak, premium, order,
    position, orders, queue.map { WarehouseBox(it.id, it.category) }, priority, arrival, overflow,
    orderStreak, peakOrderStreak,
    picking?.let {
        com.lastpaycheck.domain.model.PickingOrder(it.id, it.required, it.basket, it.deadline)
    },
    flows?.let { f ->
        com.lastpaycheck.domain.model.CargoFlows(
            f.lanes.map { lane -> lane.map { WarehouseBox(it.id, it.category) } },
            f.selected,
            f.priority,
            f.paused,
            f.pausedUntil,
            f.pauseReadyAt
        )
    }
)

@Serializable
internal data class StoredWorkRecords(
    val shifts: Long = 0,
    val mostCorrect: Int = 0,
    val wage: Long = 0,
    val streak: Int = 0,
    val errors: Int? = null
)

internal fun WorkRecords.toStoredRecords() = StoredWorkRecords(
    shifts,
    mostCorrect,
    highestWageMinor,
    bestStreak,
    fewestErrors
)

internal fun StoredWorkRecords.toWorkRecords() = WorkRecords(
    shifts,
    mostCorrect,
    wage,
    streak,
    errors
)

@Serializable
internal data class StoredPicking(
    val id: String,
    val required: Map<com.lastpaycheck.domain.model.ShelfItem, Int>,
    val basket: Map<com.lastpaycheck.domain.model.ShelfItem, Int>,
    val deadline: Long
)

@Serializable
internal data class StoredFlows(
    val lanes: List<List<StoredWorkBox>>,
    val selected: Int,
    val priority: Set<String>,
    val paused: Int?,
    val pausedUntil: Long,
    val pauseReadyAt: Long
)
