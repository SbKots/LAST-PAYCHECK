package com.lastpaycheck.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/** Pinned at game creation/legacy migration; price periods advance only with the game clock. */
data class MarketState(
    val anchorDay: Long,
    val annualPercent: BigDecimal,
    val source: String,
    val year: Int,
    val legacyDays: Long = 0,
    val weeksApplied: Long = 0,
    val scale: Int = 8
) {
    fun isValid() = anchorDay >= 1 && annualPercent > BigDecimal("-100") &&
        annualPercent.toDouble().isFinite() && source.isNotBlank() && year > 0 &&
        legacyDays >= 0 && weeksApplied >= 0 && scale in 1..8

    fun at(day: Long) = copy(
        weeksApplied = maxOf(weeksApplied, (day - anchorDay).coerceAtLeast(0) / 7)
    )

    fun price(baseMinor: Long, legacyCategory: Boolean = false): Long {
        require(baseMinor >= 0)
        if (baseMinor == 0L) return 0
        val annual = BigDecimal.ONE + annualPercent.movePointLeft(2)
        val exponent = weeksApplied * scale.toDouble() / 52.0 +
            if (legacyCategory) legacyDays / 365.0 else 0.0
        val factor = StrictMath.pow(annual.toDouble(), exponent)
        if (!factor.isFinite()) throw ArithmeticException("Market price overflow")
        return BigDecimal.valueOf(baseMinor).multiply(BigDecimal.valueOf(factor))
            .setScale(0, RoundingMode.HALF_UP).longValueExact().coerceAtLeast(1)
    }

    companion object {
        fun pin(session: GameSession) = MarketState(
            session.clock.day,
            session.scenario.annualInflationPercent,
            session.scenario.inflationSource,
            session.scenario.year,
            legacyDays = session.clock.day - 1
        )
    }
}

fun GameSession.marketPrice(baseMinor: Long, legacyCategory: Boolean = false): Long =
    market?.price(baseMinor, legacyCategory) ?: if (legacyCategory) {
        val annual = BigDecimal.ONE + scenario.annualInflationPercent.movePointLeft(2)
        val factor = StrictMath.pow(annual.toDouble(), (clock.day - 1) / 365.0)
        if (!factor.isFinite()) throw ArithmeticException("Market price overflow")
        BigDecimal.valueOf(baseMinor).multiply(BigDecimal.valueOf(factor))
            .setScale(0, RoundingMode.HALF_UP).longValueExact()
    } else {
        baseMinor
    }

fun GameSession.stylePrice(item: StyleItem) = marketPrice(item.priceMinor)
fun GameSession.upgradeCost(car: OwnedVehicle, part: VehicleUpgrade) =
    marketPrice(car.upgradePrice(part))

data class VehicleSaleQuote(
    val marketMinor: Long,
    val condition: Int,
    val stockOfferMinor: Long,
    val wearDiscountMinor: Long,
    val tuningResidualMinor: Long,
    val payoutMinor: Long
)

fun GameSession.saleQuote(car: OwnedVehicle): VehicleSaleQuote {
    val marketValue = marketPrice(car.definition.priceMinor)
    val fullOffer = portion(marketValue, 70, 100)
    val stock = portion(fullOffer, 100L + car.condition, 200)
    val tuningBase = car.upgrades.entries.sumOf { (_, level) ->
        (1..level).sumOf { step ->
            marketPrice((car.definition.priceMinor * step / 10).coerceAtLeast(1))
        }
    }
    val residual = portion(portion(tuningBase, 30, 100), 100L + car.condition, 200)
    return VehicleSaleQuote(
        marketValue,
        car.condition,
        stock,
        fullOffer - stock,
        residual,
        Math.addExact(stock, residual)
    )
}

private fun portion(value: Long, numerator: Long, denominator: Long): Long {
    val result = value.toBigInteger() * numerator.toBigInteger() / denominator.toBigInteger()
    if (result.bitLength() > 63) throw ArithmeticException("Sale value exceeds Long range")
    return result.toLong()
}
