package com.lastpaycheck.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/** A two-week review against the pinned price baseline, never compounded with earlier wages. */
data class WageIndexation(val period: Long = 0, val factor: BigDecimal = BigDecimal.ONE) {
    fun isValid() = period >= 0 && factor >= BigDecimal.ONE && factor.toDouble().isFinite()

    fun at(market: MarketState): WageIndexation {
        val due = market.weeksApplied / 2
        if (due <= period) return this
        val priceIndex = BigDecimal.valueOf(
            market.copy(weeksApplied = due * 2).price(1_000_000_000),
            9
        )
        val target = (BigDecimal.ONE + (priceIndex - BigDecimal.ONE) * BigDecimal("0.70"))
            .setScale(9, RoundingMode.HALF_UP).max(BigDecimal.ONE)
        return WageIndexation(due, target.max(factor))
    }

    fun apply(baseMinor: Long) = indexedWage(baseMinor.toBigDecimal(), factor)
}

internal fun indexedWage(amount: BigDecimal, factor: BigDecimal): Long =
    amount.multiply(factor).setScale(0, RoundingMode.HALF_UP).longValueExact()

fun GameSession.currentWageIndexation() =
    market?.let { (wageIndexation ?: WageIndexation()).at(it) } ?: WageIndexation()
