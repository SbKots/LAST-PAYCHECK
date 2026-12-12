package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.usecase.sampleSession
import com.lastpaycheck.domain.usecase.sampleShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WageCompatibilityTest {
    @Test fun exactConversionSupportsLongMaximumWithoutNewAndroidApis() {
        val shift = sampleShift(correct = 1).let {
            it.copy(
                job = it.job.copy(basePayMinor = Long.MAX_VALUE, bonusCapMinor = 0),
                targetBoxes = 1
            )
        }
        val player = sampleSession().player.copy(moneyMinor = 0, rentDebtMinor = 0)
        assertEquals(Long.MAX_VALUE, WagePolicy().settle(shift, player).second.wageMinor)
        assertThrows(ArithmeticException::class.java) {
            WagePolicy().settle(shift.copy(job = shift.job.copy(bonusCapMinor = 1)), player)
        }
    }
}
