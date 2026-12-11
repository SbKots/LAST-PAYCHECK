package com.lastpaycheck.domain.model

enum class WorkKind { SORTING, ORDERS, STREAMS }

data class WorkProgress(
    val version: Int = 0,
    val streak: Int = 0,
    val peakStreak: Int = 0,
    val premiumMinor: Long = 0,
    val order: List<BoxCategory> = emptyList(),
    val orderPosition: Int = 0,
    val completedOrders: Int = 0,
    val queue: List<WarehouseBox> = emptyList(),
    val priorityIds: Set<String> = emptySet(),
    val lastArrivalGameMillis: Long = 0,
    val overflow: Int = 0,
    val orderStreak: Int = 0,
    val peakOrderStreak: Int = 0,
    val picking: PickingOrder? = null,
    val flows: CargoFlows? = null
) {
    val multiplierPercent get() = when {
        streak >= 15 -> 200
        streak >= 10 -> 150
        streak >= 5 -> 120
        else -> 100
    }
    fun isValid() = version in 0..2 && streak >= 0 && peakStreak >= streak &&
        premiumMinor >= 0 && order.size <= 4 && orderPosition in 0..order.size &&
        completedOrders >= 0 && queue.size <= 5 &&
        queue.map { it.id }.distinct().size == queue.size &&
        priorityIds.all { id -> queue.any { it.id == id } } &&
        lastArrivalGameMillis >= 0 && overflow >= 0 && orderStreak >= 0 &&
        peakOrderStreak >= orderStreak &&
        (picking == null || picking.isValid()) && (flows == null || flows.isValid()) &&
        (version != 2 || ((picking != null) xor (flows != null)))
}

val WorkShift.kind: WorkKind get() = when (job.id) {
    "warehouse-picker" -> WorkKind.ORDERS
    "warehouse-senior" -> WorkKind.STREAMS
    else -> WorkKind.SORTING
}

data class WorkRecords(
    val shifts: Long = 0,
    val mostCorrect: Int = 0,
    val highestWageMinor: Long = 0,
    val bestStreak: Int = 0,
    val fewestErrors: Int? = null
) {
    fun isValid() = shifts >= 0 && mostCorrect >= 0 && highestWageMinor >= 0 &&
        bestStreak >= 0 && (fewestErrors == null || fewestErrors >= 0)
}

object WorkPay {
    fun basePremium(job: Job): Long = (job.bonusCapMinor / 100).coerceAtLeast(1)

    fun preview(shift: WorkShift, veteran: Boolean = false): Long {
        val duration = shift.job.durationHours * GAME_HOUR_MILLIS
        val elapsed = duration - shift.remainingGameMillis
        val base = shift.job.basePayMinor.toBigInteger() * elapsed.toBigInteger() *
            minOf(shift.correct, 10).toBigInteger() / (duration.toBigInteger() * 10.toBigInteger())
        val sum = indexedWage(
            (base + shift.work.premiumMinor.toBigInteger()).toBigDecimal(),
            shift.wageFactor
        ).toBigInteger()
        val boosted = if (veteran) sum * 110.toBigInteger() / 100.toBigInteger() else sum
        if (boosted.bitLength() > 63) throw ArithmeticException("Wage exceeds Long range")
        return boosted.toLong()
    }
}
