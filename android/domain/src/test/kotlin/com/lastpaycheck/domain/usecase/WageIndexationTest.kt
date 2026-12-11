package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.MarketState
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.WageIndexation
import com.lastpaycheck.domain.model.WorkPay
import com.lastpaycheck.domain.model.WorkProgress
import com.lastpaycheck.domain.model.WorkShift
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WageIndexationTest {
    private val market = MarketState(1, BigDecimal("8.71986939402666"), "World Bank", 2025)

    @Test fun reviewsOnlyEveryTwoWeeksAndUsesSeventyPercentOfCumulativeGrowth() {
        var index = WageIndexation()
        for (day in 1L..61L) {
            val prices = market.at(day)
            val next = index.at(prices)
            assertEquals((day - 1) / 14, next.period)
            if ((day - 1) % 14 != 0L) assertEquals(index, next)
            if (next.period > 0) {
                val reviewedPrices = market.at(1 + next.period * 14).price(1_000_000_000)
                val expected = BigDecimal.ONE + BigDecimal.valueOf(
                    reviewedPrices - 1_000_000_000, 9
                ) * BigDecimal("0.70")
                assertEquals(
                    0,
                    expected.setScale(9, java.math.RoundingMode.HALF_UP).compareTo(next.factor)
                )
                assertTrue(next.factor < BigDecimal.valueOf(prices.price(1_000_000_000), 9))
            }
            index = next
        }
    }

    @Test fun duplicateReviewAndSkippedPeriodsDoNotCompoundOrChangeMoney() {
        val direct = WageIndexation().at(market.at(61))
        val gradual = WageIndexation().at(market.at(15)).at(market.at(29))
            .at(market.at(43)).at(market.at(61))
        assertEquals(direct, gradual)
        repeat(5) { assertEquals(direct, direct.at(market.at(61))) }
        assertEquals(WageIndexation(), WageIndexation().at(market.at(7)))
    }

    @Test fun deflationDoesNotCutPayAndMoneyRoundsOnceAfterPremiumBeforeVeteran() {
        assertEquals(
            0,
            WageIndexation().at(
                market.copy(annualPercent = BigDecimal("-10"))
                    .at(61)
            ).factor.compareTo(BigDecimal.ONE)
        )
        val shift = sampleShift(correct = 10, workedHours = 5).copy(
            work = WorkProgress(version = 1, premiumMinor = 37),
            wageFactor = BigDecimal("1.07")
        )
        assertEquals(254L, WorkPay.preview(shift))
        assertEquals(279L, WorkPay.preview(shift, veteran = true))
        assertEquals(237L, WorkPay.preview(shift.copy(wageFactor = BigDecimal.ONE)))
    }

    @Test fun newShiftPinsCurrentFactorWithoutChangingCatalogBase() {
        val session = sampleSession().copy(
            market = market.at(29),
            clock = com.lastpaycheck.domain.model.GameClock(
                28 * com.lastpaycheck.domain.model.GAME_DAY_MILLIS
            ),
            lastRentDay = 29
        )
        val transition = GameEngine().handle(
            session,
            OperationKey(session.id, "shift"),
            GameCommand.StartShift(sampleCatalog(), helperJob.id)
        ) as DomainResult.Success
        val shift = transition.value.session.activeActivity as WorkShift
        assertEquals(WageIndexation().at(market.at(29)).factor, shift.wageFactor)
        assertEquals(helperJob, shift.job)
        assertEquals(shift.wageFactor, shift.copy(remainingGameMillis = 1).wageFactor)
    }

    @Test(expected = ArithmeticException::class)
    fun overflowIsRejectedInsteadOfWrapping() {
        WageIndexation(factor = BigDecimal("2")).apply(Long.MAX_VALUE)
    }
}
