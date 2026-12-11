package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.marketPrice

internal class RentPolicy(private val prices: PricePolicy) {
    fun charge(session: GameSession): Pair<GameSession, Long> {
        val rent = session.marketPrice(session.dailyRentMinor, legacyCategory = true)
        val player = session.player
        val paid = minOf(player.moneyMinor, rent)
        return session.copy(
            lastRentDay = session.clock.day,
            player = player.copy(
                moneyMinor = player.moneyMinor - paid,
                rentDebtMinor = Math.addExact(player.rentDebtMinor, rent - paid)
            )
        ) to paid
    }
}
